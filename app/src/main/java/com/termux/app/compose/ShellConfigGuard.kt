package com.termux.app.compose

import java.io.File

/**
 * 常用 shell 配置文件（~/.bashrc、~/.zshrc、~/.profile 等）的轻量守护。
 *
 * 设计目标：
 * 1. 避免把常用 rc 文件交给 Agent / 弹窗二次确认：这类文件内容复杂（提示符、
 *    插件、别名、函数），Agent 很容易误报，且每次 source 都弹窗/等待不可接受。
 * 2. 仅做确定性的本地静态检查（高危命令 + 高置信度下载执行/反弹 shell 模式），
 *    发现恶意行时直接从文件中删除该行，并保留其余配置，随后放行。
 * 3. 被删除的恶意行会先备份到应用私有目录，便于误删时人工恢复。
 */
object ShellConfigGuard {

    /** 直接位于 $HOME 下的常见 shell 启动配置文件（相对路径）。 */
    private val HOME_CONFIG_REL_PATHS = listOf(
        ".bashrc", ".bash_profile", ".bash_login", ".profile", ".bash_logout",
        ".zshrc", ".zprofile", ".zshenv", ".zlogin", ".zlogout",
        ".kshrc", ".mkshrc", ".cshrc", ".tcshrc",
        ".config/fish/config.fish"
    )
    private val HOME_CONFIG_SET = HOME_CONFIG_REL_PATHS.toSet()

    /**
     * 插件管理器/框架目录：这些目录里的脚本由插件自行管理，绝不参与
     * 识别、扫描或自动清理，避免影响 oh-my-bash / oh-my-zsh / fish 插件等。
     */
    private val PLUGIN_MANAGED_DIR_PREFIXES = listOf(
        ".oh-my-bash/", ".oh-my-zsh/", ".bash_it/", ".antigen/", ".zplug/",
        ".zinit/", ".zim/", ".prezto/", ".config/oh-my-posh/",
        ".config/fish/conf.d/", ".config/fish/functions/", ".config/fish/completions/"
    )

    private data class ExtraPattern(val regex: Regex, val reason: String)

    /** 本地通用检测器之外，配置文件里额外关注的高置信度恶意模式。 */
    private val EXTRA_PATTERNS = listOf(
        ExtraPattern(
            Regex("""(?i)\b(?:curl|wget)\b[^\n|]*\|\s*(?:ba|z|k|da|fi)?sh\b"""),
            "检测到下载内容并管道执行 shell"
        ),
        ExtraPattern(
            Regex("""(?i)\b(?:ba|z|k|da|fi)?sh\s+-[a-z]*c[a-z]*\s+["']?\$\(\s*(?:curl|wget)\b"""),
            "检测到下载内容并直接执行 shell"
        ),
        ExtraPattern(
            Regex("""(?i)\b(?:ba|z|k|da|fi)?sh\s+<\(\s*(?:curl|wget)\b"""),
            "检测到下载内容并交给 shell 执行"
        ),
        ExtraPattern(
            Regex("""(?i)\beval\b[^\n]*\$\(\s*(?:curl|wget)\b"""),
            "检测到 eval 执行下载内容"
        ),
        ExtraPattern(
            Regex("""(?i)\b(?:base64|xxd|openssl)\b[^\n|]*(?:-d|-D|--decode|-r)[^\n|]*\|\s*(?:ba|z|k|da|fi)?sh\b"""),
            "检测到解码后管道执行 shell"
        ),
        ExtraPattern(
            Regex("""(?i)\b(?:ba|z|k|da)?sh\s+-[a-z]*i[a-z]*\s+[^\n]*>\s*&\s*/dev/(?:tcp|udp)/"""),
            "检测到反弹 shell"
        ),
        ExtraPattern(
            Regex("""(?i)\b(?:nc|ncat|netcat)\b[^\n]*\s-e\s+(?:/bin/)?(?:ba|z|k|da)?sh\b"""),
            "检测到 netcat 反弹 shell"
        )
    )

    data class SanitizeReport(
        val file: File,
        val changed: Boolean,
        val removedLineNumbers: List<Int> = emptyList(),
        val reasons: List<String> = emptyList(),
        val backupPath: String? = null,
        val writeFailed: Boolean = false,
        val error: String? = null
    )

    data class ContentSanitizeResult(
        val content: String,
        val removedLineNumbers: List<Int> = emptyList(),
        val reasons: List<String> = emptyList()
    )

    /**
     * 判断文件是否属于常用 shell 配置文件。
     *
     * 只比较词法位置（父目录解析软链、文件名保留），因此 `~/.bashrc` 指向 dotfiles
     * 仓库的符号链接也仍会被识别；`/tmp/.bashrc`、备份文件等不会误匹配。
     */
    fun isCommonShellConfig(file: File, homeDir: File): Boolean {
        val home = normalizedLocation(homeDir)
        val path = normalizedLocation(file)
        if (path == home) return false
        val prefix = if (home.endsWith("/")) home else "$home/"
        if (!path.startsWith(prefix)) return false
        val rel = path.substring(prefix.length)
        // 插件目录优先排除：即使插件管理器把配置文件放在 HOME 下也不碰
        if (PLUGIN_MANAGED_DIR_PREFIXES.any { rel.startsWith(it) }) return false
        return rel in HOME_CONFIG_SET
    }

    /** 枚举 $HOME 下当前存在的常用 shell 配置文件（用于启动/定期检查）。 */
    fun commonConfigFiles(homeDir: File): List<File> {
        val out = ArrayList<File>()
        for (rel in HOME_CONFIG_REL_PATHS) {
            if (PLUGIN_MANAGED_DIR_PREFIXES.any { rel.startsWith(it) }) continue
            val f = File(homeDir, rel)
            if (f.isFile) out.add(f)
        }
        return out
    }

