package com.termux.app.compose

import com.google.gson.JsonParser
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.util.Base64
import java.util.concurrent.TimeUnit

/** 一条网络搜索结果。 */
data class WebSearchResult(
    val title: String,
    val url: String,
    val snippet: String
)

/** 一个抓取到的网页（正文已去除 HTML 标签）。 */
data class WebPageContent(
    val title: String,
    val url: String,
    val text: String
)

/**
 * Termux Agent 的原生联网能力：网页搜索与网页抓取。
 *
 * 不依赖终端会话或 curl / python，直接走 OkHttp；HTML 解析与文本清洗都写成纯 Kotlin，
 * 方便在 JVM 单测里用固定 HTML 片段覆盖。
 *
 * 搜索后端按可用性依次回退：Bing（国内/国际都可访问）→ DuckDuckGo HTML →
 * DuckDuckGo Instant Answer API。抓取只允许 http/https，响应体上限 2MB，
 * 正文按 [maxChars] 截断后再交给模型。
 */
object AiTermuxWeb {

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
    const val DEFAULT_FETCH_CHARS = 12_000
    const val MAX_FETCH_CHARS = 30_000

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    // ---------------------------------------------------------------------
    // 对外入口（均为阻塞调用，调用方应放在 Dispatchers.IO）
    // ---------------------------------------------------------------------

    /**
     * 搜索网页。按 Bing → DuckDuckGo HTML → DuckDuckGo Instant Answer 顺序回退。
     * @throws IOException 所有后端都请求失败时抛出；后端正常但无结果时返回空列表
     */
    fun search(query: String, maxResults: Int = 5): List<WebSearchResult> {
        val q = query.trim()
        if (q.isEmpty()) throw IOException("搜索关键词为空")
        val limit = maxResults.coerceIn(1, 10)

        var lastError: Throwable? = null
        var anyRequestSucceeded = false

        runProvider({ bingSearch(q, limit) }).let { result ->
            anyRequestSucceeded = anyRequestSucceeded || result.completed
            if (result.items.isNotEmpty()) return result.items
            if (result.error != null) lastError = result.error
        }
        runProvider({ duckDuckGoSearch(q, limit) }).let { result ->
            anyRequestSucceeded = anyRequestSucceeded || result.completed
            if (result.items.isNotEmpty()) return result.items
            if (result.error != null) lastError = result.error
        }
        runProvider({ instantAnswerSearch(q, limit) }).let { result ->
            anyRequestSucceeded = anyRequestSucceeded || result.completed
            if (result.items.isNotEmpty()) return result.items
            if (result.error != null) lastError = result.error
        }

        if (!anyRequestSucceeded && lastError != null) {
            val error = lastError
            val reason = error.message?.takeIf { it.isNotBlank() }
                ?: error.javaClass.simpleName
                ?: "网络不可用"
            throw IOException("联网搜索失败：$reason")
        }
        return emptyList()
    }

    private data class ProviderResult(
        val items: List<WebSearchResult> = emptyList(),
        val completed: Boolean = false,
        val error: Throwable? = null
    )

    private inline fun runProvider(block: () -> List<WebSearchResult>): ProviderResult {
        return try {
            ProviderResult(items = block(), completed = true)
        } catch (e: Exception) {
            ProviderResult(completed = false, error = e)
        }
    }

