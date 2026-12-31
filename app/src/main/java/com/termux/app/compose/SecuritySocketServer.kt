package com.termux.app.compose

import android.content.Context
import android.util.Base64
import android.util.Log
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Shell 安全检测 Server（TCP localhost）。
 *
 * 架构：shell 层通过 PROMPT_COMMAND / preexec 把命令发给本地 TCP server，
 * 我们做风险检测，返回 ALLOW 或 DENY。
 *
 * 协议（纯文本，UTF-8）：
 *   请求: METHOD\n<body>\nEND\n
 *   响应: ALLOW\nEND\n  或  DENY\nreason=...\nEND\n
 *
 * 端口号写到 {app_home}/sock/termux-security.port，
 * shell hook 读此文件获取端口后 nc 127.0.0.1 $PORT 连接。
 */
object SecuritySocketServer {

    private const val TAG = "SecuritySocket"
    private const val PORT_FILE = "termux-security.port"
    /** 脚本文件读取上限：超大的脚本只读头部，防止 OOM / 拖死服务端 */
    private const val MAX_SCRIPT_READ_BYTES = 64 * 1024

    // ===== 线程模型 =====
    // 旧模型的问题：单个 newFixedThreadPool(8) 同时承担三种性质完全不同的工作——
    //   ① socket 读取（受 soTimeout 约束，短）
    //   ② 安全判定，含 Agent 判定（长，10~30s）
    //   ③ 用户二次确认阻塞（长，最长 CONFIRM_WAIT_SECONDS=25s）
    // ③ 在业务上天生串行（同一时刻只可能有一个确认弹窗），但它每次都要吃掉一个
    //   池线程并持有 25s。少量并发请求就能把 8 个线程全部占在弹窗等待上，
    //   之后连 PING / 普通 CHECK_CMD 都排不上队 —— shell hook 的 nc -w 90 超时前
    //   拿不到任何响应，终端表现为"敲命令后卡死 90 秒"。
    //
    // 新模型按阻塞性质拆成三层，互不争抢：
    //   ioPool      —— 只做 socket 读 + 协议解析，快进快出
    //   judgePool   —— 做安全判定（含 Agent），有界队列；满载立即应答，绝不静默排队
    //   confirmExec —— 单线程，专门用于阻塞等待用户点弹窗。用单线程把"确认必须串行"
    //                  这个业务约束表达出来，弹窗等待再也污染不到前两层。
    // 全部使用 daemon 线程，避免阻止进程退出。

    /** IO 层最大线程数（读/解析，受 10s soTimeout 约束） */
    private const val IO_POOL_MAX = 8
    /** 判定层最大线程数（Agent 判定慢，不宜过多） */
    private const val JUDGE_POOL_MAX = 6
    /** 判定层等待队列上限：超过即快速应答，避免请求无界堆积 */
    private const val JUDGE_QUEUE_CAPACITY = 32
    /** 单次判定的整体兜底超时（含等待用户确认） */
    private const val JUDGE_TIMEOUT_SECONDS = 90L
    /** 常用 shell 配置文件定期检查周期（不参与每次 source 的 Agent/弹窗判定的补充防线） */
    private const val CONFIG_SCAN_INTERVAL_SECONDS = 6 * 60 * 60L

    @Volatile
    private var running = false

    private var serverThread: Thread? = null
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var portFile: File? = null

    // 注意：stop() 会 shutdownNow()，start() 必须重建全部池，否则复用已死池 → 所有请求卡死
    @Volatile
    private var ioPool: java.util.concurrent.ThreadPoolExecutor? = null
    @Volatile
    private var judgePool: java.util.concurrent.ThreadPoolExecutor? = null
    @Volatile
    private var confirmExec: java.util.concurrent.ExecutorService? = null
    // 脚本判定专用：handleCheckScript 本身已占一个 judgePool 线程，若判定再投回 judgePool，
    // 单次检测就要吃掉两个线程，并发几个脚本就能把判定层打满（AbortPolicy → 直接拒绝命令）。
    @Volatile
    private var scriptDetectPool: java.util.concurrent.ExecutorService? = null
    /** 常用 shell 配置文件定期检查调度器 */
    @Volatile
    private var configScanExec: ScheduledExecutorService? = null

    // Agent 判定并发上限：Agent 判定慢（最长 10~30s），若大量脚本检查同时占池线程做
    // Agent 判定，会把判定层占满，后续请求排队、shell 长时间等待。
    // 最多同时 4 个 Agent 判定，超过直接本地检测，保证响应快速返回。
    private val agentSemaphore = java.util.concurrent.Semaphore(4)

    private fun namedThreadFactory(prefix: String) = object : java.util.concurrent.ThreadFactory {
        private val seq = java.util.concurrent.atomic.AtomicInteger(1)
        override fun newThread(r: Runnable): Thread =
            Thread(r, "$prefix-${seq.getAndIncrement()}").apply { isDaemon = true }
    }

