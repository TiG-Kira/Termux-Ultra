package com.termux.app.compose

import java.io.File

/**
 * 从 shell 命令行中识别「即将执行的脚本文件」。
 *
 * 设计目标：
 * 1. 纯解析、零 IO、零外部进程，供 hook 命中后服务端快速分析（hook 侧只在
 *    DEBUG trap 里做纯 bash 预筛，不会为日常命令调用到这里）。
 * 2. 覆盖常见脚本执行形式：
 *    - 直接执行：`~/test.sh`、`./test.sh`、`/path/test.sh`、`test.sh`、`~/bin/test`
 *    - 解释器：`bash ~/test.sh`、`sh -x test.sh`、`zsh -c '...'`（-c 不视为脚本文件）
 *    - source：`source ~/.bashrc`、`. ./env.sh`
 *    - 前缀执行器 / 环境变量：`FOO=1 ~/test.sh`、`env FOO=1 bash ~/test.sh`、
 *      `nohup ~/test.sh`、`timeout 10 ~/test.sh`、`sudo ~/test.sh`
 * 3. 不会把普通命令的参数误判为脚本：`cat ~/test.sh`、`vim test.sh`、
 *    `git diff test.sh` 均返回 null。
 */
object ScriptCommandParser {

    private val SHELL_INTERPRETERS = setOf("bash", "sh", "zsh", "ksh", "dash", "fish")

    private val PREFIX_COMMANDS = setOf(
        "env", "nohup", "nice", "setsid", "stdbuf", "time", "timeout",
        "xargs", "busybox", "command", "exec", "builtin", "watch", "strace",
        "eval", "sudo", "doas", "pkexec"
    )

    private val SHELL_SCRIPT_SUFFIXES = listOf(
        ".sh", ".bash", ".zsh", ".ksh", ".dash", ".fish"
    )

    private val ASSIGNMENT = Regex("""^[A-Za-z_][A-Za-z0-9_]*=.*""")
    private val DURATION = Regex("""^\d+(?:\.\d+)?[smhd]?$""")
    private val OPTION_WITH_ARG = setOf(
        "-u", "--user", "-g", "--group", "-C", "-p", "--prompt",
        "-h", "--host", "-r", "--role", "-t", "--type", "-o", "-e", "-n"
    )

    /**
     * 脚本执行方式。
     * @param path 命令行中出现的脚本路径/命令名（可能带 `~`、`$HOME` 等，尚未展开）
     * @param explicitScriptRunner true 表示通过 `bash script`、`source script` 等方式显式按脚本读取，
     *                             此时不要求文件有可执行位；直接执行路径通常需要可执行位。
     */
    data class Invocation(
        val path: String,
        val explicitScriptRunner: Boolean
    )

    /**
     * 从命令行提取脚本调用信息；不是脚本执行则返回 null。
     */
    fun extractInvocation(command: String?): Invocation? {
        if (command.isNullOrBlank()) return null
        val tokens = tokenize(command)
        if (tokens.isEmpty()) return null

        var i = 0
        while (i < tokens.size && ASSIGNMENT.matches(tokens[i])) i++
        if (i >= tokens.size) return null

        // 剥离前缀执行器（env/nohup/command/exec/timeout/sudo/eval...）
        while (i < tokens.size && tokens[i] in PREFIX_COMMANDS) {
            val prefix = tokens[i]
            i++
            // 前缀自身的选项与选项参数
            while (i < tokens.size) {
                val t = tokens[i]
                if (t == "--") {
                    i++
                    break
                }
                if (t in OPTION_WITH_ARG) {
                    i += 2
                    continue
                }
                if (t.startsWith("-") && t.length > 1) {
                    i++
                    continue
                }
                if (ASSIGNMENT.matches(t)) {
                    i++
                    continue
                }
                break
            }
            // timeout DURATION COMMAND / nice 5 COMMAND
            if (prefix == "timeout" && i < tokens.size && DURATION.matches(tokens[i])) {
                i++
            }
            while (i < tokens.size && ASSIGNMENT.matches(tokens[i])) i++
            if (i >= tokens.size) return null
        }

        if (i >= tokens.size) return null
        val cmd = tokens[i]

        // source / . 内置命令
        if (cmd == "source" || cmd == ".") {
            var j = i + 1
            while (j < tokens.size && tokens[j].startsWith("-") && tokens[j] != "-") j++
            val path = tokens.getOrNull(j) ?: return null
            return Invocation(path, explicitScriptRunner = true)
        }

        // shell 解释器：bash/sh/zsh/ksh/dash/fish [options] script [args]
        if (cmd in SHELL_INTERPRETERS || cmd.substringAfterLast('/') in SHELL_INTERPRETERS) {
            var j = i + 1
            while (j < tokens.size) {
                val t = tokens[j]
                if (t == "--") {
                    j++
                    break
                }
                if (t.startsWith("-") && t.length > 1) {
                    // 短选项簇里含 c 表示 -c 内联命令，不是脚本文件
                    if (!t.startsWith("--") && t.drop(1).contains('c')) return null
                    if (t == "-o" || t == "+o" || t == "-O" || t == "+O") {
                        j += 2
                    } else {
                        j++
                    }
                    continue
                }
                break
            }
            val path = tokens.getOrNull(j) ?: return null
            return Invocation(path, explicitScriptRunner = true)
        }

        // 直接执行脚本文件（路径 / 带 shell 后缀的命令名 / 相对路径）
        if (isDirectScriptCandidate(cmd)) {
            return Invocation(cmd, explicitScriptRunner = false)
        }
        return null
    }

