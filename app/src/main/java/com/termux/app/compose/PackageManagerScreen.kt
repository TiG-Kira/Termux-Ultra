package com.termux.app.compose

import android.content.Context
import com.termux.R
import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.termux.app.activities.PackageTaskActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.termux.shared.shell.command.ExecutionCommand
import com.termux.shared.termux.shell.command.environment.TermuxShellEnvironment
import com.termux.shared.compat.ShellEnvironmentCompat
import com.termux.shared.compat.TermuxTaskCompat
import com.termux.shared.termux.shell.TermuxShellUtils
import com.termux.shared.termux.TermuxConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SearchBar
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.glass.ChevronBackward
import top.yukonga.miuix.kmp.icon.glass.Download
import top.yukonga.miuix.kmp.icon.glass.Ok
import top.yukonga.miuix.kmp.icon.glass.Play
import top.yukonga.miuix.kmp.icon.glass.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.preference.ArrowPreference
import java.io.File
import com.termux.app.compose.pagePaddingWithoutTop


/**
 * 软件包管理页路由：列表 / 详情 / 升级页。
 * 详情态携带目标包（含探测到的升级信息），作为 AnimatedContent 目标态驱动转场动画。
 */
private sealed interface PkgRoute {
    data object List : PkgRoute
    data class Detail(val pkg: PackageInfo) : PkgRoute
    data object Upgrade : PkgRoute
}

object AppShell {

    suspend fun exec(context: Context, command: String, timeout: Int = 60): Pair<Int, String> =
        withContext(Dispatchers.IO) {
            val shell = resolveShell()
            if (shell == null) return@withContext Pair(-1, "找不到 shell")

            val ec = ExecutionCommand(
                System.currentTimeMillis().toInt(),
                shell,
                arrayOf("-c", command),
                null, null, "app-shell", false
            )
            val client = ShellEnvironmentCompat(TermuxShellEnvironment())
            val task = try {
                TermuxTaskCompat.execute(context, ec, null, client, false)
            } catch (e: Exception) {
                return@withContext Pair(-1, e.message ?: "执行失败")
            }

            val deadline = System.currentTimeMillis() + timeout * 1000L
            while (System.currentTimeMillis() < deadline) {
                delay(150)
                if (ec.hasExecuted() || ec.resultData.exitCode != null) break
            }
            runCatching { task?.killIfExecuting(context, false) }

            val rd = ec.resultData
            val out = synchronized(rd.stdout) { rd.stdout.toString() }
            val err = synchronized(rd.stderr) { rd.stderr.toString() }
            val code = rd.exitCode ?: -1
            Pair(code, if (out.isNotBlank()) out else err)
        }

    /**
     * 流式执行 shell 命令。每 150ms 读取一次 stdout/stderr 增量，
     * 通过 onOutput 回调实时推送。
     */
    suspend fun execStreaming(
        context: Context,
        command: String,
        timeout: Int = 60,
        onOutput: (String) -> Unit,
        stdin: Channel<String>? = null
    ): Pair<Int, String> = withContext(Dispatchers.IO) {
        val shell = resolveShell()
        if (shell == null) return@withContext Pair(-1, "找不到 shell")

        val ec = ExecutionCommand(
            System.currentTimeMillis().toInt(),
            shell,
            arrayOf("-c", command),
            null, null, "app-shell", false
        )
        val client = ShellEnvironmentCompat(TermuxShellEnvironment())
        val task = try {
            TermuxTaskCompat.execute(context, ec, null, client, false)
        } catch (e: Exception) {
            return@withContext Pair(-1, e.message ?: "执行失败")
        }

        var lastStdoutLen = 0
        var lastStderrLen = 0
        val deadline = System.currentTimeMillis() + timeout * 1000L
        while (System.currentTimeMillis() < deadline) {
            delay(150)
            val rd = ec.resultData
            // 与 StreamGobbler 的 stringWriter.append 共用同一把锁读取：
            // StringBuilder 非线程安全，全新环境首次 pkg update 输出量大，
            // 读 length/substring 与写 append 并发会竞争并触发 ART 隐式检查 SIGSEGV。
            val delta = synchronized(rd.stdout) {
                val outLen = rd.stdout.length
                val sb = StringBuilder()
                if (outLen > lastStdoutLen) {
                    sb.append(rd.stdout.substring(lastStdoutLen))
                }
                lastStdoutLen = outLen
                sb
            }.let { outSb ->
                synchronized(rd.stderr) {
                    val errLen = rd.stderr.length
                    if (errLen > lastStderrLen) {
                        outSb.append(rd.stderr.substring(lastStderrLen))
                    }
                    lastStderrLen = errLen
                    outSb.toString()
                }
            }
            if (delta.isNotBlank()) onOutput(delta)
            // 交互式输入：把页面经 stdin 通道提交的答案转交给进程标准输入，让 apt/dpkg 的提示得以继续
            if (stdin != null) {
                var received = stdin.tryReceive().getOrNull()
                while (received != null) {
                    try {
                        task?.getProcess()?.outputStream?.let { os ->
                            os.write((received + "\n").toByteArray())
                            os.flush()
                        }
                    } catch (_: Throwable) {
                        // 进程可能已退出，忽略写入失败
                    }
                    received = stdin.tryReceive().getOrNull()
                }
            }
            if (ec.hasExecuted() || rd.exitCode != null) break
        }
        runCatching { task?.killIfExecuting(context, false) }

        val rd = ec.resultData
        val out = synchronized(rd.stdout) { rd.stdout.toString() }
        val err = synchronized(rd.stderr) { rd.stderr.toString() }
        val code = rd.exitCode ?: -1
        val fullOut = if (out.isNotBlank()) out else err
        Pair(code, fullOut)
    }

    private fun resolveShell(): String? {
        val binDir = TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH
        if (binDir.isNotEmpty()) {
            for (name in arrayOf("bash", "login", "zsh", "sh")) {
                val f = File(binDir, name)
                if (f.exists() && f.canExecute()) return f.absolutePath
            }
        }
        val prefix = TermuxConstants.TERMUX_PREFIX_DIR_PATH
        for (name in arrayOf("bash", "sh")) {
            val f = File("$prefix/bin", name)
            if (f.exists() && f.canExecute()) return f.absolutePath
        }
        return null
    }
}

data class PackageInfo(
    val name: String,
    val version: String = "",
    val description: String = "",
    val isInstalled: Boolean = false,
    val homepage: String = "",
    val depends: List<String> = emptyList(),
    val maintainer: String = "",
    val conflicts: List<String> = emptyList(),
    val license: String = "",
    val size: String = "",
    val section: String = "",
    /** 可用升级的候选版本号；仅探测到升级时由调用方赋值，null 表示未探测到升级 */
    val upgradeToVersion: String? = null
) {
    fun resolveSection(): String = section.ifBlank { SectionClassifier.classify(name) }

    /** 已安装且探测到候选新版本 = 可升级 */
    val isUpgradable: Boolean
        get() = isInstalled && !upgradeToVersion.isNullOrBlank()
}

/**
 * 解析 apt 依赖/冲突条目字符串，分离纯包名和版本限制。
 *
 * apt 版本限制格式: 包名 (操作符 版本号)
 * 操作符: << (早于), < (早于或等于), = (等于), >= (晚于或等于), >> (晚于)
 *
 * 示例:
 *   "ruby-2 (= 2.7.6-1)" -> PkgDep(name="ruby-2", versionConstraint="= 2.7.6-1")
 *   "python (>= 10.1.0)" -> PkgDep(name="python", versionConstraint=">= 10.1.0")
 *   "zlib1g"             -> PkgDep(name="zlib1g", versionConstraint=null)
 */
data class PkgDep(
    val name: String,
    val versionConstraint: String?
)

private val depVersionRegex = Regex("^([a-zA-Z0-9][a-zA-Z0-9+._-]*)\\s*(?:\\((<<|<=|=|>=|>>)\\s+([^)]+)\\))?\\s*$")