    @Synchronized
    fun start(context: Context) {
        if (running) {
            Log.w(TAG, "Server already running")
            return
        }
        running = true

        // 上次 stop() 可能已 shutdownNow()，必须重建全部线程池
        shutdownPools()
        val io = java.util.concurrent.ThreadPoolExecutor(
            2, IO_POOL_MAX, 30L, TimeUnit.SECONDS,
            java.util.concurrent.LinkedBlockingQueue(64),
            namedThreadFactory("sec-io"),
            java.util.concurrent.ThreadPoolExecutor.AbortPolicy()
        )
        io.allowCoreThreadTimeOut(true)
        val judge = java.util.concurrent.ThreadPoolExecutor(
            2, JUDGE_POOL_MAX, 30L, TimeUnit.SECONDS,
            java.util.concurrent.LinkedBlockingQueue(JUDGE_QUEUE_CAPACITY),
            namedThreadFactory("sec-judge"),
            java.util.concurrent.ThreadPoolExecutor.AbortPolicy()
        )
        ioPool = io
        judgePool = judge
        confirmExec = Executors.newSingleThreadExecutor(namedThreadFactory("sec-confirm"))
        // 不排队也不无界：被跳过的判定线程 cancel 不掉，会挂到 Agent 超时为止，
        // 占满 4 个后让后续检测退回同步判定 —— 既不会被堵死，也不会无限建线程
        scriptDetectPool = java.util.concurrent.ThreadPoolExecutor(
            0, 4, 60L, TimeUnit.SECONDS,
            java.util.concurrent.SynchronousQueue(),
            namedThreadFactory("sec-script"),
            java.util.concurrent.ThreadPoolExecutor.AbortPolicy()
        )

        val ready = CountDownLatch(1)
        serverThread = Thread {
            try {
                // 用局部引用，避免 stop() 后旧线程 finally 清空新 start() 的字段
                // 必须显式绑定回环地址：ServerSocket(port) 会绑定通配地址 0.0.0.0，
                // 等于把命令检测端口暴露到设备所在网络的全部网卡上。
                // shell hook 固定连接 127.0.0.1，绑定回环不影响正常通路。
                val srv = ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"))
                serverSocket = srv
                val port = srv.localPort

                // 写端口文件（先删旧的再写，幂等）
                val sockDir = File(context.filesDir.parentFile, "files/sock")
                sockDir.mkdirs()
                val pf = File(sockDir, PORT_FILE)
                if (pf.exists()) pf.delete()
                pf.writeText(port.toString())
                // 仅属主可读（第二个参数 ownerOnly=true）。原来是 setReadable(true, false)，
                // 会把端口文件开放给设备上所有应用，任何 App 都能据此连上检测端口。
                pf.setReadable(true, true)
                portFile = pf

                Log.i(TAG, "Server listening on 127.0.0.1:$port (port file: ${pf.absolutePath})")

                ready.countDown()  // ← 端口文件写完，通知 start() 可以返回了

                while (running) {
                    val client = try {
                        srv.accept()
                    } catch (e: Exception) {
                        if (running) Log.e(TAG, "accept error: ${e.message}")
                        break
                    }
                    val p = ioPool
                    if (p == null || p.isShutdown) {
                        // 池异常（理论不该发生）：不挂服务器，直接关闭该连接
                        Log.e(TAG, "io pool unavailable, closing client")
                        try { client.close() } catch (_: Exception) {}
                        continue
                    }
                    try {
                        // 只把「读请求」交给 IO 池；判定/确认随后转交判定层与确认层
                        p.execute { handleClient(context, client) }
                    } catch (e: Exception) {
                        // 单个客户端投递失败不影响服务器继续服务
                        Log.e(TAG, "io pool execute rejected, closing client", e)
                        try { client.close() } catch (_: Exception) {}
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Server fatal error", e)
                ready.countDown()  // error 时也要释放，避免 start() 永远阻塞
            } finally {
                running = false
                try { serverSocket?.close() } catch (_: Exception) {}
                serverSocket = null
                Log.i(TAG, "Server stopped")
            }
        }
        serverThread!!.name = "SecuritySocketServer"
        serverThread!!.isDaemon = true
        serverThread!!.start()

        // 等端口文件写完（最多 2s），确保 shell 启动时一定能读到端口
        if (!ready.await(2, TimeUnit.SECONDS)) {
            Log.e(TAG, "Server failed to start within timeout")
            running = false
        }
        if (running) {
            startPeriodicConfigScan(context)
        }
    }

    /**
     * 后台定期检查常用 shell 配置文件：即使用户从不手动 source，也能在恶意软件
     * 寄生到 ~/.bashrc 等文件后自动删掉恶意行（不弹窗、不阻塞交互）。
     */
    private fun startPeriodicConfigScan(context: Context) {
        try { configScanExec?.shutdownNow() } catch (_: Exception) {}
        val appContext = context.applicationContext ?: context
        val exec = Executors.newSingleThreadScheduledExecutor(namedThreadFactory("sec-config-scan"))
        configScanExec = exec
        try {
            exec.scheduleWithFixedDelay({
                try {
                    val enabled = running &&
                        RiskConfirmManager.getProtectionLevel(appContext) !=
                        RiskConfirmManager.ProtectionLevel.OFF
                    if (enabled) {
                        val reports = ShellConfigGuard.scanCommonConfigs(
                            homeDir(appContext),
                            backupDir(appContext)
                        )
                        for (report in reports) {
                            if (report.changed) {
                                val msg = "已自动移除 ${report.file.name} 中 " +
                                    "${report.removedLineNumbers.size} 行恶意内容"
                                Log.w(
                                    TAG,
                                    "$msg lines=${report.removedLineNumbers} " +
                                        "reasons=${report.reasons.joinToString("; ")}"
                                )
                                RiskConfirmManager.emitSnackbar(msg)
                            } else if (report.writeFailed) {
                                Log.w(
                                    TAG,
                                    "自动清理 ${report.file.name} 失败: ${report.error}"
                                )
                            }
                        }
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "定期检查 shell 配置失败: ${t.message}")
                }
            }, 2L, CONFIG_SCAN_INTERVAL_SECONDS, TimeUnit.SECONDS)
        } catch (t: Throwable) {
            Log.w(TAG, "启动 shell 配置定期检查失败: ${t.message}")
        }
    }

    @Synchronized
    fun stop() {
        running = false
        try { serverSocket?.close() } catch (_: Exception) {}
        try { serverThread?.join(1000) } catch (_: Exception) {}
        serverThread = null
        serverSocket = null
        // 删 port 文件：shell hook 检测不到 port 文件 → 自动跳过全部检测
        try { portFile?.delete() } catch (_: Exception) {}
        portFile = null
        shutdownPools()
    }

    /** 关闭全部三层线程池并清空引用（start() 会重建）。 */
    private fun shutdownPools() {
        try { ioPool?.shutdownNow() } catch (_: Exception) {}
        try { judgePool?.shutdownNow() } catch (_: Exception) {}
        try { confirmExec?.shutdownNow() } catch (_: Exception) {}
        try { scriptDetectPool?.shutdownNow() } catch (_: Exception) {}
        try { configScanExec?.shutdownNow() } catch (_: Exception) {}
        ioPool = null
        judgePool = null
        confirmExec = null
        scriptDetectPool = null
        configScanExec = null
    }

    /** 协议解析结果：方法名 + 正文行（已去掉尾部的 END） */
    private data class Request(val method: String, val body: List<String>)

    private fun closeQuietly(client: Socket) {
        try { client.close() } catch (_: Exception) {}
    }

    /**
     * 阶段一（IO 池）：只做 socket 读 + 协议解析，读完立刻把慢活转交判定层，
     * IO 线程随即归还池中。旧实现把「读 + 判定 + 等弹窗」串在同一个线程上，
     * 弹窗等待会连带把读线程一起占死。
     */
    private fun handleClient(context: Context, client: Socket) {
        val request = try {
            readRequest(client)
        } catch (e: Exception) {
            Log.e(TAG, "Client read error", e)
            null
        }
        if (request == null) {
            closeQuietly(client)
            return
        }
        dispatchToJudgePool(context, client, request)
    }

    private fun readRequest(client: Socket): Request? {
        // 接收端读超时：客户端连上但不发数据/协议异常时，不永久占用线程
        client.soTimeout = 10_000
        val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))

        val lines = mutableListOf<String>()
            val sb = StringBuilder()
            val NEWLINE = 10 // '\n'.code
            var totalChars = 0
            while (true) {
                val c = try {
                    reader.read()
                } catch (e: java.net.SocketTimeoutException) {
                    Log.w(TAG, "read timeout: client connected but sent no complete request")
                    break
                }
                if (c == -1) break
                if (c == NEWLINE) {
                    lines.add(sb.toString())
                    sb.clear()
                    if (lines.lastOrNull() == "END") break
                } else {
                    sb.append(c.toChar())
                }
                // 请求上限 128KB：CHECK_SCRIPT 会带 base64 脚本内容（50KB 内容 ≈ 67KB base64），
                // 64KB 不够；128KB 防超大/恶意请求拖死接收端
                if (++totalChars > 128 * 1024) {
                    Log.w(TAG, "request too large, aborting read")
                    break
                }
            }
        if (lines.isEmpty()) return null

        val method = lines[0].trim()
        val body = lines.drop(1).dropLast(1)
        return Request(method, body)
    }

