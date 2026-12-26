// Copyright 2026, Kira contributors
// SPDX-License-Identifier: MIT
//
// sixel 会话挂载点（Issue #401）：包装 ITerminalProcess，双向各挂一层旁路：
// - 输入流（shell → 仿真器）：扫描 sixel DCS 负载，解码结果按会话投递到
//   [SixelImageBus]，字节原样透传，仿真器行为不变。
// - 输出流（仿真器 → shell）：把 DA1 应答重写为带 sixel 图形能力位 4 的版本
//   （见 [Da1SixelCapabilityStream]），让 lsix / img2sixel 等靠 DA1 探测的工具
//   能正确识别本控制台支持 sixel。
//
// 为什么挂在进程层而不是仿真器层：libterminal 是 Maven 依赖，仿真器内部
// 不可注入；而 TerminalSession 的进程工厂（ITerminalProcess）由应用注入，
// 两个流都包装后字节语义不变，扫描/重写只在读写协程上做一次 O(n) 状态检查。

package com.termux.app.terminal.sixel

import com.awkoo.libterminal.process.ITerminalProcess
import java.io.InputStream
import java.io.OutputStream

/**
 * 透明包装的 [ITerminalProcess]：输入流加旁路扫描、输出流加 DA1 能力位重写，
 * 其余行为（resize / waitFor / kill / close）原样委托。
 */
class SixelTapProcess(
    private val delegate: ITerminalProcess,
    private val sessionId: Int,
) : ITerminalProcess by delegate {

    private val tappingStream: InputStream by lazy {
        SixelTappingInputStream(delegate.inputStream, sessionId)
    }

    private val rewritingStream: OutputStream by lazy {
        Da1SixelCapabilityStream(delegate.outputStream)
    }

    override val inputStream: InputStream get() = tappingStream

    override val outputStream: OutputStream get() = rewritingStream
}

/**
 * 逐字节透传的 [InputStream] 装饰器：读出的数据先喂给 [SixelStreamScanner]
 * 再返回给调用方，字节内容与顺序完全不变。
 */
private class SixelTappingInputStream(
    private val upstream: InputStream,
    sessionId: Int,
) : InputStream() {

    private val scanner = SixelStreamScanner { payload ->
        SixelImageBus.post(sessionId, payload)
    }

    override fun read(): Int {
        val b = upstream.read()
        if (b >= 0) {
            SINGLE_BYTE[0] = b.toByte()
            scanner.tap(SINGLE_BYTE, 0, 1)
        }
        return b
    }

    override fun read(buffer: ByteArray, offset: Int, count: Int): Int {
        val n = upstream.read(buffer, offset, count)
        if (n > 0) scanner.tap(buffer, offset, n)
        return n
    }

    override fun available(): Int = upstream.available()

    override fun close() {
        upstream.close()
    }

    companion object {
        /** 单字节读路径的复用缓冲（scanner.tap 同步消费，无并发风险）。 */
        private val SINGLE_BYTE = ByteArray(1)
    }
}

/**
 * DA1 能力位重写流：libterminal 的 DA1 应答（`CSI c`，TerminalEmulator 内
 * 写死为 `\u001b[?64;1;2;6;9;15;18;21;22c`）不含 sixel 图形能力位 `4`，
 * lsix / img2sixel 等靠 DA1 探测 sixel 支持的工具会误判终端不支持。
 * 这里在应答到达 shell 之前把它重写为插入 `4` 的版本；其余字节原样透传。
 *
 * 跨 write 边界的截断应答用最多 PATTERN.size - 1 字节的遗留缓冲兜底；
 * [PATTERN] 无自重叠前缀，前缀匹配失败时逐字节放出不会漏配。
 */
internal class Da1SixelCapabilityStream(private val upstream: OutputStream) : OutputStream() {

    /** 可能仍在等待后续字节的尾部（最多 PATTERN.size - 1 字节）。 */
    private val carry = ByteArray(PATTERN.size - 1)
    private var carryLen = 0

    /** 单字节写路径的复用缓冲（实例级，避免多会话并发写竞争）。 */
    private val single = ByteArray(1)

    override fun write(b: Int) {
        single[0] = b.toByte()
        write(single, 0, 1)
    }

    override fun write(buffer: ByteArray, off: Int, len: Int) {
        if (len <= 0) return
        if (carryLen == 0) {
            process(buffer, off, len)
        } else {
            val merged = ByteArray(carryLen + len)
            System.arraycopy(carry, 0, merged, 0, carryLen)
            System.arraycopy(buffer, off, merged, carryLen, len)
            carryLen = 0
            process(merged, 0, merged.size)
        }
    }

    /** 在 [off, off + len) 上扫描并替换 [PATTERN]，尾部可能的前缀暂存进 carry。 */
    private fun process(src: ByteArray, off: Int, len: Int) {
        var i = 0
        while (i < len) {
            if (src[off + i] != PATTERN[0]) {
                upstream.write(src[off + i].toInt())
                i++
                continue
            }
            // 与 PATTERN 求最长匹配前缀
            var k = 1
            while (k < PATTERN.size && i + k < len && src[off + i + k] == PATTERN[k]) k++
            if (k == PATTERN.size) {
                upstream.write(REPLACEMENT)
                i += PATTERN_LENGTH
            } else if (i + k >= len) {
                // PATTERN 的真前缀且已到块尾：暂存等下一个 chunk 拼接
                System.arraycopy(src, off + i, carry, 0, k)
                carryLen = k
                i += k
            } else {
                // 前缀中断：PATTERN 无自重叠前缀，逐字节放出不会漏配
                upstream.write(src[off + i].toInt())
                i++
            }
        }
    }

    override fun flush() {
        upstream.flush()
    }

    override fun close() {
        upstream.close()
    }

    companion object {
        /** libterminal 的 DA1 应答（CSI c 且参数为 0 时写死的响应串）。 */
        private val PATTERN =
            "\u001b[?64;1;2;6;9;15;18;21;22c".toByteArray(Charsets.UTF_8)

        /** 插入 sixel 图形能力位 `4` 的 DA1 应答（lsix / img2sixel 靠它检测）。 */
        private val REPLACEMENT =
            "\u001b[?64;4;1;2;6;9;15;18;21;22c".toByteArray(Charsets.UTF_8)
    }
}