    fun extractScriptPath(command: String?): String? = extractInvocation(command)?.path

    /**
     * 展开路径中的 `~`、`$HOME`、`${HOME}`、`$PWD`、`${PWD}`。
     * 相对路径保持相对，由调用方按 shell cwd、home、PATH 依次解析。
     */
    fun expandPath(path: String, home: String, cwd: String? = null): String {
        var p = stripQuotes(path.trim())
        if (p.isEmpty()) return p
        val homeNorm = home.trimEnd('/')
        val cwdNorm = cwd?.trimEnd('/')

        when {
            p == "~" -> return homeNorm
            p.startsWith("~/") -> return homeNorm + p.substring(1)
            p == "\$HOME" || p == "\${HOME}" -> return homeNorm
            p.startsWith("\$HOME/") -> return homeNorm + p.substring(5)
            p.startsWith("\${HOME}/") -> return homeNorm + p.substring(7)
        }
        if (!cwdNorm.isNullOrEmpty()) {
            when {
                p == "\$PWD" || p == "\${PWD}" -> return cwdNorm
                p.startsWith("\$PWD/") -> return cwdNorm + p.substring(4)
                p.startsWith("\${PWD}/") -> return cwdNorm + p.substring(6)
            }
        }
        return p
    }

    /**
     * 给定命令行脚本路径，生成待检查的文件候选（纯字符串路径，按优先级排序）。
     * 绝对路径只返回一个；相对路径先按 cwd，再按 home，最后当裸命令名在 PATH 中查找。
     */
    fun candidatePaths(path: String, home: String, cwd: String?, pathEnv: String?): List<String> {
        val expanded = expandPath(path, home, cwd)
        if (expanded.isEmpty()) return emptyList()
        if (expanded.startsWith("/")) return listOf(expanded)

        val out = LinkedHashSet<String>()
        if (!cwd.isNullOrBlank()) out.add(File(cwd, expanded).path)
        out.add(File(home, expanded).path)

        if (!expanded.contains('/') && !pathEnv.isNullOrBlank()) {
            for (dir in pathEnv.split(':')) {
                val d = dir.trim()
                if (d.isEmpty()) continue
                val expandedDir = expandPath(d, home, cwd)
                out.add(File(expandedDir, expanded).path)
            }
        }
        return out.toList()
    }

    private fun isDirectScriptCandidate(cmd: String): Boolean {
        if (cmd.isEmpty()) return false
        if (cmd.startsWith("/") || cmd.startsWith("./") || cmd.startsWith("../") ||
            cmd.startsWith("~/") || cmd.startsWith("\$HOME/") || cmd.startsWith("\${HOME}/") ||
            cmd.startsWith("\$PWD/") || cmd.startsWith("\${PWD}/")
        ) return true
        if (cmd.contains('/')) return true
        val lower = cmd.lowercase()
        return SHELL_SCRIPT_SUFFIXES.any { lower.endsWith(it) }
    }

    fun looksLikeShellScriptSuffix(path: String): Boolean {
        val lower = path.lowercase()
        return SHELL_SCRIPT_SUFFIXES.any { lower.endsWith(it) }
    }

    private fun stripQuotes(value: String): String {
        val v = value.trim()
        if (v.length >= 2) {
            val first = v.first()
            val last = v.last()
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return v.substring(1, v.length - 1)
            }
        }
        return v
    }

    /**
     * shell 风格轻量分词：支持单双引号、反斜杠转义，遇到 ; | & < > 等元字符停止。
     */
    private fun tokenize(command: String): List<String> {
        val result = ArrayList<String>()
        val cur = StringBuilder()
        var quote: Char? = null
        var hasToken = false
        var i = 0
        val len = command.length
        while (i < len) {
            val c = command[i]
            if (quote != null) {
                if (c == quote) {
                    quote = null
                    i++
                    continue
                }
                if (quote == '"' && c == '\\' && i + 1 < len) {
                    val next = command[i + 1]
                    if (next == '"' || next == '\\' || next == '\$' || next == '`') {
                        cur.append(next)
                        hasToken = true
                        i += 2
                        continue
                    }
                }
                cur.append(c)
                hasToken = true
                i++
                continue
            }
            when {
                c == '\'' || c == '"' -> {
                    quote = c
                    hasToken = true
                    i++
                }
                c == '\\' && i + 1 < len -> {
                    cur.append(command[i + 1])
                    hasToken = true
                    i += 2
                }
                c.isWhitespace() || c == ';' || c == '|' || c == '&' ||
                    c == '<' || c == '>' || c == '(' || c == ')' || c == '\n' -> {
                    if (hasToken) {
                        result.add(cur.toString())
                        cur.clear()
                        hasToken = false
                    }
                    // 重定向/分隔符之后的内容不是同一个简单命令，停止解析
                    if (c == ';' || c == '|' || c == '&' || c == '\n') break
                    i++
                }
                else -> {
                    cur.append(c)
                    hasToken = true
                    i++
                }
            }
        }
        if (hasToken) result.add(cur.toString())
        return result
    }
}