fun parsePkgDep(raw: String): PkgDep {
    val trimmed = raw.trim()
    val match = depVersionRegex.find(trimmed)
    return if (match != null) {
        val name = match.groupValues[1]
        val op = match.groupValues[2]
        val ver = match.groupValues[3]
        val constraint = if (op.isNotEmpty() && ver.isNotEmpty()) "$op $ver" else null
        PkgDep(name = name, versionConstraint = constraint)
    } else {
        // 无法解析时退化为去掉括号内容
        val parenIdx = trimmed.indexOf('(')
        if (parenIdx > 0) {
            PkgDep(name = trimmed.substring(0, parenIdx).trim(), versionConstraint = null)
        } else {
            PkgDep(name = trimmed, versionConstraint = null)
        }
    }
}

/**
 * 语义化版本号比较：按 . 拆分各段，按整数优先、字符串次之逐段比较。
 * 返回 <0 / 0 / >0 分别表示 a<b / a==b / a>b。
 * 这是 apt 的通用近似实现（termux 上版本格式比较规整，足够用）。
 */
fun compareVersions(a: String, b: String): Int {
    val la = a.trim().split('.', '-', '_')
    val lb = b.trim().split('.', '-', '_')
    val maxLen = maxOf(la.size, lb.size)
    for (i in 0 until maxLen) {
        val sa = la.getOrNull(i) ?: ""
        val sb = lb.getOrNull(i) ?: ""
        if (sa == sb) continue
        val ia = sa.toLongOrNull()
        val ib = sb.toLongOrNull()
        val cmp = when {
            ia != null && ib != null -> ia.compareTo(ib)
            ia != null -> -1           // 数字 < 字符串
            ib != null -> 1
            else -> sa.compareTo(sb)
        }
        if (cmp != 0) return cmp
    }
    return 0
}

/**
 * 判断已安装版本是否满足 apt 版本约束。
 *
 * @param installedVer 已安装版本号，如 "1.2.3"
 * @param constraint 约束字符串，如 ">= 1.0.0"、"= 2.0"、"<< 3"
 * @return true 满足或没有约束；false 不满足；null 无法判断（约束格式异常）
 */
fun checkVersionConstraint(installedVer: String, constraint: String?): Boolean? {
    if (constraint.isNullOrBlank()) return true
    val trimmed = constraint.trim()
    val (op, ver) = when {
        trimmed.startsWith(">= ") -> ">=" to trimmed.removePrefix(">= ").trim()
        trimmed.startsWith("<= ") -> "<=" to trimmed.removePrefix("<= ").trim()
        trimmed.startsWith(">> ") -> ">>" to trimmed.removePrefix(">> ").trim()
        trimmed.startsWith("<< ") -> "<<" to trimmed.removePrefix("<< ").trim()
        trimmed.startsWith("= ") -> "=" to trimmed.removePrefix("= ").trim()
        trimmed.startsWith(">=") -> ">=" to trimmed.removePrefix(">=").trim()
        trimmed.startsWith("<=") -> "<=" to trimmed.removePrefix("<=").trim()
        trimmed.startsWith(">>") -> ">>" to trimmed.removePrefix(">>").trim()
        trimmed.startsWith("<<") -> "<<" to trimmed.removePrefix("<<").trim()
        trimmed.startsWith("=") -> "=" to trimmed.removePrefix("=").trim()
        else -> return null
    }
    val cmp = compareVersions(installedVer, ver)
    return when (op) {
        ">=" -> cmp >= 0
        "<=" -> cmp <= 0
        "=" -> cmp == 0
        ">>" -> cmp > 0
        "<<" -> cmp < 0
        else -> null
    }
}

object PkgRepo {

    /**
     * 把任意字符串转成 sh 的单引号字面量，防止命令注入。
     *
     * 所有 `AppShell.exec()` 最终都走 `sh -c "<command>"`，因此任何拼接进命令的
     * 用户输入（搜索关键字等）都必须先经过这里。否则关键字里的 `;` `$(...)`、
     * 反引号、`&&` 会被 shell 当作语法执行，造成命令注入；即便不含恶意字符，
     * 空格也会让 `pkg search` 收到被拆开的多个参数。
     */
    private fun shq(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    suspend fun getInstalled(context: Context): List<PackageInfo> {
        val (code, output) = AppShell.exec(context, "pkg list-installed 2>/dev/null")
        if (code != 0) return emptyList()
        val result = mutableListOf<PackageInfo>()
        for (line in output.lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("Last")) continue
            val nameVersion = trimmed.substringBefore('\t')
            val slashIdx = nameVersion.indexOf('/')
            if (slashIdx > 0) {
                val name = nameVersion.substring(0, slashIdx)
                val version = nameVersion.substring(slashIdx + 1)
                if (name.isNotBlank()) result.add(PackageInfo(name, version, isInstalled = true))
            }
        }
        return result
    }

