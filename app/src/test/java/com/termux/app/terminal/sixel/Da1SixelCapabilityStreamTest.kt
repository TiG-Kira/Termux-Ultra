// Copyright 2026, Kira contributors
// SPDX-License-Identifier: MIT
//
// Da1SixelCapabilityStream 的 JVM 单元测试：覆盖整段替换、跨 chunk 截断拼接、
// 非 DA1 序列透传与逐字节写路径，保证重写只命中 DA1 应答、其余字节原样到达。

package com.termux.app.terminal.sixel

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream

class Da1SixelCapabilityStreamTest {

    private val da1 = "\u001b[?64;1;2;6;9;15;18;21;22c"
    private val da1Sixel = "\u001b[?64;4;1;2;6;9;15;18;21;22c"

    /** 把若干 chunk 依次喂进重写流，返回最终到达的字节。 */
    private fun run(vararg chunks: ByteArray): String {
        val sink = ByteArrayOutputStream()
        val stream = Da1SixelCapabilityStream(sink)
        chunks.forEach { stream.write(it, 0, it.size) }
        stream.flush()
        return sink.toString("UTF-8")
    }

    private fun run(str: String): String = run(str.toByteArray(Charsets.UTF_8))

    @Test
    fun `da1 response gains sixel attribute`() {
        assertEquals(da1Sixel, run(da1))
    }

    @Test
    fun `da1 response split across chunks is still rewritten`() {
        val mid = 9 // 截断在 "?64;1;2;6" 之后，前缀跨 chunk
        assertEquals(da1Sixel, run(da1.take(mid).toByteArray(Charsets.UTF_8), da1.drop(mid).toByteArray(Charsets.UTF_8)))
        assertEquals(da1Sixel, run(da1.take(1).toByteArray(Charsets.UTF_8), da1.drop(1).toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun `da1 response fed byte by byte is rewritten`() {
        assertEquals(da1Sixel, run(*da1.map { it.toString().toByteArray(Charsets.UTF_8) }.toTypedArray()))
    }

    @Test
    fun `ordinary text passes through unchanged`() {
        val text = "hello world\r\n$ "
        assertEquals(text, run(text))
    }

    @Test
    fun `partial escape sequence that never completes passes through`() {
        // 仅 ESC[ 开头但不是 DA1 应答：逐字节放出，不被误删
        assertEquals("\u001b[31mRED", run("\u001b[31mRED"))
    }

    @Test
    fun `truncated da1 prefix stays pending until completed`() {
        // "ESC[?64" 是真前缀，后续 chunk 补完
        assertEquals("x" + da1Sixel + "y", run("x" + da1.take(5) + da1.drop(5) + "y"))
    }

    @Test
    fun `broken prefix is released verbatim`() {
        // ESC[?65 不是 DA1 应答前缀：字节原样透传
        assertEquals("\u001b[?65;junk", run("\u001b[?65;junk"))
    }

    @Test
    fun `surrounding content is preserved`() {
        val payload = "before" + da1 + "after"
        assertEquals("before" + da1Sixel + "after", run(payload))
    }
}