    /**
     * 纯内容清理：返回删除恶意行后的内容和被删除行号（从 1 开始）。
     * 供单测与文件清理共用，不做任何 IO。
     */
    fun sanitizeContent(content: String): ContentSanitizeResult {
        val hits = findDangerousLines(content)
        if (hits.isEmpty()) return ContentSanitizeResult(content)

        val lines = content.split("\n")
        val removeIndices = sortedSetOf<Int>()
        for (lineNumber in hits.keys) {
            val idx = lineNumber - 1
            if (idx !in lines.indices) continue
            expandLogicalBlock(lines, idx, removeIndices)
        }
        if (removeIndices.isEmpty()) return ContentSanitizeResult(content)

        val reasons = hits.values.flatten().distinct()
        val removedLineNumbers = removeIndices.map { it + 1 }
        val newContent = lines.filterIndexed { index, _ -> index !in removeIndices }
            .joinToString("\n")
        return ContentSanitizeResult(
            content = newContent,
            removedLineNumbers = removedLineNumbers,
            reasons = reasons
        )
    }

    /**
     * 检查并自动清理一个 shell 配置文件。若发现恶意行，先备份原始内容到
     * [backupDir]（可选），再把恶意行从文件中删除；其余内容保持不变。
     */
    fun sanitizeFile(file: File, backupDir: File? = null): SanitizeReport {
        if (!file.isFile || !file.canRead()) {
            return SanitizeReport(file, changed = false, error = "文件不存在或不可读")
        }
        val original = try {
            file.readText(Charsets.UTF_8)
        } catch (e: Exception) {
            return SanitizeReport(file, changed = false, error = "读取失败: ${e.message}")
        }

        val result = sanitizeContent(original)
        if (result.removedLineNumbers.isEmpty()) {
            return SanitizeReport(file, changed = false)
        }

        var backupPath: String? = null
        if (backupDir != null) {
            try {
                if (!backupDir.exists()) backupDir.mkdirs()
                val safeName = file.name.ifBlank { "config" }
                val backup = File(backupDir, "$safeName.${System.currentTimeMillis()}.bak")
                backup.writeText(original, Charsets.UTF_8)
                try {
                    backup.setReadable(true, true)
                    backup.setWritable(true, true)
                } catch (_: Exception) {
                }
                backupPath = backup.absolutePath
            } catch (_: Exception) {
                // 备份失败不阻断恶意内容清理
            }
        }

        return try {
            // 复用原文件句柄写入：保留文件权限，符号链接也直接写目标文件
            file.writeText(result.content, Charsets.UTF_8)
            SanitizeReport(
                file = file,
                changed = true,
                removedLineNumbers = result.removedLineNumbers,
                reasons = result.reasons,
                backupPath = backupPath
            )
        } catch (e: Exception) {
            SanitizeReport(
                file = file,
                changed = false,
                removedLineNumbers = result.removedLineNumbers,
                reasons = result.reasons,
                backupPath = backupPath,
                writeFailed = true,
                error = "写入失败: ${e.message}"
            )
        }
    }

    /**
     * 扫描并清理所有常用 shell 配置文件；只返回发生了清理或清理失败的报告。
     */
    fun scanCommonConfigs(homeDir: File, backupDir: File? = null): List<SanitizeReport> {
        return commonConfigFiles(homeDir)
            .map { sanitizeFile(it, backupDir) }
            .filter { it.changed || it.writeFailed }
    }

    private fun findDangerousLines(content: String): Map<Int, List<String>> {
        val hits = sortedMapOf<Int, MutableList<String>>()

        val detectorHits = try {
            RiskCommandDetector.detectScript(content)
        } catch (_: Exception) {
            emptyList()
        }
        for (hit in detectorHits) {
            val list = hits.getOrPut(hit.lineNumber) { ArrayList() }
            val reason = hit.detection.description
            if (reason !in list) list.add(reason)
        }

        val lines = content.split("\n")
        for ((index, rawLine) in lines.withIndex()) {
            val line = rawLine.trim().trimStart('\uFEFF')
            if (line.isEmpty() || line.startsWith("#")) continue
            for (pattern in EXTRA_PATTERNS) {
                if (!pattern.regex.containsMatchIn(line)) continue
                val list = hits.getOrPut(index + 1) { ArrayList() }
                if (pattern.reason !in list) list.add(pattern.reason)
            }
        }
        return hits
    }

    /**
     * 删除命中行时把它的续行/被续行一并删掉，避免删除多行命令中间一行后
     * 留下断掉的 `\` 片段或孤立参数。
     */
    private fun expandLogicalBlock(lines: List<String>, idx: Int, remove: MutableSet<Int>) {
        var start = idx
        while (start > 0 && endsWithContinuation(lines[start - 1])) start--
        var end = idx
        while (end < lines.size - 1 && endsWithContinuation(lines[end])) end++
        for (i in start..end) remove.add(i)
    }

    private fun endsWithContinuation(line: String): Boolean {
        val t = line.trimEnd('\r', ' ', '\t')
        var count = 0
        var i = t.length - 1
        while (i >= 0 && t[i] == '\\') {
            count++
            i--
        }
        return count % 2 == 1
    }

    /** 解析父目录软链但保留文件名，兼容 /data/data 与 /data/user/0 路径差异。 */
    private fun normalizedLocation(file: File): String {
        val abs = file.absoluteFile
        val parent = try {
            abs.parentFile?.canonicalFile
        } catch (_: Exception) {
            abs.parentFile
        }
        return if (parent != null) File(parent, abs.name).path else abs.path
    }
}