    suspend fun getAvailableAll(context: Context): List<PackageInfo> {
        val (code, output) = AppShell.exec(context, "pkg list-all 2>/dev/null", timeout = 60)
        if (code != 0) return emptyList()
        val installedNames = getInstalledNames(context)
        val result = mutableListOf<PackageInfo>()
        val seen = mutableSetOf<String>()
        val pkgNameRegex = Regex("^[a-z0-9][a-z0-9+._-]*$")
        for (line in output.lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("Last")) continue
            if (trimmed.startsWith("Installed package ")) continue
            // Skip repository URL lines and apt repo markers
            if (trimmed.contains("://")) continue
            if (trimmed.startsWith("[") && "]" in trimmed) continue
            val slashIdx = trimmed.indexOf('/')
            if (slashIdx > 0) {
                val beforeSlash = trimmed.substring(0, slashIdx).trim()
                val actualName = if (beforeSlash.startsWith("Package ")) {
                    beforeSlash.removePrefix("Package ").trim()
                } else {
                    beforeSlash
                }
                val versionPart = trimmed.substring(slashIdx + 1).substringBefore(' ').trim()
                if (actualName.isNotBlank() && actualName !in seen && actualName !in installedNames
                    && pkgNameRegex.matches(actualName)) {
                    seen.add(actualName)
                    result.add(PackageInfo(actualName, versionPart, isInstalled = false))
                }
            }
        }
        return result
    }

    suspend fun searchAvailable(context: Context, keyword: String): List<PackageInfo> {
        if (keyword.isBlank()) return emptyList()
        val (code, output) = AppShell.exec(context, "pkg search ${shq(keyword)} 2>/dev/null")
        if (code != 0) return emptyList()
        val result = mutableListOf<PackageInfo>()
        val installedNames = getInstalledNames(context)
        val seen = mutableSetOf<String>()
        val pkgNameRegex = Regex("^[a-z0-9][a-z0-9+._-]*$")
        for (line in output.lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            // Skip repository URL lines and apt repo markers
            if (trimmed.contains("://")) continue
            if (trimmed.startsWith("[") && "]" in trimmed) continue
            val slashIdx = trimmed.indexOf('/')
            if (slashIdx > 0) {
                val beforeSlash = trimmed.substring(0, slashIdx).trim()
                val actualName = if (beforeSlash.contains("package", ignoreCase = true)) {
                    beforeSlash.substringAfterLast(' ').ifBlank { beforeSlash }
                } else {
                    beforeSlash
                }
                val versionPart = trimmed.substring(slashIdx + 1).substringBefore(' ').trim()
                if (actualName.isNotBlank() && actualName !in seen && pkgNameRegex.matches(actualName)) {
                    seen.add(actualName)
                    result.add(
                        PackageInfo(
                            name = actualName,
                            version = versionPart,
                            isInstalled = installedNames.contains(actualName)
                        )
                    )
                }
            }
        }
        return result
    }

    suspend fun getDetail(context: Context, name: String): PackageInfo? {
        val installed = getInstalledNames(context)
        val (code, output) = AppShell.exec(context, "pkg show ${shq(name)} 2>/dev/null")
        if (code != 0 && output.isBlank()) return null

        val fields = mutableMapOf<String, String>()
        var lastKey = ""
        for (rawLine in output.lines()) {
            val line = rawLine
            if (line.startsWith(" ") || line.startsWith("\t")) {
                if (lastKey.isNotEmpty()) fields[lastKey] = (fields[lastKey] ?: "") + "\n" + line.trim()
            } else if (":" in line) {
                val colonIdx = line.indexOf(':')
                val key = line.substring(0, colonIdx).trim()
                val value = line.substring(colonIdx + 1).trim()
                lastKey = key
                fields[key] = value
            }
        }

        val depends = (fields["Depends"] ?: "").split(',').map { it.trim() }.filter { it.isNotBlank() }
        val conflicts = (fields["Conflicts"] ?: "").split(',').map { it.trim() }.filter { it.isNotBlank() }

        return PackageInfo(
            name = fields["Package"] ?: name,
            version = fields["Version"] ?: "",
            description = fields["Description"] ?: "",
            homepage = fields["Homepage"] ?: "",
            depends = depends,
            isInstalled = installed.contains(name),
            maintainer = fields["Maintainer"] ?: "",
            conflicts = conflicts,
            license = fields["License"] ?: "",
            size = fields["Size"] ?: "",
            section = fields["Section"] ?: ""
        )
    }

    suspend fun install(context: Context, name: String, onOutput: ((String) -> Unit)? = null, stdin: Channel<String>? = null): Pair<Boolean, String> {
        val cmd = "export DEBIAN_FRONTEND=noninteractive && pkg install -y ${shq(name)} 2>&1"
        val (code, output) = if (onOutput != null) AppShell.execStreaming(context, cmd, timeout = 180, onOutput = onOutput, stdin = stdin)
                             else AppShell.exec(context, cmd, timeout = 180)
        return (code == 0) to output
    }

    /**
     * 运行 `apt-get -s install <name>` 模拟安装，解析 apt 给出的解决方案计划。
     * 用于判断：apt 能否成功安装；会自动移除哪些冲突包；整体是否可解。
     *
     * 返回 null 表示模拟命令本身失败（网络、锁、apt 异常等），无法判断。
     */
    data class AptSimResult(
        val feasible: Boolean,              // apt 认为安装可解
        val willRemovePackages: Set<String> // apt 计划移除的包名（冲突方）
    )

    suspend fun aptSimulateInstall(context: Context, name: String): AptSimResult? {
        val cmd = "apt-get -s install ${shq(name)} 2>&1"
        val (code, output) = AppShell.exec(context, cmd, timeout = 30)
        if (code != 0 && !output.contains("Unable to locate package")) {
            // 0 = 成功；apt 不可解时也可能返回非零但关键看输出内容
        }
        val trimmed = output.trim()
        if (trimmed.isBlank()) return null

        val willRemove = mutableSetOf<String>()
        var feasible = true

        for (line in trimmed.lines()) {
            val l = line.trim()
            when {
                // Remv <pkg> [version] [reason]  ← apt 计划移除的包
                l.startsWith("Remv ") -> {
                    val parts = l.removePrefix("Remv ").split(' ', '\t')
                    if (parts.isNotEmpty()) willRemove.add(parts[0])
                }
                l.startsWith("Conf ") -> { /* 正常安装计划行 */ }
                l.startsWith("Inst ") -> { /* 正常安装计划行 */ }
                l.startsWith("Break ") -> { /* apt 自动降级解 */ }
                // 不可解的标志
                "Unable to correct problems" in l ||
                "has unmet dependencies" in l ||
                "held broken" in l ||
                l.startsWith("E: ") -> feasible = false
            }
        }
        return AptSimResult(feasible = feasible, willRemovePackages = willRemove)
    }

    /**
     * 运行 `apt-get -s remove <name>` 模拟卸载，解析 apt 计划连带移除的所有包。
     * 用于普通卸载前提示"卸载这个包会把哪些反向依赖也卸了"。
     */
    suspend fun aptSimulateRemove(context: Context, name: String): AptSimResult? {
        val cmd = "apt-get -s remove ${shq(name)} 2>&1"
        val (code, output) = AppShell.exec(context, cmd, timeout = 30)
        if (code != 0) { /* 卸载几乎不会返回不可解，忽略错误码 */ }
        val trimmed = output.trim()
        if (trimmed.isBlank()) return null

        val willRemove = mutableSetOf<String>()
        var feasible = true

        for (line in trimmed.lines()) {
            val l = line.trim()
            when {
                l.startsWith("Remv ") -> {
                    val parts = l.removePrefix("Remv ").split(' ', '\t')
                    if (parts.isNotEmpty()) willRemove.add(parts[0])
                }
                l.startsWith("Inst ") -> { /* 意外安装行（降级解等） */ }
                "Unable to correct problems" in l ||
                "has unmet dependencies" in l ||
                l.startsWith("E: ") -> feasible = false
            }
        }
        // 模拟目标包本身一定会被移除，保险起见
        willRemove.add(name)
        return AptSimResult(feasible = feasible, willRemovePackages = willRemove)
    }

    suspend fun uninstall(context: Context, name: String, onOutput: ((String) -> Unit)? = null, stdin: Channel<String>? = null): Pair<Boolean, String> {
        val cmd = "export DEBIAN_FRONTEND=noninteractive && pkg uninstall -y ${shq(name)} 2>&1"
        val (code, output) = if (onOutput != null) AppShell.execStreaming(context, cmd, timeout = 60, onOutput = onOutput, stdin = stdin)
                             else AppShell.exec(context, cmd, timeout = 60)
        return (code == 0) to output
    }

    suspend fun update(context: Context, onOutput: ((String) -> Unit)? = null, stdin: Channel<String>? = null): Pair<Boolean, String> {
        val cmd = "export DEBIAN_FRONTEND=noninteractive && pkg update 2>&1"
        val (code, output) = if (onOutput != null) AppShell.execStreaming(context, cmd, timeout = 180, onOutput = onOutput, stdin = stdin)
                             else AppShell.exec(context, cmd, timeout = 180)
        return (code == 0) to output
    }

    suspend fun upgradeAll(context: Context, onOutput: ((String) -> Unit)? = null, stdin: Channel<String>? = null): Pair<Boolean, String> {
        val cmd = "export DEBIAN_FRONTEND=noninteractive && pkg upgrade -y 2>&1"
        val (code, output) = if (onOutput != null) AppShell.execStreaming(context, cmd, timeout = 300, onOutput = onOutput, stdin = stdin)
                             else AppShell.exec(context, cmd, timeout = 300)
        return (code == 0) to output
    }

    /**
     * 升级单个已安装包。apt 对已安装包执行 install 即升级到候选版本（缺失依赖会一并装上），
     * 与安装路径共用同一命令，区别仅在操作语义；交互式提示同样走 stdin 通道。
     */
    suspend fun upgradeSingle(context: Context, name: String, onOutput: ((String) -> Unit)? = null, stdin: Channel<String>? = null): Pair<Boolean, String> {
        val cmd = "export DEBIAN_FRONTEND=noninteractive && pkg install -y ${shq(name)} 2>&1"
        val (code, output) = if (onOutput != null) AppShell.execStreaming(context, cmd, timeout = 180, onOutput = onOutput, stdin = stdin)
                             else AppShell.exec(context, cmd, timeout = 180)
        return (code == 0) to output
    }

    /** 可升级包：已安装版本 → 仓库候选版本 */
    data class UpgradableInfo(
        val name: String,
        val currentVersion: String,
        val newVersion: String
    )

    /**
     * 列出所有存在可用升级的已安装包。
     *
     * 主路径 `apt list --upgradable`（行格式 `<name>/<suite> <new> <arch> [upgradable from: <old>]`）；
     * 主路径失败（旧版 apt 不支持）或输出异常时，兜底解析 `apt-get -s upgrade` 的 Inst 行。
     * 只保留确实已安装、且新旧版本号不同的包。
     */
    suspend fun getUpgradable(context: Context): List<UpgradableInfo> {
        val installedVersions = getInstalled(context).associate { it.name to it.version }
        val result = mutableListOf<UpgradableInfo>()
        val fromRegex = Regex("upgradable from:\\s*([^\\]\\s]+)")

        val (code, output) = AppShell.exec(context, "apt list --upgradable 2>/dev/null", timeout = 60)
        if (code == 0) {
            for (line in output.lines()) {
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("Listing")) continue
                val slashIdx = trimmed.indexOf('/')
                if (slashIdx <= 0) continue
                val name = trimmed.substring(0, slashIdx).trim()
                if (name.isEmpty() || name !in installedVersions) continue
                val tokens = trimmed.substring(slashIdx + 1).trim().split(Regex("\\s+"))
                if (tokens.size < 2) continue
                val newVersion = tokens[1]
                val oldVersion = fromRegex.find(trimmed)?.groupValues?.get(1)
                    ?: installedVersions[name].orEmpty()
                if (newVersion.isNotBlank() && newVersion != oldVersion) {
                    result.add(UpgradableInfo(name, oldVersion, newVersion))
                }
            }
        }

        // 主路径失败（旧版 apt 不支持 list --upgradable）或输出异常（成功但空白）时才兜底，
        // 避免"已全部最新"的常见情况下白跑一次 apt-get -s upgrade
        if (result.isEmpty() && (code != 0 || output.isBlank())) {
            val (code2, output2) = AppShell.exec(context, "apt-get -s upgrade 2>/dev/null", timeout = 60)
            if (code2 == 0) {
                for (line in output2.lines()) {
                    val l = line.trim()
                    if (!l.startsWith("Inst ")) continue
                    val tokens = l.removePrefix("Inst ").split(Regex("\\s+"))
                    if (tokens.isEmpty()) continue
                    val name = tokens[0]
                    if (name.isEmpty() || name !in installedVersions) continue
                    var oldVersion = ""
                    var newVersion = ""
                    for (t in tokens.drop(1)) {
                        when {
                            t.startsWith("[") && t.endsWith("]") -> oldVersion = t.removeSurrounding("[", "]")
                            t.startsWith("(") -> newVersion = t.removePrefix("(").substringBefore(')')
                        }
                    }
                    if (newVersion.isNotBlank() && newVersion != oldVersion) {
                        result.add(
                            UpgradableInfo(
                                name,
                                oldVersion.ifBlank { installedVersions[name].orEmpty() },
                                newVersion
                            )
                        )
                    }
                }
            }
        }

        return result.distinctBy { it.name }.sortedBy { it.name.lowercase() }
    }

    suspend fun hasLocks(context: Context): Boolean {
        val (_, out) = AppShell.exec(context, "pgrep -f 'pkg|apt|dpkg' 2>/dev/null")
        return out.trim().isNotEmpty()
    }

    suspend fun forceRemoveLocks(context: Context): String {
        val prefix = TermuxConstants.TERMUX_PREFIX_DIR_PATH
        val locks = listOf(
            "$prefix/var/lib/apt/lists/lock",
            "$prefix/var/lib/dpkg/lock-frontend",
            "$prefix/var/lib/dpkg/lock",
            "$prefix/var/cache/apt/archives/lock",
            "$prefix/cache/apt/archives/lock"
        )
        val cmd = "rm -f ${locks.joinToString(" ")} 2>&1"
        val (_, out) = AppShell.exec(context, cmd)
        return out
    }

    // ─────────────────── apt / termux-apt-repo 检测与兜底恢复 ────────────────────

    /** 会让软件包管理直接失去功能的关键包——卸载它们会连带搞挂 apt 链路 */
    val CRITICAL_APT_PACKAGES: Set<String> = setOf(
        "apt",
        "apt-static",
        "apt-android-7",
        "apt-android-5",
        "termux-apt-repo",
        "termux-package-manager",
        "dpkg",
        "libdpkg",
        "termux-tools", // 提供 pkg wrapper
    )

    /** apt + pkg + dpkg 三者都能跑 = 软件包管理基础环境完整 */
    suspend fun isAptAvailable(context: Context): Boolean {
        val (code, _) = AppShell.exec(
            context,
            "command -v apt >/dev/null 2>&1 && command -v pkg >/dev/null 2>&1 && command -v dpkg >/dev/null 2>&1"
        )
        return code == 0
    }

    /** termux-apt-repo 是否安装（负责拉仓库索引） */
    suspend fun isTermuxAptRepoInstalled(context: Context): Boolean {
        val (code, _) = AppShell.exec(
            context,
            "command -v termux-apt-repo >/dev/null 2>&1"
        )
        return code == 0
    }

    /**
     * 兜底恢复：依次尝试三条路径，任一成功即返回 (true, 日志)。
     * 1. pkg install termux-apt-repo（apt 还能跑，只是 repo 丢了）
     * 2. 从 termux-packages 主仓库下载 apt / dpkg / termux-apt-repo 的 .deb 然后 dpkg -i
     * 3. 下载失败或 dpkg 也无法运行 → 返回 (false, 失败日志)
     *
     * 返回的 Boolean 表示"apt 链路是否已恢复"，String 是完整日志（供 UI 展示）。
     */
    suspend fun recoverApt(context: Context): Pair<Boolean, String> {
        val sb = StringBuilder()
        val prefix = TermuxConstants.TERMUX_PREFIX_DIR_PATH
        val arch = "aarch64" // Termux 目前最普遍；fallback 会多试
        val candidateArches = listOf("aarch64", "arm", "x86_64", "i686")

        // —— 步骤 0：如果 apt 还能跑，先试 pkg install 补 termux-apt-repo ——
        val (aptCode, _) = AppShell.exec(context, "command -v apt >/dev/null 2>&1")
        if (aptCode == 0) {
            sb.appendLine("[0] apt 可执行，尝试 pkg install termux-apt-repo ...")
            val (code, out) = AppShell.exec(
                context,
                "export DEBIAN_FRONTEND=noninteractive && pkg install -y termux-apt-repo 2>&1",
                timeout = 120
            )
            sb.appendLine(out.takeIf { it.isNotBlank() } ?: "(无输出)")
            if (code == 0 && isAptAvailable(context)) {
                sb.appendLine("✅ 通过 pkg install 恢复成功")
                return true to sb.toString()
            }
            sb.appendLine("❌ pkg install 失败（code=$code）")
        } else {
            sb.appendLine("[0] apt 二进制已丢失，无法通过 pkg 恢复")
        }

        // —— 步骤 1：尝试从 termux-packages 下载 .deb 然后 dpkg -i ——
        // 需要下载的关键包：apt + dpkg + termux-apt-repo
        // 从 apt-cache policy 拿版本号（如果还能跑），否则取仓库最新
        sb.appendLine("[1] 尝试从 termux-packages 下载 deb 进行恢复 ...")
        val dlDir = "$prefix/tmp/apt-recover"
        val (mkdirCode, _) = AppShell.exec(context, "mkdir -p '$dlDir'")
        if (mkdirCode != 0) {
            sb.appendLine("❌ 无法创建临时目录 $dlDir")
            return false to sb.toString()
        }

        val packages = listOf("apt", "dpkg", "termux-apt-repo")
        // Termux 主仓库 URL（含 4 种架构的软映射 aarch64 → stable/aarch64）
        val repoBase = "https://packages.termux.dev/apt/termux-main"

        for (arch in candidateArches) {
            sb.appendLine("  尝试 arch=$arch ...")
            var downloaded = 0
            for (pkgName in packages) {
                val pkgUrl = "$repoBase/pool/stable/${arch.substring(0, 1)}/$pkgName/"
                // 先用 apt-cache 拿版本号（apt 还能跑的情况下）
                var version = ""
                val (cacheCode, cacheOut) = AppShell.exec(
                    context, "apt-cache show $pkgName 2>/dev/null | grep -E '^Version:' | head -1 | awk '{print \$2}'"
                )
                if (cacheCode == 0 && cacheOut.isNotBlank()) {
                    version = cacheOut.trim()
                }
                if (version.isBlank()) {
                    sb.appendLine("    ⚠ 拿不到 $pkgName 的版本号，跳过下载")
                    continue
                }
                // Termux apt 包的文件名规则: <pkgname>_<version>_<arch>.deb
                val debFile = "$dlDir/${pkgName}_${version}_${arch}.deb"
                val dlCmd = "curl -fsSL -o '$debFile' '${pkgUrl}${pkgName}_${version}_${arch}.deb' 2>&1"
                val (dlCode, dlOut) = AppShell.exec(context, dlCmd, timeout = 60)
                if (dlCode == 0 && File(debFile).length() > 0) {
                    downloaded++
                    sb.appendLine("    ✔ 下载 $pkgName ($version)")
                } else {
                    sb.appendLine("    ✘ $pkgName 下载失败: ${dlOut.take(120)}")
                }
            }
            if (downloaded == packages.size) break
        }

        // dpkg -i 所有下载好的 deb
        val debFiles = listOfNotNull(File(dlDir).listFiles { it.name.endsWith(".deb") }?.toList()).flatten()
        if (debFiles.isNotEmpty()) {
            sb.appendLine("  执行 dpkg -i ${debFiles.size} 个包 ...")
            val (dpkgCode, dpkgOut) = AppShell.exec(
                context,
                "dpkg -i ${debFiles.joinToString(" ") { "'$it'" }} 2>&1 || true",
                timeout = 120
            )
            sb.appendLine(dpkgOut.takeIf { it.isNotBlank() } ?: "(无输出)")
            if (isAptAvailable(context)) {
                // 补一下依赖
                AppShell.exec(context, "export DEBIAN_FRONTEND=noninteractive && apt-get install -f -y 2>&1", timeout = 120)
                sb.appendLine("✅ 通过 deb 下载 + dpkg -i 恢复成功")
                return true to sb.toString()
            } else {
                sb.appendLine("❌ dpkg -i 执行后 apt 仍不可用")
            }
        } else {
            sb.appendLine("❌ 全部 deb 下载失败，无可安装文件")
        }

        sb.appendLine("❌ 所有恢复路径均已失败，需要用户手动干预或重装 Termux")
        return false to sb.toString()
    }

    private suspend fun getInstalledNames(context: Context): Set<String> {
        return getInstalled(context).map { it.name }.toSet()
    }

    fun normalizeSectionKey(raw: String): String {
        val r = raw.trim().lowercase()
        if (r.isBlank()) return "other"
        return when {
            r in listOf("python", "python3") -> "python"
            r in listOf("perl") -> "perl"
            r in listOf("ruby") -> "ruby"
            r in listOf("java", "java-vm", "openjdk") -> "java"
            r in listOf("devel", "development") -> "devel"
            r in listOf("libs", "library", "libraries") -> "libs"
            r in listOf("net", "network") -> "net"
            r in listOf("shells") -> "shell"
            r in listOf("editors") -> "editors"
            r in listOf("graphics") -> "graphics"
            r in listOf("video") -> "video"
            r in listOf("sound", "audio") -> "sound"
            r in listOf("x11") -> "x11"
            r in listOf("database", "databases") -> "database"
            r in listOf("admin", "admin/system") -> "admin"
            r in listOf("utils", "misc") -> "utils"
            else -> r
        }
    }

    fun sectionDisplayName(context: Context, key: String): String {
        val resId = when (normalizeSectionKey(key)) {
            "python" -> R.string.pkg_cat_python
            "perl" -> R.string.pkg_cat_perl
            "ruby" -> R.string.pkg_cat_ruby
            "java" -> R.string.pkg_cat_java
            "devel" -> R.string.pkg_cat_devel
            "libs" -> R.string.pkg_cat_libs
            "net" -> R.string.pkg_cat_net
            "shell" -> R.string.pkg_cat_shell
            "editors" -> R.string.pkg_cat_editors
            "graphics" -> R.string.pkg_cat_graphics
            "video" -> R.string.pkg_cat_video
            "sound" -> R.string.pkg_cat_sound
            "x11" -> R.string.pkg_cat_x11
            "database" -> R.string.pkg_cat_database
            "admin" -> R.string.pkg_cat_admin
            "utils" -> R.string.pkg_cat_utils
            else -> R.string.pkg_cat_utils
        }
        return context.getString(resId)
    }
}