    /**
     * 阶段二（判定池）：安全判定 + 可能的二次确认。
     * 队列满载时立即应答而不是静默排队 —— hook 侧 nc -w 90 才超时，
     * 排队等于让终端卡住 90 秒。判定超时/繁忙一律按「拒绝」应答：
     * 命令没跑用户能立刻看到并重跑，放行则可能直接执行掉一条破坏性命令。
     */
    private fun dispatchToJudgePool(context: Context, client: Socket, request: Request) {
        val pool = judgePool
        if (pool == null || pool.isShutdown) {
            Log.e(TAG, "judge pool unavailable, closing client")
            closeQuietly(client)
            return
        }
        try {
            pool.execute { adjudicate(context, client, request) }
        } catch (e: java.util.concurrent.RejectedExecutionException) {
            Log.w(TAG, "judge pool saturated (${pool.activeCount}/${JUDGE_POOL_MAX}), fail-closed: ${request.method}")
            try {
                val writer = PrintWriter(OutputStreamWriter(client.getOutputStream(), Charsets.UTF_8), true)
                writeResponse(writer, DetectResult.Deny("安全检测服务繁忙，本次执行已被拒绝，请稍后重试"))
            } catch (_: Exception) {}
            closeQuietly(client)
        }
    }

    private fun adjudicate(context: Context, client: Socket, request: Request) {
        try {
            val writer = PrintWriter(OutputStreamWriter(client.getOutputStream(), Charsets.UTF_8), true)
            Log.i(TAG, "Request: ${request.method} (${request.body.size} body lines)")

            try {
                when (request.method) {
                    "CHECK_CMD" -> handleCheckCmd(context, request.body, writer)
                    "CHECK_SCRIPT" -> handleCheckScript(context, request.body, writer)
                    "PING" -> { writer.println("PONG"); writer.println("END") }
                    else -> {
                        writer.println("ERROR")
                        writer.println("unknown: ${request.method}")
                        writer.println("END")
                    }
                }
            } catch (t: Throwable) {
                // 兜底：任何处理异常都必须返回响应，否则 shell 会一直等到 read -t 超时。
                // 返回 ALLOW + error 原因：终端自动放行，但能看到服务器端异常原因
                Log.e(TAG, "handle ${request.method} failed, fallback ALLOW", t)
                try {
                    val err = (t.message ?: t.javaClass.simpleName).replace('\n', ' ').take(200)
                    writer.println("ALLOW")
                    writer.println("error=$err")
                    writer.println("END")
                } catch (_: Exception) {}
            }
        } catch (e: Exception) {
            Log.e(TAG, "Client error", e)
        } finally {
            closeQuietly(client)
        }
    }

