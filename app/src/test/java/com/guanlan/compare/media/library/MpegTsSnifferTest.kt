package com.guanlan.compare.media.library

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * MPEG-TS 头字节判定的单元门（`.ts` 扩展名太泛，全盘扫描要按内容确认是不是视频）。
 */
class MpegTsSnifferTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun bytesFile(name: String, bytes: ByteArray): File {
        val f = File(temp.root, name)
        f.writeBytes(bytes)
        return f
    }

    @Test
    fun detectsRealTransportStream() {
        // 每个 188 字节包首字节 0x47
        val data = ByteArray(188 * 5) { i -> if (i % 188 == 0) 0x47.toByte() else 0x11 }
        assertTrue(MpegTsSniffer.looksLikeMpegTs(bytesFile("ok.ts", data)))
    }

    @Test
    fun rejectsPlainText() {
        val text = "export const x = 1\n".repeat(50).toByteArray()
        assertFalse(MpegTsSniffer.looksLikeMpegTs(bytesFile("source.ts", text)))
    }

    @Test
    fun rejectsTinyFile() {
        // 放不下 3 个包（188*3）就更谈不上是 TS
        assertFalse(MpegTsSniffer.looksLikeMpegTs(bytesFile("tiny.ts", ByteArray(100) { 0x47 })))
    }

    @Test
    fun detects192BytePacketTransportStream() {
        // m2ts/AVCHD：192 字节包，每包前 4 字节时间戳，0x47 落在偏移 4
        val data = ByteArray(192 * 5) { i -> if (i % 192 == 4) 0x47.toByte() else 0x11 }
        assertTrue(MpegTsSniffer.looksLikeMpegTs(bytesFile("ok.m2ts", data)))
    }

    @Test
    fun unreadableTargetIsReportedAsUnreadable() {
        // 目录读不出字节流 → UNREADABLE（调用方据此保留，而不是当成非 TS 剔除）
        assertEquals(MpegTsSniffer.Verdict.UNREADABLE, MpegTsSniffer.sniff(temp.root))
    }
}
