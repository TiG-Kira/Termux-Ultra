package com.termux.app.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

/**
 * 原生联网能力（AiTermuxWeb）的纯 JVM 单元测试。
 * 只覆盖离线可验证的 HTML/JSON 解析与文本清洗，不发起真实网络请求。
 */
class AiTermuxWebTest {

    @Test
    fun parseBingResults_extractsTitleUrlSnippet() {
        val html = """
            <ol id="b_results">
              <li class="b_algo" data-id iid=SERP.1>
                <div class="b_tpcn"><a class="tilk" href="https://kotlinlang.org/">kotlinlang.org</a></div>
                <div class="b_algoheader"><a href="https://kotlinlang.org/" h="ID=SERP,1"><h2><strong>Kotlin</strong> Programming Language</h2></a></div>
                <div class="b_caption"><p class="b_lineclamp3" data-rslinkclamp-iid="">Kotlin is a concise &amp; safe language.</p></div>
              </li>
              <li class="b_algo" data-id iid=SERP.2>
                <div class="b_algoheader"><a href="https://www.bing.com/ck/a?u=a1aHR0cHM6Ly9leGFtcGxlLmNvbS9wYWdl" h="ID=SERP,2"><h2>Example &lt;Page&gt;</h2></a></div>
                <div class="b_caption"><div class="b_lineclamp4">Second result snippet</div></div>
              </li>
              <li class="b_algo" data-id iid=SERP.3>
                <div class="b_algoheader"><a href="https://kotlinlang.org/" h="ID=SERP,3"><h2>Duplicate URL</h2></a></div>
              </li>
            </ol>
        """.trimIndent()

        val results = AiTermuxWeb.parseBingResults(html, maxResults = 5)
        assertEquals(2, results.size)
        assertEquals("Kotlin Programming Language", results[0].title)
        assertEquals("https://kotlinlang.org/", results[0].url)
        assertEquals("Kotlin is a concise & safe language.", results[0].snippet)
        assertEquals("Example <Page>", results[1].title)
        assertEquals("https://example.com/page", results[1].url)
        assertEquals("Second result snippet", results[1].snippet)
    }

    @Test
    fun parseBingResults_respectsMaxResults() {
        val html = (1..4).joinToString("") { i ->
            """<li class="b_algo"><a href="https://example.com/$i"><h2>Title $i</h2></a><p>Snippet $i</p></li>"""
        }
        val results = AiTermuxWeb.parseBingResults(html, maxResults = 2)
        assertEquals(2, results.size)
        assertEquals("Title 1", results[0].title)
        assertEquals("Title 2", results[1].title)
    }

    @Test
    fun parseDuckDuckGoResults_decodesRedirectUrlAndSnippet() {
        val html = """
            <div class="result">
              <a rel="nofollow" class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.org%2Fdocs%3Fa%3D1&amp;rut=x">Docs &amp; Guide</a>
              <a class="result__snippet" href="#">Official <b>documentation</b></a>
            </div>
        """.trimIndent()
        val results = AiTermuxWeb.parseDuckDuckGoResults(html, 5)
        assertEquals(1, results.size)
        assertEquals("Docs & Guide", results[0].title)
        assertEquals("https://example.org/docs?a=1", results[0].url)
        assertEquals("Official documentation", results[0].snippet)
    }

    @Test
    fun parseInstantAnswer_extractsAbstractAndRelatedTopics() {
        val json = """
            {
              "Heading": "Kotlin",
              "AbstractText": "Kotlin is a cross-platform language.",
              "AbstractURL": "https://kotlinlang.org/",
              "RelatedTopics": [
                {"Text": "Kotlin (programming language) - A statically typed language.", "FirstURL": "https://example.com/kotlin"},
                {"Name": "Topic group", "Topics": []}
              ]
            }
        """.trimIndent()
        val results = AiTermuxWeb.parseInstantAnswer(json, "kotlin", 5)
        assertEquals(2, results.size)
        assertEquals("Kotlin", results[0].title)
        assertEquals("https://kotlinlang.org/", results[0].url)
        assertEquals("Kotlin (programming language)", results[1].title)
        assertEquals("https://example.com/kotlin", results[1].url)
    }

    @Test
    fun htmlToText_dropsScriptsStylesAndTags() {
        val html = """
            <html><head><title>Demo &amp; Test</title><style>.x{color:red}</style></head>
            <body>
              <script>alert('x')</script>
              <h1>Heading</h1>
              <p>First&nbsp;paragraph &lt;ok&gt; &#x4e2d;&#25991;.</p>
              <ul><li>One</li><li>Two</li></ul>
            </body></html>
        """.trimIndent()
        assertEquals("Demo & Test", AiTermuxWeb.extractHtmlTitle(html))
        val text = AiTermuxWeb.htmlToText(html, 2000)
        assertFalse(text.contains("alert"))
        assertFalse(text.contains("color:red"))
        assertTrue(text.contains("Heading"))
        assertTrue(text.contains("First paragraph <ok> 中文."))
        assertTrue(text.contains("• One"))
        assertTrue(text.contains("• Two"))
    }

    @Test
    fun htmlToText_marksTruncatedContent() {
        val text = AiTermuxWeb.htmlToText("<p>${"a".repeat(800)}</p>", 500)
        assertTrue(text.startsWith("a".repeat(500)))
        assertTrue(text.contains("内容已截断"))
    }

    @Test
    fun decodeHtmlEntities_handlesNamedAndNumericEntities() {
        assertEquals("a & b < c > d \"e\" 'f' — …",
            AiTermuxWeb.decodeHtmlEntities("a &amp; b &lt; c &gt; d &quot;e&quot; &apos;f&apos; &mdash; &hellip;"))
        assertEquals("中文 A", AiTermuxWeb.decodeHtmlEntities("&#x4e2d;&#25991; &#65;"))
        assertEquals("plain", AiTermuxWeb.decodeHtmlEntities("plain"))
    }

    @Test
    fun fetch_rejectsNonHttpUrlWithoutNetwork() {
        try {
            AiTermuxWeb.fetch("ftp://example.com/file")
            fail("应该抛出 IOException")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("http"))
        }
    }
}