/**
 * 分类视图导航栈层级。
 *
 * 分类以**显示名**为标识：sectionDisplayName 会把所有未收录的 key 统一映射成"实用工具"，
 * 因此同一个显示名可能对应多个 section key，按 key 记录无法定位到归并后的分类。
 */
data class PkgNavLevel(
    val label: String?
)

/**
 * 归并后的分类：一个显示名 = 一个分类。
 *
 * [packages] 已按包名去重并排序，详情页按 [label] 取包，保证与列表里的计数一致。
 */
data class PkgCategory(
    val label: String,
    val packages: List<PackageInfo>
)

/** 启发式 section 分类器 */
object SectionClassifier {
    private val RULES: List<Pair<Regex, String>> = listOf(
        Regex("^python[0-9.]*-") to "python",
        Regex("^python$") to "python",
        Regex("^pip[0-9.]*$") to "python",
        Regex("^perl-") to "perl",
        Regex("^perl$") to "perl",
        Regex("^ruby-") to "ruby",
        Regex("^ruby$") to "ruby",
        Regex("^gem$") to "ruby",
        Regex("^openjdk") to "java",
        Regex("^java-") to "java",
        Regex("^kotlin") to "java",
        Regex("^clang") to "devel",
        Regex("^gcc") to "devel",
        Regex("""^g\+\+""") to "devel",
        Regex("^cmake") to "devel",
        Regex("^make$") to "devel",
        Regex("^meson") to "devel",
        Regex("^ninja$") to "devel",
        Regex("^autoconf") to "devel",
        Regex("^automake") to "devel",
        Regex("^libtool") to "devel",
        Regex("^pkg-config") to "devel",
        Regex("^llvm") to "devel",
        Regex("^lldb") to "devel",
        Regex("^golang") to "devel",
        Regex("^rust") to "devel",
        Regex("^cargo$") to "devel",
        Regex("^nodejs") to "devel",
        Regex("^npm$") to "devel",
        Regex("^yarn$") to "devel",
        Regex("^git$") to "vcs",
        Regex("^git-lfs$") to "vcs",
        Regex("^hg$") to "vcs",
        Regex("^svn$") to "vcs",
        Regex("(^|[-_.])dev$") to "libs",
        Regex("-dev$") to "libs",
        Regex("-static$") to "libs",
        Regex("-headers$") to "libs",
        Regex("^lib[a-z0-9]") to "libs",
        Regex("^curl$") to "net",
        Regex("^wget$") to "net",
        Regex("^openssl$") to "net",
        Regex("^openssh$") to "net",
        Regex("^sshpass$") to "net",
        Regex("^nmap$") to "net",
        Regex("^tcpdump$") to "net",
        Regex("^netcat") to "net",
        Regex("^nc$") to "net",
        Regex("^whois$") to "net",
        Regex("^dnsutils$") to "net",
        Regex("^inetutils") to "net",
        Regex("^iproute2$") to "net",
        Regex("^iptables$") to "net",
        Regex("^dhcp$") to "net",
        Regex("^tor$") to "net",
        Regex("^proxychains") to "net",
        Regex("^gnupg") to "net",
        Regex("^bash$") to "shell",
        Regex("^zsh$") to "shell",
        Regex("^fish$") to "shell",
        Regex("^dash$") to "shell",
        Regex("^tcsh$") to "shell",
        Regex("^screen$") to "shell",
        Regex("^tmux$") to "shell",
        Regex("^vim$") to "editors",
        Regex("^nvim$") to "editors",
        Regex("^neovim$") to "editors",
        Regex("^emacs") to "editors",
        Regex("^nano$") to "editors",
        Regex("^micro$") to "editors",
        Regex("^jed$") to "editors",
        Regex("^xorg") to "x11",
        Regex("^xfce") to "x11",
        Regex("^lxde") to "x11",
        Regex("^openbox$") to "x11",
        Regex("^glib$") to "graphics",
        Regex("^imagemagick") to "graphics",
        Regex("^ffmpeg$") to "video",
        Regex("^vlc$") to "video",
        Regex("^mplayer$") to "video",
        Regex("^mpv$") to "video",
        Regex("^pulseaudio") to "sound",
        Regex("^sox$") to "sound",
        Regex("^lame$") to "sound",
        Regex("^sqlite") to "database",
        Regex("^mysql") to "database",
        Regex("^postgresql") to "database",
        Regex("^redis$") to "database",
        Regex("^mongodb") to "database",
        Regex("^busybox") to "utils",
        Regex("^coreutils$") to "utils",
        Regex("^util-linux$") to "utils",
        Regex("^findutils$") to "utils",
        Regex("^grep$") to "utils",
        Regex("^sed$") to "utils",
        Regex("^awk$") to "utils",
        Regex("^gawk$") to "utils",
        Regex("^tar$") to "utils",
        Regex("^gzip$") to "utils",
        Regex("^bzip2$") to "utils",
        Regex("^xz-utils$") to "utils",
        Regex("^zip$") to "utils",
        Regex("^unzip$") to "utils",
        Regex("^7zip") to "utils",
        Regex("^rsync$") to "utils",
        Regex("^time$") to "utils",
        Regex("^which$") to "utils",
        Regex("^file$") to "utils",
        Regex("^bc$") to "math",
        Regex("^dc$") to "math",
    )