    /**
     * 抓取网页并提取可读正文。
     * @throws IOException 参数非法、网络错误或 HTTP 非 2xx 时抛出
     */
    fun fetch(url: String, maxChars: Int = DEFAULT_FETCH_CHARS): WebPageContent {
        val normalized = normalizeUrl(url)
        val httpUrl = normalized.toHttpUrlOrNull()
            ?: throw IOException("无效的 URL（仅支持 http/https）：$url")
        if (httpUrl.scheme != "http" && httpUrl.scheme != "https") {
            throw IOException("仅支持 http/https 链接：$url")
        }
        val limit = maxChars.coerceIn(500, MAX_FETCH_CHARS)

        val request = Request.Builder()
            .url(httpUrl)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,text/plain;q=0.8,*/*;q=0.5")
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.7")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} ${response.message}".trim())
            }
            val finalUrl = response.request.url.toString()
            val contentType = response.header("Content-Type").orEmpty().lowercase()
            val bodyText = response.peekBody(MAX_RESPONSE_BYTES.toLong()).string()
            val looksHtml = contentType.contains("html") ||
                contentType.contains("xml") ||
                (contentType.isBlank() && Regex("""<html|<body|<div|<p\b""", RegexOption.IGNORE_CASE).containsMatchIn(bodyText))

            if (looksHtml) {
                val title = extractHtmlTitle(bodyText).ifBlank { response.request.url.host }
                val text = htmlToText(bodyText, limit)
                return WebPageContent(title = title, url = finalUrl, text = text)
            }

            val plain = bodyText.trim()
            val text = if (plain.length > limit) {
                plain.take(limit) + "\n...(内容已截断，共 ${plain.length} 字符)"
            } else {
                plain
            }
            return WebPageContent(
                title = response.request.url.host,
                url = finalUrl,
                text = text.ifBlank { "(页面内容为空)" }
            )
        }
    }

    // ---------------------------------------------------------------------
    // 各搜索后端
    // ---------------------------------------------------------------------

    private fun bingSearch(query: String, limit: Int): List<WebSearchResult> {
        val url = "https://www.bing.com/search?q=${encode(query)}&setlang=zh-Hans"
        val html = httpGetText(url)
        return parseBingResults(html, limit)
    }

    private fun duckDuckGoSearch(query: String, limit: Int): List<WebSearchResult> {
        val url = "https://html.duckduckgo.com/html/?q=${encode(query)}"
        val html = httpGetText(url)
        return parseDuckDuckGoResults(html, limit)
    }

    private fun instantAnswerSearch(query: String, limit: Int): List<WebSearchResult> {
        val url = "https://api.duckduckgo.com/?q=${encode(query)}&format=json&no_html=1&skip_disambig=1"
        val body = httpGetText(url)
        return parseInstantAnswer(body, query, limit)
    }

    private fun httpGetText(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/json;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.7")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            response.body.byteStream().use { input ->
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_RESPONSE_BYTES) {
                        out.write(buf, 0, read - (total - MAX_RESPONSE_BYTES))
                        break
                    }
                    out.write(buf, 0, read)
                }
            }
            return out.toByteArray().toString(Charsets.UTF_8)
        }
    }

    // ---------------------------------------------------------------------
    // HTML / JSON 解析（纯函数，便于单测）
    // ---------------------------------------------------------------------

    /** 解析 Bing 搜索结果页的 `li.b_algo` 区块。 */
    fun parseBingResults(html: String, maxResults: Int = 5): List<WebSearchResult> {
        val out = mutableListOf<WebSearchResult>()
        val seen = mutableSetOf<String>()
        val blockRegex = Regex(
            """<li[^>]*class="[^"]*\bb_algo\b[^"]*"[^>]*>.*?</li>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        for (blockMatch in blockRegex.findAll(html)) {
            if (out.size >= maxResults) break
            val block = blockMatch.value
            val h2Match = Regex("""<h2[^>]*>(.*?)</h2>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                .find(block) ?: continue
            val title = cleanInlineText(h2Match.groupValues[1])
            if (title.isBlank()) continue

            val hrefBeforeH2 = Regex(
                """<a\b[^>]*\bhref="([^"]+)"[^>]*>\s*<h2\b""",
                setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
            ).find(block)?.groupValues?.get(1)
            val hrefInsideH2 = Regex(
                """<a\b[^>]*\bhref="([^"]+)"[^>]*>""",
                RegexOption.IGNORE_CASE
            ).find(h2Match.value)?.groupValues?.get(1)
            val anyHttpHref = Regex(
                """<a\b[^>]*\bhref="((?:https?:)?//[^"]+)"[^>]*>""",
                RegexOption.IGNORE_CASE
            ).find(block)?.groupValues?.get(1)
            val rawHref = hrefInsideH2 ?: hrefBeforeH2 ?: anyHttpHref ?: continue
            val url = resolveResultUrl(rawHref)
            if (url.isBlank() || !seen.add(url)) continue

            val snippetRaw = Regex("""<p[^>]*>(.*?)</p>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                .find(block)?.groupValues?.get(1)
                ?: Regex(
                    """<div[^>]*class="[^"]*b_caption[^"]*"[^>]*>(.*?)</div>""",
                    setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
                ).find(block)?.groupValues?.get(1)
                .orEmpty()
            val snippet = cleanInlineText(snippetRaw).take(500)

            out.add(WebSearchResult(title = title, url = url, snippet = snippet))
        }
        return out
    }

    /** 解析 DuckDuckGo HTML 版结果页（`result__a` / `result__snippet`）。 */
    fun parseDuckDuckGoResults(html: String, maxResults: Int = 5): List<WebSearchResult> {
        val out = mutableListOf<WebSearchResult>()
        val seen = mutableSetOf<String>()

        val anchors = Regex(
            """<a\b([^>]*\bclass="[^"]*\bresult__a\b[^"]*"[^>]*)>(.*?)</a>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        ).findAll(html).toList()
        val snippets = Regex(
            """<(?:a|div|span)\b[^>]*class="[^"]*\bresult__snippet\b[^"]*"[^>]*>(.*?)</(?:a|div|span)>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        ).findAll(html).map { cleanInlineText(it.groupValues[1]) }.toList()

        anchors.forEachIndexed { index, match ->
            if (out.size >= maxResults) return@forEachIndexed
            val attrs = match.groupValues[1]
            val href = Regex("""\bhref="([^"]+)""", RegexOption.IGNORE_CASE)
                .find(attrs)?.groupValues?.get(1) ?: return@forEachIndexed
            val title = cleanInlineText(match.groupValues[2])
            val url = resolveResultUrl(href)
            if (title.isBlank() || url.isBlank() || !seen.add(url)) return@forEachIndexed
            out.add(WebSearchResult(title = title, url = url, snippet = snippets.getOrElse(index) { "" }.take(500)))
        }
        return out
    }

    /** 解析 DuckDuckGo Instant Answer JSON。 */
    fun parseInstantAnswer(json: String, query: String, maxResults: Int = 5): List<WebSearchResult> {
        val out = mutableListOf<WebSearchResult>()
        val seen = mutableSetOf<String>()
        val root = runCatching { JsonParser.parseString(json).asJsonObject }.getOrNull() ?: return emptyList()

        fun add(title: String, url: String, snippet: String) {
            if (out.size >= maxResults) return
            if (snippet.isBlank()) return
            val cleanUrl = url.trim()
            if (cleanUrl.isNotBlank() && !seen.add(cleanUrl)) return
            out.add(
                WebSearchResult(
                    title = title.trim().ifBlank { query }.take(200),
                    url = cleanUrl,
                    snippet = snippet.trim().take(500)
                )
            )
        }

        val abstractText = root.get("AbstractText")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
        if (abstractText.isNotBlank()) {
            val heading = root.get("Heading")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
            val abstractUrl = root.get("AbstractURL")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
            add(heading.ifBlank { query }, abstractUrl, abstractText)
        }
        val answer = root.get("Answer")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
        if (answer.isNotBlank()) {
            val answerUrl = root.get("AnswerURL")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
            add(query, answerUrl, answer)
        }
        root.getAsJsonArray("RelatedTopics")?.forEach { element ->
            if (out.size >= maxResults) return@forEach
            if (!element.isJsonObject) return@forEach
            val obj = element.asJsonObject
            val text = obj.get("Text")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
            if (text.isNotBlank()) {
                val url = obj.get("FirstURL")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
                val title = text.substringBefore(" - ").trim()
                add(title, url, text)
            }
        }
        return out
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return trimmed
        return if (trimmed.contains("://")) trimmed else "https://$trimmed"
    }

    /** 把搜索结果里的跳转链接还原成目标 URL。 */
    private fun resolveResultUrl(rawHref: String): String {
        val href = decodeHtmlEntities(rawHref.trim())
        if (href.isBlank()) return ""
        val absolute = when {
            href.startsWith("//") -> "https:$href"
            href.startsWith("/") -> return ""
            else -> href
        }
        val parsed = absolute.toHttpUrlOrNull() ?: return ""
        if (parsed.scheme != "http" && parsed.scheme != "https") return ""

        // Bing 跳转链接：https://www.bing.com/ck/a?...&u=a1<base64url>
        if (parsed.host.endsWith("bing.com") && parsed.encodedPath.startsWith("/ck/a")) {
            val u = parsed.queryParameter("u")
            if (u != null && u.startsWith("a1")) {
                decodeBase64Url(u.substring(2))?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                    ?.let { return it }
            }
            return ""
        }
        // DuckDuckGo 跳转链接：//duckduckgo.com/l/?uddg=<encoded>
        if (parsed.host.endsWith("duckduckgo.com") && parsed.encodedPath.startsWith("/l/")) {
            val target = parsed.queryParameter("uddg")
            if (!target.isNullOrBlank() && (target.startsWith("http://") || target.startsWith("https://"))) {
                return target
            }
            return ""
        }
        if (parsed.host.endsWith("bing.com") || parsed.host.endsWith("duckduckgo.com")) return ""
        return parsed.toString()
    }

    private fun decodeBase64Url(encoded: String): String? {
        return runCatching {
            val padded = encoded + "=".repeat((4 - encoded.length % 4) % 4)
            String(Base64.getUrlDecoder().decode(padded), Charsets.UTF_8)
        }.getOrNull()
    }

    /** 提取 `<title>` 文本。 */
    fun extractHtmlTitle(html: String): String {
        val raw = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .find(html)?.groupValues?.get(1).orEmpty()
        return cleanInlineText(raw).take(200)
    }

    /** HTML → 可读纯文本：去掉脚本/样式/标签，保留段落换行，解码实体。 */
    fun htmlToText(html: String, maxChars: Int = DEFAULT_FETCH_CHARS): String {
        var s = html
        s = s.replace(Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL), " ")
        s = s.replace(
            Regex("""<head\b[^>]*>.*?</head>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)),
            " "
        )
        s = s.replace(
            Regex(
                """<(script|style|noscript|svg|canvas|iframe|template)\b[^>]*>.*?</\1\s*>""",
                setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
            ),
            " "
        )
        s = s.replace(
            Regex(
                """<br\s*/?>|</(?:p|div|li|tr|h[1-6]|section|article|header|footer|blockquote|pre|table|ul|ol)\s*>""",
                RegexOption.IGNORE_CASE
            ),
            "\n"
        )
        s = s.replace(Regex("""<li\b[^>]*>""", RegexOption.IGNORE_CASE), "\n• ")
        s = s.replace(Regex("""</?(?:td|th)\b[^>]*>""", RegexOption.IGNORE_CASE), " ")
        s = s.replace(Regex("""<[^>]+>"""), " ")
        s = decodeHtmlEntities(s)
        s = s.lines()
            .map { it.replace(Regex("""[ \t\u00A0]+"""), " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")

        if (s.length > maxChars) {
            s = s.take(maxChars).trimEnd() + "\n...(内容已截断，共 ${s.length} 字符)"
        }
        return s.ifBlank { "(页面无可读文本内容)" }
    }

    private fun cleanInlineText(value: String): String {
        return decodeHtmlEntities(value.replace(Regex("""<[^>]+>"""), " "))
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    /** 解码常见 HTML 实体（命名实体 + 十进制/十六进制数字实体）。 */
    fun decodeHtmlEntities(input: String): String {
        if (!input.contains('&')) return input
        val named = mapOf(
            "amp" to "&",
            "lt" to "<",
            "gt" to ">",
            "quot" to "\"",
            "apos" to "'",
            "nbsp" to " ",
            "mdash" to "—",
            "ndash" to "–",
            "hellip" to "…",
            "laquo" to "«",
            "raquo" to "»",
            "copy" to "©",
            "reg" to "®",
            "trade" to "™",
            "middot" to "·",
            "bull" to "•",
            "ensp" to " ",
            "emsp" to " ",
            "thinsp" to " "
        )
        var s = input
        s = Regex("""&#x([0-9a-fA-F]{1,6});""").replace(s) { match ->
            val code = match.groupValues[1].toIntOrNull(16)
            if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else match.value
        }
        s = Regex("""&#(\d{1,7});""").replace(s) { match ->
            val code = match.groupValues[1].toIntOrNull()
            if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else match.value
        }
        s = Regex("""&([a-zA-Z][a-zA-Z0-9]{1,10});""").replace(s) { match ->
            named[match.groupValues[1].lowercase()] ?: match.value
        }
        return s
    }
}