    /**
     * 用户二次确认：可能阻塞最长 CONFIRM_WAIT_SECONDS（等用户点弹窗）。
     * 必须提交到专用单线程执行器，不能在 IO/判定线程上直接阻塞 ——
     * 否则弹窗等待会占满线程池，整个检测服务失去响应（旧模型的根因）。
     */
    private fun awaitUserConfirmation(
        context: Context,
        command: String,
        reason: String,
        riskType: String?
    ): Boolean {
        val exec = confirmExec
        if (exec == null || exec.isShutdown) {
            Log.w(TAG, "confirm executor unavailable, deny: ${command.take(60)}")
            return false
        }
        return try {
            exec.submit(java.util.concurrent.Callable {
                RiskConfirmManager.requestDetectedConfirmationBlocking(context, command, reason, riskType)
            }).get(JUDGE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: java.util.concurrent.TimeoutException) {
            Log.w(TAG, "confirm timeout after ${JUDGE_TIMEOUT_SECONDS}s, deny: ${command.take(60)}")
            false
        } catch (e: Exception) {
            Log.w(TAG, "confirm failed, deny: ${e.message}")
            false
        }
    }

    private fun handleCheckCmd(context: Context, body: List<String>, writer: PrintWriter) {
        val command = body.firstOrNull() ?: run {
            writer.println("ERROR"); writer.println("missing command"); writer.println("END"); return
        }
        val trimmed = command.trim()
        val result = detectCommand(context, trimmed)
        if (result is DetectResult.Deny) {
            // 危险命令：按增强模式弹窗/snackbar 二次确认（附危险原因），用户同意才放行（PASS）
            // 经 awaitUserConfirmation 提交到专用确认线程，不占用判定线程
            val pass = awaitUserConfirmation(context, trimmed, result.reason, result.riskType)
            writeResponse(writer, if (pass) DetectResult.Allow() else result)
        } else {
            writeResponse(writer, result)
        }
    }

    /** Termux home 目录 */
    private fun homeDir(context: Context): File =
        File(context.filesDir.parentFile, "files/home")

    /** 自动清理前的备份目录（应用私有目录，不会被 shell 自动 source） */
    private fun backupDir(context: Context): File =
        File(context.filesDir, "vortex-guard-backups")

    /**
     * 解析脚本文件：支持 `~` / `$HOME` / `$PWD` 展开，相对路径优先按 shell 传入的 cwd，
     * 再回退 Termux home；裸文件名再按 shell PATH 查找。
     */
    private fun resolveScriptFile(
        context: Context,
        path: String,
        cwd: String? = null,
        pathEnv: String? = null
    ): File? {
        val home = homeDir(context).absolutePath
        for (candidate in ScriptCommandParser.candidatePaths(path, home, cwd, pathEnv)) {
            val f = File(candidate)
            if (f.exists() && f.isFile && f.canRead()) return f
        }
        return null
    }

    /**
     * 常用 shell 配置文件快速路径：
     * - 不走 Agent、不弹 Loading/二次确认，避免复杂 rc 配置误报；
     * - 只做确定性本地检测，发现恶意行就从文件中删除（先备份）并放行；
     * - 只有“发现恶意但删除失败”时才拒绝加载，避免继续执行恶意配置。
     */
    private fun handleCommonShellConfig(context: Context, file: File): DetectResult {
        val report = ShellConfigGuard.sanitizeFile(file, backupDir(context))
        if (report.writeFailed) {
            val reason = "检测到 ${file.name} 含恶意内容，但自动清理失败，已阻止加载"
            Log.w(TAG, reason + (report.error?.let { " ($it)" } ?: ""))
            return DetectResult.Deny(reason, "配置文件恶意内容")
        }
        if (report.changed) {
            val notice = "已自动移除 ${file.name} 中 ${report.removedLineNumbers.size} 行恶意内容并放行"
            Log.w(
                TAG,
                "$notice lines=${report.removedLineNumbers} " +
                    "reasons=${report.reasons.joinToString("; ")}"
            )
            RiskConfirmManager.emitSnackbar(notice)
            return DetectResult.Allow(notice = notice)
        }
        if (report.error != null) {
            Log.w(TAG, "常用 shell 配置文件检查跳过（${file.name}）: ${report.error}")
        }
        return DetectResult.Allow()
    }

    /** 二进制可执行文件/损坏 UTF-8 不按脚本文本送 Agent，避免误弹检测窗和拖慢执行。 */
    private fun looksLikeBinaryContent(content: String): Boolean {
        if (content.startsWith("\u007fELF")) return true
        if (content.indexOf('\u0000') >= 0) return true
        val sample = content.take(4096)
        return sample.count { it == '\uFFFD' } > 8
    }

    /** 读取脚本内容：超过上限只读头部，防止超大文件 OOM / 读盘拖死服务端 */
    private fun readScriptHead(file: File): String {
        return try {
            if (file.length() <= MAX_SCRIPT_READ_BYTES) {
                file.readText(Charsets.UTF_8)
            } else {
                java.io.FileInputStream(file).use { ins ->
                    val buf = ByteArray(MAX_SCRIPT_READ_BYTES)
                    var off = 0
                    while (off < buf.size) {
                        val n = ins.read(buf, off, buf.size - off)
                        if (n <= 0) break
                        off += n
                    }
                    String(buf, 0, off, Charsets.UTF_8)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "读取脚本失败: ${e.message}")
            ""
        }
    }

    private fun handleCheckScript(context: Context, body: List<String>, writer: PrintWriter) {
        if (body.isEmpty()) {
            writer.println("ERROR"); writer.println("missing command"); writer.println("END"); return
        }
        val command = body[0].trim()
        // 新协议：body[1]=path，body[2]=base64 内容，body[3]=shell PWD，body[4]=shell PATH
        // hook 当前只发 command + 空 path/content + PWD/PATH；旧协议同样兼容（由 server 解析路径）
        val cwd = body.getOrNull(3)?.trim()?.takeIf { it.isNotEmpty() }
        val pathEnv = body.getOrNull(4)?.trim()?.takeIf { it.isNotEmpty() }
        val invocation = ScriptCommandParser.extractInvocation(command)
        val path = if (body.size > 1 && body[1].isNotBlank()) body[1].trim()
            else invocation?.path
        val content = if (body.size > 2 && body[2].isNotBlank()) {
            try {
                String(Base64.decode(body[2], Base64.NO_WRAP), Charsets.UTF_8)
            } catch (e: Exception) {
                Log.w(TAG, "CHECK_SCRIPT: base64 解码失败: ${e.message}")
                null
            }
        } else {
            null
        }

        // 常用 shell 配置文件：命中即走本地清理快速路径，绝不进入 Agent/弹窗流程
        val resolvedFile = if (path != null) resolveScriptFile(context, path, cwd, pathEnv) else null
        if (resolvedFile != null && ShellConfigGuard.isCommonShellConfig(resolvedFile, homeDir(context))) {
            Log.i(TAG, "CHECK_SCRIPT: common shell config fast-path: ${resolvedFile.name}")
            writeResponse(writer, handleCommonShellConfig(context, resolvedFile))
            return
        }

        val scriptPath: String
        val scriptContent: String
        if (content != null) {
            // 有内容直接用（hook 按 shell 真实 PWD 读取，最可靠）
            scriptPath = path ?: ""
            scriptContent = content.take(MAX_SCRIPT_READ_BYTES)
            if (scriptContent.isBlank() || looksLikeBinaryContent(scriptContent)) {
                writeResponse(writer, detectCommand(context, command, cwd, pathEnv))
                return
            }
        } else if (path != null) {
            // 无内容 → 按路径读取（hook 只发命令与 PWD/PATH，由 server 在本机读取）
            val file = resolvedFile
            if (file == null) {
                // 文件不存在 → 仅静态检测命令本身
                Log.i(TAG, "CHECK_SCRIPT: file not found: $path, fallback CHECK_CMD")
                writeResponse(writer, detectCommand(context, command, cwd, pathEnv))
                return
            }
            // 直接执行路径要求可执行位（shell 解释器 / source 除外），避免把误敲的普通文本文件送 Agent
            val explicitRunner = invocation?.explicitScriptRunner == true
            if (!explicitRunner && !ScriptCommandParser.looksLikeShellScriptSuffix(file.name) && !file.canExecute()) {
                Log.i(TAG, "CHECK_SCRIPT: not executable script: ${file.absolutePath}, fallback CHECK_CMD")
                writeResponse(writer, detectCommand(context, command, cwd, pathEnv))
                return
            }
            scriptPath = file.absolutePath
            scriptContent = readScriptHead(file)
            if (scriptContent.isBlank() || looksLikeBinaryContent(scriptContent)) {
                Log.i(TAG, "CHECK_SCRIPT: non-script content: $scriptPath, fallback CHECK_CMD")
                writeResponse(writer, detectCommand(context, command, cwd, pathEnv))
                return
            }
        } else {
            // 提取不到路径 → 退回普通命令检测
            Log.i(TAG, "CHECK_SCRIPT: no path/content, fallback CHECK_CMD")
            writeResponse(writer, detectCommand(context, command, cwd, pathEnv))
            return
        }

        // 判定期间显示"安全检测中"加载弹窗（Agent 判定可能较慢）
        RiskConfirmManager.showAgentLoading("正在检测脚本安全性...")
        // 领取跳过闸门：用户可能在判定过程中点「跳过验证」并二次确认
        val skipGate = RiskConfirmManager.beginScriptCheck(command)
        val t0 = System.currentTimeMillis()
        try {
            val result = raceSkipOrDetect(context, scriptPath, scriptContent, skipGate)
            if (result == null) {
                // 用户已确认跳过：检测结果作废，不必再等 Agent 判定跑完
                Log.i(TAG, "CHECK_SCRIPT: skip confirmed by user, allow (${System.currentTimeMillis() - t0}ms)")
                writeResponse(writer, DetectResult.Allow("用户已确认跳过安全检测"))
                return
            }
            Log.i(TAG, "CHECK_SCRIPT: path=$scriptPath len=${scriptContent.length} done=${System.currentTimeMillis() - t0}ms")

            if (result is DetectResult.Deny) {
                // 危险脚本：按增强模式弹窗/snackbar 二次确认（附 Agent/本地判定原因）。
                // 统一弹窗宿主会把 Loading 无缝切换为二次确认，避免两个 DialogWindow 叠加渲染失败
                val pass = skipConfirmed(skipGate) ||
                    awaitUserConfirmation(context, command, result.reason, result.riskType)
                writeResponse(writer, if (pass) DetectResult.Allow() else result)
            } else if (result is DetectResult.Allow && result.error != null && result.error.startsWith("AGENT_")) {
                // Agent 判定有问题（超时/异常/ABNORMAL）但本地检测安全 → 跳过二次确认
                val parts = result.error.split("|", limit = 2)
                val tag = parts[0]
                val detail = parts.getOrNull(1).orEmpty()
                val mode = when (tag) {
                    "AGENT_TIMEOUT" -> RiskConfirmManager.AgentSkipState.Mode.TIMEOUT
                    "AGENT_ERROR"   -> RiskConfirmManager.AgentSkipState.Mode.ABNORMAL
                    else            -> RiskConfirmManager.AgentSkipState.Mode.ABNORMAL
                }
                // 用户已在「跳过验证」弹窗上确认 → 不再为 Agent 判定问题再弹一次
                if (skipConfirmed(skipGate)) {
                    writeResponse(writer, DetectResult.Allow())
                    return
                }
                // 用户点开了「跳过验证」但还没表态：等他在那一个弹窗上的决定。
                // 此处再发起一次确认会抢占掉用户正在看的弹窗，且那次抢占会被当成「拒绝」
                if (RiskConfirmManager.hasPendingSkipConfirm(skipGate)) {
                    val pass = awaitPendingSkipDecision(skipGate)
                    writeResponse(writer, if (pass) DetectResult.Allow() else DetectResult.Deny(
                        reason = "Agent 判定${if (tag == "AGENT_TIMEOUT") "超时" else "异常"}，用户选择不跳过"
                    ))
                    return
                }
                // 先 hide loading → 让 DialogHost 切到跳过二次确认弹窗
                RiskConfirmManager.hideAgentLoading()
                val pass = RiskConfirmManager.requestAgentSkipConfirmBlocking(
                    context = context,
                    command = command,
                    mode = mode,
                    detail = detail
                )
                writeResponse(writer, if (pass) DetectResult.Allow() else DetectResult.Deny(
                    reason = "Agent 判定${if (tag == "AGENT_TIMEOUT") "超时" else "异常"}，用户选择不跳过"
                ))
            } else {
                writeResponse(writer, result)
            }
        } finally {
            RiskConfirmManager.endScriptCheck(skipGate)
            // 二次确认结束（或无需确认）后再关闭 Loading，保证弹窗状态连续不闪烁
            RiskConfirmManager.hideAgentLoading()
        }
    }

    /**
     * 让「脚本检测结果」和「用户在检测弹窗上的跳过决策」竞速。
     *
     * @return null 表示用户已确认跳过：检测结果不再有意义，调用方应直接放行。
     * 判定跑在独立线程上（Agent 判定是阻塞 IO，cancel 不掉），这里只是不再等它。
     */
    private fun raceSkipOrDetect(
        context: Context,
        scriptPath: String,
        scriptContent: String,
        skipGate: java.util.concurrent.CompletableFuture<Boolean>
    ): DetectResult? {
        val pool = scriptDetectPool
        if (pool == null || pool.isShutdown) return detectScript(context, scriptPath, scriptContent)
        // hook 侧 nc -w 90 就放弃了，整轮等待只能共用这一个预算：
        // 竞速等掉多少，取结果时就只剩多少
        val deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(JUDGE_TIMEOUT_SECONDS)
        val detect = try {
            java.util.concurrent.CompletableFuture.supplyAsync(
                java.util.function.Supplier { detectScript(context, scriptPath, scriptContent) },
                pool
            )
        } catch (e: java.util.concurrent.RejectedExecutionException) {
            Log.w(TAG, "CHECK_SCRIPT 判定池不可用，退回同步判定: ${e.message}")
            return detectScript(context, scriptPath, scriptContent)
        }
        val winner = try {
            java.util.concurrent.CompletableFuture.anyOf(detect, skipGate)
                .get(remainingMillis(deadline), TimeUnit.MILLISECONDS)
        } catch (e: java.util.concurrent.TimeoutException) {
            // 判定没跑完、用户也没表态：与本文件「超时一律按拒绝」的约定保持一致，
            // 放行等于替用户执行一条没被验证过的脚本
            Log.w(TAG, "CHECK_SCRIPT 判定超时，deny: $scriptPath")
            detect.cancel(false)
            return DetectResult.Deny("安全检测超时，已阻止执行")
        } catch (t: Throwable) {
            Log.w(TAG, "CHECK_SCRIPT 竞速等待异常，放行: ${t.message}")
            detect.cancel(false)
            return DetectResult.Allow("安全检测异常，已放行")
        }
        if (winner is Boolean && winner) {
            detect.cancel(false)
            return null
        }
        return try {
            detect.get(remainingMillis(deadline), TimeUnit.MILLISECONDS)
        } catch (e: java.util.concurrent.TimeoutException) {
            // 走得到这里说明用户点了「取消跳过」而判定又没做完，预算已耗尽；
            // 与竞速超时同样按拒绝，否则等了 90s 反而放行
            Log.w(TAG, "CHECK_SCRIPT 判定未在预算内完成，deny: $scriptPath")
            detect.cancel(false)
            DetectResult.Deny("安全检测超时，已阻止执行")
        } catch (t: Throwable) {
            Log.w(TAG, "CHECK_SCRIPT 取判定结果异常，放行: ${t.message}")
            DetectResult.Allow("安全检测未完成，已放行")
        }
    }

    private fun remainingMillis(deadlineMillis: Long): Long =
        (deadlineMillis - System.currentTimeMillis()).coerceAtLeast(1L)

    private fun skipConfirmed(skipGate: java.util.concurrent.CompletableFuture<Boolean>): Boolean =
        skipGate.isDone && skipGate.getNow(false)

    /** 等待用户在他已点开的那个「跳过验证」弹窗上表态（后台线程，阻塞是安全的）。 */
    private fun awaitPendingSkipDecision(skipGate: java.util.concurrent.CompletableFuture<Boolean>): Boolean =
        try {
            skipGate.get(RiskConfirmManager.CONFIRM_WAIT_SECONDS.toLong(), TimeUnit.SECONDS)
        } catch (t: Throwable) {
            Log.w(TAG, "CHECK_SCRIPT 等待跳过决策失败: ${t.message}")
            false
        }

    private fun detectCommand(
        context: Context,
        command: String,
        cwd: String? = null,
        pathEnv: String? = null
    ): DetectResult {
        val level = RiskConfirmManager.getProtectionLevel(context)
        if (level == RiskConfirmManager.ProtectionLevel.OFF) {
            return DetectResult.Allow()
        }
        val detection = RiskCommandDetector.detect(command, inNativeTermux = true)
        if (detection.isDangerous) {
            return DetectResult.Deny(
                reason = detection.description,
                riskType = detection.riskType?.displayName
            )
        }
        // 漏网脚本兜底：命令本身不危险，但可能是脚本执行（如 nohup bash x.sh），
        // 读文件内容做本地静态检测（不走 Agent，保证 CHECK_CMD 3s 内返回）
        val invocation = ScriptCommandParser.extractInvocation(command)
        if (invocation != null) {
            val file = resolveScriptFile(context, invocation.path, cwd, pathEnv)
            if (file != null && ShellConfigGuard.isCommonShellConfig(file, homeDir(context))) {
                Log.i(TAG, "CHECK_CMD: common shell config fast-path: ${file.name}")
                return handleCommonShellConfig(context, file)
            }
            if (file != null &&
                (invocation.explicitScriptRunner ||
                    ScriptCommandParser.looksLikeShellScriptSuffix(file.name) ||
                    file.canExecute())
            ) {
                val content = readScriptHead(file)
                if (content.isNotBlank() && !looksLikeBinaryContent(content)) {
                    val expanded = try {
                        RiskCommandDetector.expandShellVarsPublic(content)
                    } catch (e: Exception) {
                        content
                    }
                    val dets = try {
                        RiskCommandDetector.detectScript(expanded)
                    } catch (e: Exception) {
                        emptyList()
                    }
                    if (dets.isNotEmpty()) {
                        val first = dets.first()
                        return DetectResult.Deny(
                            reason = "脚本包含 ${first.detection.description}（行 ${first.lineNumber}）",
                            riskType = first.detection.riskType?.displayName
                        )
                    }
                }
            }
        }
        return DetectResult.Allow()
    }

    private fun detectScript(context: Context, scriptPath: String, content: String): DetectResult {
        val t0 = System.currentTimeMillis()
        return try {
            val trimmed = if (content.length > 50 * 1024) content.take(50 * 1024) else content

            val agentEnabled = AgentScriptJudge.isAvailable(context)
            val level = RiskConfirmManager.getProtectionLevel(context)
            val useAgent = agentEnabled && level != RiskConfirmManager.ProtectionLevel.OFF

            if (useAgent) {
                // judgeContent 内部自带 withTimeout（云端 10s / 本地 30s），
                // 超时/异常都会返回结果，不会永久阻塞
                Log.i(TAG, "detectScript: agent judgment start")
                // 并发上限：Agent 判定同时最多 4 个，拿不到许可（2s 内）直接本地检测，
                // 避免大量 CHECK_SCRIPT 排队把判定层线程占满导致 shell 长时间等待
                if (agentSemaphore.tryAcquire(2, TimeUnit.SECONDS)) {
                    try {
                        val result = AgentScriptJudge.judgeContent(context, scriptPath, trimmed)
                        Log.i(TAG, "detectScript: agent done in ${System.currentTimeMillis() - t0}ms responded=${result.agentResponded} verdict=${result.verdict}")
                        if (result.agentResponded) {
                            if (result.verdict == AgentScriptJudge.Verdict.DANGEROUS) {
                                return DetectResult.Deny(
                                    reason = result.reason.ifBlank { "Agent 判定为危险脚本" },
                                    riskType = result.riskType
                                )
                            }
                            return DetectResult.Allow()
                        }
                        // Agent 未真正回复（超时/异常/本地不可达）：本地检测兜底
                        val local = localScriptDetect(trimmed)
                        if (local is DetectResult.Allow) {
                            // 本地静态检测安全，但 Agent 判定有问题 → 进入二次确认
                            // verdict 类型编码进 error：让 handleCheckScript 能区分 TIMEOUT / ERROR / ABNORMAL
                            val verdictTag = when (result.verdict) {
                                AgentScriptJudge.Verdict.TIMEOUT -> "AGENT_TIMEOUT"
                                AgentScriptJudge.Verdict.ERROR   -> "AGENT_ERROR"
                                else                              -> "AGENT_ABNORMAL"
                            }
                            val detail = result.reason.ifBlank { "Agent 判定未返回" }
                            return DetectResult.Allow("$verdictTag|$detail")
                        }
                        // 本地静态检测出危险（命中本地正则）→ 按本地结果拦截，不走二次确认
                        return local
                    } finally {
                        agentSemaphore.release()
                    }
                } else {
                    Log.w(TAG, "Agent 判定并发忙，跳过 Agent 直接本地检测")
                }
            }
            localScriptDetect(trimmed)
        } catch (t: Throwable) {
            // 任何异常都不能让检测流程卡死/无响应，一律放行但返回异常原因
            Log.w(TAG, "脚本检测异常，放行: ${t.message}")
            DetectResult.Allow((t.message ?: t.javaClass.simpleName).take(200))
        }
    }

    /** 仅本地静态检测脚本内容（不走 Agent，保证快速返回） */
    private fun localScriptDetect(trimmed: String): DetectResult {
        val t0 = System.currentTimeMillis()
        return try {
            val expanded = RiskCommandDetector.expandShellVarsPublic(trimmed)
            val detections = RiskCommandDetector.detectScript(expanded)
            Log.i(TAG, "detectScript: local done in ${System.currentTimeMillis() - t0}ms hits=${detections.size}")
            if (detections.isNotEmpty()) {
                val first = detections.first()
                DetectResult.Deny(
                    reason = "脚本包含 ${first.detection.description}（行 ${first.lineNumber}）",
                    riskType = first.detection.riskType?.displayName
                )
            } else {
                DetectResult.Allow()
            }
        } catch (e: Exception) {
            Log.w(TAG, "本地脚本检测异常: ${e.message}")
            DetectResult.Allow("本地脚本检测异常: ${e.message}")
        }
    }

    private fun writeResponse(writer: PrintWriter, result: DetectResult) {
        when (result) {
            is DetectResult.Allow -> {
                Log.i(TAG, "Response: ALLOW${if (result.error.isNullOrBlank()) "" else " (error: ${result.error.take(60)})"}")
                writer.println("ALLOW")
                if (!result.error.isNullOrBlank()) {
                    writer.println("error=${result.error.replace('\n', ' ').take(200)}")
                }
                if (!result.notice.isNullOrBlank()) {
                    writer.println("notice=${result.notice.replace('\n', ' ').take(200)}")
                }
                writer.println("END")
            }
            is DetectResult.Deny -> {
                Log.i(TAG, "Response: DENY (${result.reason.take(60)})")
                val reason = result.reason.replace(oldValue = "\n", newValue = " ")
                writer.println("DENY")
                writer.println("reason=$reason")
                if (!result.riskType.isNullOrBlank()) {
                    writer.println("risk_type=${result.riskType}")
                }
                writer.println("END")
            }
        }
    }

    sealed class DetectResult {
        /**
         * 放行。error 非空表示服务器检测异常，命令仍放行但把原因返回给终端显示；
         * notice 为非异常提示（如常用 shell 配置文件已被自动清理并放行）。
         */
        data class Allow(val error: String? = null, val notice: String? = null) : DetectResult()
        data class Deny(val reason: String, val riskType: String? = null) : DetectResult()
    }
}