    fun classify(name: String): String {
        val n = name.lowercase()
        for ((re, section) in RULES) {
            if (re.containsMatchIn(n)) return section
        }
        return "other"
    }
}

@Composable
fun PackageManagerScreen(
    navBarBottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
    onBackPressed: () -> Unit = {}
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    // 本页在 MainScreen 取景层之外，自建一层供玻璃顶栏折射页面内容
    val glassPage = rememberGlassPageBackdrop()
    val scrollBehavior = MiuixScrollBehavior()
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(0) }
    var installedList by remember { mutableStateOf<List<PackageInfo>>(emptyList()) }
    var availableList by remember { mutableStateOf<List<PackageInfo>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var loadingAvailable by remember { mutableStateOf(false) }
    // 页面路由：列表 / 软件包详情 / 软件包升级页（AnimatedContent 目标态）
    var route by remember { mutableStateOf<PkgRoute>(PkgRoute.List) }
    // 详情页返回落点：从升级页进详情时回到升级页，否则回列表
    var detailReturnRoute by remember { mutableStateOf<PkgRoute>(PkgRoute.List) }
    // 可升级包（已安装且 apt 探测到候选新版本）：置顶入口、列表标签与升级页的数据源
    var upgradableList by remember { mutableStateOf<List<PkgRepo.UpgradableInfo>>(emptyList()) }

    // 包任务页返回结果：刷新列表并给出结果反馈
    val taskLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val data = result.data
        val ok = data?.getBooleanExtra(PackageTaskActivity.EXTRA_SUCCESS, false) ?: false
        val op = data?.getStringExtra(PackageTaskActivity.EXTRA_OPERATION)?.let {
            runCatching { LiveUpdateState.PkgOperation.valueOf(it) }.getOrNull()
        }
        scope.launch {
            installedList = PkgRepo.getInstalled(context)
            upgradableList = PkgRepo.getUpgradable(context)
            if (ok && op == LiveUpdateState.PkgOperation.UPDATE && searchQuery.isBlank()) {
                availableList = PkgRepo.getAvailableAll(context)
            }
        }
        val toast = when (op) {
            LiveUpdateState.PkgOperation.INSTALL -> if (ok) "安装成功" else "安装失败"
            LiveUpdateState.PkgOperation.UNINSTALL -> if (ok) "卸载成功" else "卸载失败"
            LiveUpdateState.PkgOperation.UPDATE -> if (ok) "刷新成功" else "刷新失败"
            LiveUpdateState.PkgOperation.UPGRADE -> if (ok) "升级成功" else "升级失败"
            null -> if (ok) "操作成功" else "操作失败"
        }
        Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
    }

    // apt 兜底恢复 UI state
    var aptRecoveryStep by remember { mutableStateOf<Int?>(null) } // null=未触发, 0=尝试中, 1=恢复中, 2=恢复失败
    var aptRecoveryLog by remember { mutableStateOf("") }

    // 分类视图状态
    val pkgPrefs = remember {
        context.getSharedPreferences("app_settings", android.content.Context.MODE_PRIVATE)
    }
    val pkgViewMode by remember { mutableStateOf(pkgPrefs.getInt("KEY_PKG_VIEW_MODE", 0)) }
    var navStack by remember {
        mutableStateOf(listOf(PkgNavLevel(label = null)))
    }
    val currentLabel: String? = navStack.lastOrNull()?.label

    // ---- 派生列表：分类归并 / 去重 / 排序 ----
    // 这些计算原先写在 LazyColumn 的 content lambda 里。顶栏收展是逐帧动画，每帧重组
    // 都要对全量包跑一遍 section 分类（section 为空时走正则启发式，未安装 tab 数千条），
    // 主线程被占满就掉帧。提到 remember 后只在输入变化时算一次。
    val rawList: List<PackageInfo> = remember(
        searchQuery, selectedTab, installedList, availableList, upgradableList
    ) {
        // 已安装条目按 apt 探测结果注入候选版本，供列表"可升级"标签与详情页升级态使用
        val upgradeMap = upgradableList.associate { it.name to it.newVersion }
        fun withUpgrade(p: PackageInfo): PackageInfo =
            if (p.isInstalled && upgradeMap.containsKey(p.name)) p.copy(upgradeToVersion = upgradeMap[p.name])
            else p
        if (searchQuery.isNotBlank()) {
            val q = searchQuery.lowercase()
            val installedMatch = installedList.filter { it.name.lowercase().contains(q) }
            val availableMatch = availableList.filter { it.name.lowercase().contains(q) }
            (installedMatch + availableMatch).distinctBy { it.name }.map { withUpgrade(it) }
        } else if (selectedTab == 0) {
            installedList.distinctBy { it.name }.map { withUpgrade(it) }
        } else availableList
    }

    val showCategory = pkgViewMode == 0 && searchQuery.isBlank()
    val isCategoryRoot = showCategory && navStack.size == 1
    val isCategoryDetail = showCategory && navStack.size > 1

    // 按**显示名**分组而非 section key：不同 key 可能显示成同一个名字（未收录 key 全部
    // 落到"实用工具"），按 key 分组会在列表里出现多个同名分类。同名分类在此合并为一个，
    // 条目按包名去重后排序。
    val categories: List<PkgCategory> = remember(rawList, showCategory, context) {
        if (!showCategory) emptyList() else {
            rawList
                // 先按规范化后的 key 分桶：启发式 classify 每条只跑一次
                .groupBy { pkg -> PkgRepo.normalizeSectionKey(pkg.resolveSection()) }
                .entries
                // 再按显示名归并：getString 只对十几个 key 调用，而不是每包一次
                .groupBy { (key, _) -> PkgRepo.sectionDisplayName(context, key) }
                .map { (label, groups) ->
                    PkgCategory(
                        label = label,
                        packages = groups
                            .flatMap { it.value }
                            .distinctBy { it.name }
                            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
                    )
                }
                .sortedWith(
                    compareByDescending<PkgCategory> { it.packages.size }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label }
                )
        }
    }

    // 分类详情：按归并后的分类取包（而不是拿 section key 去跟原始 section 硬比，
    // 那样 python3 这类 key 会被规范化前后不一致漏掉）。
    val displayList: List<PackageInfo> = remember(rawList, categories, isCategoryDetail, currentLabel) {
        if (!isCategoryDetail) rawList
        else categories.firstOrNull { it.label == currentLabel }?.packages ?: emptyList()
    }

    // 切分类 / 换 tab / 进出搜索时回到顶部并让顶栏复位到展开态：
    // 否则上一级的滚动位置会残留，新列表明明在顶部、顶栏却停在收缩态。
    // 搜索逐字输入不参与复位（用 isBlank 而不是 searchQuery 本身），
    // 否则每敲一个字符都会把翻着结果的人强行拉回顶部。
    LaunchedEffect(navStack, selectedTab, searchQuery.isBlank()) {
        listState.scrollToItem(0)
        scrollBehavior.state.heightOffset = 0f
    }

    // 观察 LiveUpdateState — 顶栏后台任务按钮 + 任务状态恢复
    val pkgStateSnap by LiveUpdateState.pkgState.collectAsState()

    // 后台任务完成（用户提前离开任务页，结果不会经 taskLauncher 回来）→ 静默刷新列表与可升级状态
    LaunchedEffect(pkgStateSnap) {
        val s = pkgStateSnap
        if (s != null && s.finished) {
            installedList = PkgRepo.getInstalled(context)
            upgradableList = PkgRepo.getUpgradable(context)
        }
    }

    LaunchedEffect(Unit) {
        isLoading = true
        // —— 入口 apt 可用性检测 + 兜底恢复 ——
        if (!PkgRepo.isAptAvailable(context)) {
            aptRecoveryStep = 0
            aptRecoveryLog = "apt / pkg / dpkg 链路检测失败，正在尝试自动恢复 ..."
            delay(400) // 给 UI 一帧时间渲染
            aptRecoveryStep = 1
            val (ok, log) = PkgRepo.recoverApt(context)
            aptRecoveryLog = log
            if (!ok) {
                aptRecoveryStep = 2
                // 恢复失败：OverlayDialog 弹窗报错，isLoading 保持 true，页面停在 loading
                // 等用户确认后按 onBackPressed 退出
                isLoading = false
                return@LaunchedEffect
            }
            aptRecoveryStep = null
            Toast.makeText(context, "apt 已恢复，正在加载软件包列表 ...", Toast.LENGTH_SHORT).show()
        }
        installedList = PkgRepo.getInstalled(context)
        upgradableList = PkgRepo.getUpgradable(context)
        isLoading = false
    }



    LaunchedEffect(searchQuery, selectedTab) {
        if (searchQuery.isBlank()) {
            if (selectedTab == 1) {
                loadingAvailable = true
                availableList = PkgRepo.getAvailableAll(context)
                loadingAvailable = false
            }
        } else {
            loadingAvailable = true
            delay(300)
            availableList = PkgRepo.searchAvailable(context, searchQuery)
            loadingAvailable = false
        }
    }


    // 统一返回栈：详情回到来源页（列表/升级页），升级页回到列表，列表层先退搜索再退分类
    BackHandler {
        when (route) {
            is PkgRoute.Detail -> route = detailReturnRoute
            is PkgRoute.Upgrade -> route = PkgRoute.List
            PkgRoute.List -> when {
                searchQuery.isNotBlank() -> searchQuery = ""
                navStack.size > 1 -> navStack = navStack.dropLast(1)
                else -> onBackPressed()
            }
        }
    }

    // 不透明的主题背景：详情页转场的交叉淡化期间（fadeIn/fadeOut 两侧 alpha 同时 <1）
    // 若直接透出窗口底色，会出现颜色闪烁。垫一层背景色后转场始终在主题底色上进行。
    // 这里取 colorScheme.surface 而不是 background：miuix 暗色模式下 background 是
    // 0xFF242424 灰色、surface 是纯黑，而 Scaffold / Card 都用 surface，交叉淡化时
    // 需要跟它们对齐，否则会漏出一层灰底；亮色下 surface 是 0xFFF7F7F7（近白），
    // 跟 background 的纯白视觉差异可忽略。
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface)
    ) {
    AnimatedContent(
        targetState = route,
        transitionSpec = {
            val enterSlide = slideInHorizontally(
                animationSpec = tween(AppMotion.SLOW, easing = AppMotion.Push),
            ) { if (targetState is PkgRoute.List) -it / 3 else it }
            val enterFade = fadeIn(
                animationSpec = tween(AppMotion.NORMAL, easing = AppMotion.SoftOut),
            )
            val exitSlide = slideOutHorizontally(
                animationSpec = tween(AppMotion.NORMAL + 40, easing = AppMotion.SoftIn),
            ) { if (targetState is PkgRoute.List) it else -it / 3 }
            val exitFade = fadeOut(
                animationSpec = tween(AppMotion.FAST, easing = AppMotion.SoftIn),
            )
            (enterSlide + enterFade) togetherWith (exitSlide + exitFade)
        },
        label = "pkg-route-anim"
    ) { current ->
        when (current) {
            is PkgRoute.Detail -> PackageDetailScreen(
                pkg = current.pkg,
                navBarBottomPadding = navBarBottomPadding,
                onBack = { route = detailReturnRoute },
                onOpenPackageDetail = { dep ->
                    // 依赖/冲突包也可能有可用升级：按当前探测结果注入，保持升级态一致
                    route = PkgRoute.Detail(
                        dep.copy(
                            upgradeToVersion = upgradableList.firstOrNull { it.name == dep.name }?.newVersion
                                ?: dep.upgradeToVersion
                        )
                    )
                },
                onChanged = { success ->
                    scope.launch {
                        installedList = PkgRepo.getInstalled(context)
                        upgradableList = PkgRepo.getUpgradable(context)
                        if (searchQuery.isNotBlank()) {
                            availableList = PkgRepo.searchAvailable(context, searchQuery)
                        }
                    }
                    if (success) {
                        Toast.makeText(context, "操作成功", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "操作失败，请检查日志", Toast.LENGTH_SHORT).show()
                    }
                    route = detailReturnRoute
                }
            )
            is PkgRoute.Upgrade -> PackageUpgradeScreen(
                upgradableList = upgradableList,
                navBarBottomPadding = navBarBottomPadding,
                taskLauncher = taskLauncher,
                onBack = { route = PkgRoute.List },
                onOpenDetail = { pkg ->
                    detailReturnRoute = PkgRoute.Upgrade
                    route = PkgRoute.Detail(pkg)
                },
                onUpgradableListChanged = { upgradableList = it }
            )
            PkgRoute.List -> {
            Scaffold(
                contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
                topBar = {
                    GlassTopAppBar(
                        progressiveBlur = LocalGlassProgressiveBlur.current,
                        title = currentLabel ?: "软件包管理",
                        isContentScrolled = listState.canScrollBackward,
                        backdrop = glassPage.backdrop,
                        scrollBehavior = scrollBehavior,
                        navigationIcon = {
                            GlassIconButton(onClick = {
                                if (searchQuery.isNotBlank()) searchQuery = ""
                                else if (navStack.size > 1) navStack = navStack.dropLast(1)
                                else onBackPressed()
                            }) {
                                Icon(
                                    imageVector = MiuixIcons.Glass.ChevronBackward,
                                    contentDescription = stringResource(R.string.back),
                                    tint = MiuixTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        },
                        actions = {
                            // 后台任务入口 — 有包任务（运行中或刚完成）时显示，点击回到任务页
                            if (pkgStateSnap != null) {
                                GlassIconButton(
                                    onClick = { taskLauncher.launch(PackageTaskActivity.restoreIntent(context)) }
                                ) {
                                    if (pkgStateSnap!!.finished) {
                                        Icon(
                                            imageVector = MiuixIcons.Glass.Ok,
                                            contentDescription = "查看任务结果",
                                            tint = MiuixTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = MiuixIcons.Glass.Play,
                                            contentDescription = stringResource(R.string.resume_background),
                                            tint = MiuixTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                            GlassIconButton(
                                onClick = {
                                    taskLauncher.launch(
                                        PackageTaskActivity.newTaskIntent(context, LiveUpdateState.PkgOperation.UPDATE, "")
                                    )
                                }
                            ) {
                                Icon(
                                    imageVector = MiuixIcons.Glass.Refresh,
                                    contentDescription = stringResource(R.string.refresh_sources),
                                    tint = MiuixTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    )
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .then(glassPage.contentModifier)
                        .fillMaxSize()
                        // 取景层内必须有不透明 Miuix 底色：Scaffold 的 containerColor 在捕获
                        // 节点之外，带区模糊采到「透明=黑」会出墨团（同关于页注释、MainScreen
                        // 页面自绘背景的口径）。background 在 padding 之前，铺满整个捕获节点。
                        .background(MiuixTheme.colorScheme.surface)
                        // 顶部的搜索栏与 tab 是固定条，必须停在玻璃顶栏下方；列表本身仍会滚到顶栏之下。
                        .padding(top = topBarClearance(innerPadding))
                        .padding(pagePaddingWithoutTop(innerPadding))
                ) {
                    val searchFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
                    var searchBarActivated by remember { mutableStateOf(false) }
                    SearchBar(
                        modifier = Modifier.padding(horizontal = KiSpace.screen, vertical = KiSpace.md),
                        inputField = {
                            InputField(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it; searchBarActivated = true },
                                onSearch = { },
                                expanded = searchBarActivated,
                                onExpandedChange = { searchBarActivated = it },
                                label = "搜索软件包"
                            )
                        },
                        expanded = searchBarActivated,
                        onExpandedChange = { searchBarActivated = it }
                    ) { }

                    if (searchQuery.isBlank()) {
                        TabRowWithContour(
                            tabs = listOf("已安装 (${installedList.size})", "未安装"),
                            selectedTabIndex = selectedTab,
                            onTabSelected = { selectedTab = it },
                            modifier = Modifier.padding(horizontal = KiSpace.screen, vertical = KiSpace.md)
                        )
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        if (isLoading || loadingAvailable) {
                            CircularProgressIndicator(
                                modifier = Modifier.align(Alignment.Center)
                            )
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
                                verticalArrangement = Arrangement.spacedBy(KiSpace.gutter),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                    start = KiSpace.screen, end = KiSpace.screen,
                                    top = KiSpace.xs, bottom = KiContentBottomGap
                                )
                            ) {
                                // 已安装 tab 根级（分类/列表视图）置顶「可升级」入口，无可用升级包时自动隐藏
                                val showUpgradableEntry = selectedTab == 0 && searchQuery.isBlank() &&
                                    navStack.size == 1 && upgradableList.isNotEmpty()
                                if (showUpgradableEntry) {
                                    item(key = "pkg-upgradable-entry") {
                                        UpgradableEntry(
                                            count = upgradableList.size,
                                            onClick = { route = PkgRoute.Upgrade }
                                        )
                                    }
                                }
                                // === 分类根级: 显示分类网格 ===
                                if (isCategoryRoot) {
                                    if (categories.isEmpty()) {
                                        item {
                                            EmptyStateView(
                                                message = if (selectedTab == 0)
                                                    context.getString(R.string.pkg_empty_installed)
                                                else
                                                    context.getString(R.string.pkg_empty_available)
                                            )
                                        }
                                    } else {
                                        itemsIndexed(categories, key = { _, it -> it.label }) { index, category ->
                                            CategoryEntry(
                                                modifier = Modifier.appListItemEntrance(index = index),
                                                label = category.label,
                                                count = category.packages.size,
                                                onClick = {
                                                    navStack = navStack + PkgNavLevel(label = category.label)
                                                }
                                            )
                                        }
                                    }
                                // === 列表(普通/分类详情/搜索) ===
                                } else if (displayList.isEmpty()) {
                                    item {
                                        EmptyStateView(
                                            message = when {
                                                searchQuery.isNotBlank() ->
                                                    context.getString(R.string.pkg_empty_search)
                                                isCategoryDetail ->
                                                    context.getString(R.string.pkg_empty_section)
                                                selectedTab == 0 ->
                                                    context.getString(R.string.pkg_empty_installed)
                                                else ->
                                                    context.getString(R.string.pkg_empty_available)
                                            }
                                        )
                                    }
                                } else {
                                    // key 让切分类/搜索时同名的条目复用组合，避免整列表重建造成的抖动
                                    itemsIndexed(displayList, key = { _, pkg -> pkg.name }) { index, pkg ->
                                        PackageCard(
                                            modifier = Modifier.appListItemEntrance(index = index),
                                            pkg = pkg,
                                            onClick = {
                                                detailReturnRoute = PkgRoute.List
                                                route = PkgRoute.Detail(pkg)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
    }

    // —— apt 兜底恢复对话框 ——
    OverlayDialog(
        show = aptRecoveryStep != null,
        title = when (aptRecoveryStep) {
            0 -> "检测 apt 链路"
            1 -> "尝试自动恢复"
            else -> "apt 恢复失败"
        },
        summary = when (aptRecoveryStep) {
            0 -> "正在检测 apt / pkg / dpkg 是否可执行 ..."
            1 -> "软件包管理依赖 apt 链路，正在尝试自动恢复 ..."
            else -> "自动恢复失败，请手动干预或重装 Termux 后再试"
        },
        onDismissRequest = { if (aptRecoveryStep == 2) onBackPressed() },
        content = {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = KiSpace.lg),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (aptRecoveryStep == 0 || aptRecoveryStep == 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            size = 24.dp,
                            strokeWidth = 3.dp
                        )
                        Spacer(Modifier.width(KiSpace.lg))
                        Text(
                            text = "正在处理 ...",
                            fontSize = KiType.body,
                            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                    Spacer(Modifier.height(KiSpace.lg))
                }

                if (aptRecoveryStep == 2) {
                    Text(
                        text = "软件包管理功能无法正常运行",
                        fontSize = KiType.body,
                        fontWeight = FontWeight.SemiBold,
                        color = kiStatusColor(KiStatus.Danger)
                    )
                    Spacer(Modifier.height(KiSpace.lg))
                }

                if (aptRecoveryLog.isNotBlank()) {
                    Box(
                        modifier = Modifier.fillMaxWidth()
                            .height(240.dp)
                            .background(
                                color = MiuixTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(KiRadius.xs)
                            )
                            .padding(KiSpace.lg)
                    ) {
                        Text(
                            text = aptRecoveryLog,
                            fontSize = KiType.eyebrow,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            lineHeight = 15.sp,
                            modifier = Modifier.verticalScroll(rememberScrollState())
                        )
                    }
                    Spacer(Modifier.height(KiSpace.lg))
                }

                if (aptRecoveryStep == 2) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        TextButton(
                            text = "退出软件包管理",
                            onClick = { onBackPressed() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun PackageCard(
    pkg: PackageInfo,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    MiuixCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = KiRadius.card
    ) {
        ArrowPreference(
            title = pkg.name,
            summary = pkg.version.ifBlank { "未知版本" },
            onClick = onClick,
            endActions = {
                // 已安装且有可用升级：在「已安装」标签前追加「可升级」标签
                if (pkg.isUpgradable) {
                    KiTintBox(
                        color = kiStatusColor(KiStatus.Warning),
                        shape = RoundedCornerShape(KiRadius.sm)
                    ) {
                        Text(
                            text = "可升级",
                            fontSize = KiType.label,
                            color = kiStatusColor(KiStatus.Warning),
                            modifier = Modifier.padding(horizontal = KiSpace.md, vertical = KiSpace.xs)
                        )
                    }
                    Spacer(Modifier.width(KiSpace.sm))
                }
                val badgeColor =
                    if (pkg.isInstalled) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary
                KiTintBox(
                    color = badgeColor,
                    shape = RoundedCornerShape(KiRadius.sm)
                ) {
                    Text(
                        text = if (pkg.isInstalled) "已安装" else "可安装",
                        fontSize = KiType.label,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = KiSpace.md, vertical = KiSpace.xs)
                    )
                }
            }
        )
    }
}

/**
 * 已安装 tab 根级置顶的「可升级」入口：点击进入软件包升级页。
 */
@Composable
private fun UpgradableEntry(
    count: Int,
    onClick: () -> Unit
) {
    MiuixCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = KiRadius.card
    ) {
        ArrowPreference(
            title = "可升级",
            summary = "$count 个软件包可升级",
            onClick = onClick,
            startAction = {
                Icon(
                    imageVector = MiuixIcons.Glass.Download,
                    contentDescription = null,
                    tint = kiStatusColor(KiStatus.Warning),
                    modifier = Modifier.size(22.dp)
                )
            }
        )
    }
}

@Composable
internal fun EmptyStateView(message: String) {
    // 升级页也走这个入口，保留函数签名只替换视觉，避免两页各写一套空状态。
    KiEmptyState(
        title = message,
        iconPainter = painterResource(R.drawable.ic_package),
    )
}

@Composable
private fun CategoryEntry(
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    MiuixCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = KiRadius.card
    ) {
        ArrowPreference(
            title = label,
            summary = "$count 个软件包",
            onClick = onClick,
            startAction = {
                Icon(
                    painter = painterResource(R.drawable.ic_folder),
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        )
    }
}
