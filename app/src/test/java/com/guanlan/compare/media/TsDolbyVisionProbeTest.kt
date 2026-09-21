package com.guanlan.compare.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * TS 的杜比视界信令解析门。
 *
 * 判据来自 Dolby《Dolby Vision Streams Within the MPEG-2 Transport Stream Format》v1.2：
 * 信令只在 PMT 的描述符里（`0xB0` DOVI Video Stream Descriptor 或 `0x05` registration
 * + `DOVI` format_identifier）。这里手工构造 TS 字节，覆盖四种形态 —— 真实样本在
 * 用户设备上（VPS 拿不到），所以构造必须严格照规范字段宽度写。
 */
class TsDolbyVisionProbeTest {

    @Test
    fun doviVideoStreamDescriptorIsDetected() {
        val bytes = tsStream(
            pmtSection(streamType = 0x24, esPid = 0x101, descriptors = doviVideoDescriptor(profile = 5, level = 6)),
        )
        val signal = requireNotNull(TsDolbyVisionParser.find(bytes))
        assertEquals(5, signal.profile)
        assertEquals(6, signal.level)
        assertEquals("b0", signal.via)
    }

    @Test
    fun doviRegistrationDescriptorIsDetected() {
        // stream_type 0x06（private PES）+ DOVI registration：Dolby 规范里 SDR 兼容 BL 的写法
        val bytes = tsStream(
            pmtSection(streamType = 0x06, esPid = 0x101, descriptors = registrationDescriptor("DOVI")),
        )
        val signal = requireNotNull(TsDolbyVisionParser.find(bytes))
        assertEquals("registration", signal.via)
        // registration 只证明「是杜比视界」，profile 读不到
        assertEquals(-1, signal.profile)
    }

    @Test
    fun plainHevcWithoutDoviIsNotReported() {
        val bytes = tsStream(pmtSection(streamType = 0x24, esPid = 0x101, descriptors = ByteArray(0)))
        assertNull(TsDolbyVisionParser.find(bytes))
    }

    @Test
    fun nonDoviRegistrationIsNotReported() {
        // AC-3 之类的 registration 不能误判成杜比视界
        val bytes = tsStream(
            pmtSection(streamType = 0x06, esPid = 0x101, descriptors = registrationDescriptor("AC-3")),
        )
        assertNull(TsDolbyVisionParser.find(bytes))
    }

    @Test
    fun garbageBytesDoNotCrash() {
        assertNull(TsDolbyVisionParser.find(byteArrayOf(1, 2, 3)))
        assertNull(TsDolbyVisionParser.find(ByteArray(400) { 0x00 }))
        assertNull(TsDolbyVisionParser.find(byteArrayOf(0x47)))
        // 全同步字节但没有 PSI：不应越界
        assertNull(TsDolbyVisionParser.find(ByteArray(188 * 3) { 0x47 }))
    }

    /** 流可以从非 0 偏移开始（外层 fd 带 startOffset 时）：前置垃圾字节也要能对齐。 */
    @Test
    fun leadingGarbageBeforeSyncByteIsTolerated() {
        val payload = tsStream(
            pmtSection(streamType = 0x24, esPid = 0x101, descriptors = doviVideoDescriptor(profile = 8, level = 6)),
        )
        val prefixed = byteArrayOf(0x11, 0x22, 0x33) + payload
        val signal = requireNotNull(TsDolbyVisionParser.find(prefixed))
        assertEquals(8, signal.profile)
        assertEquals("b0", signal.via)
    }

    // ---------- 构造辅助 ----------

    /** `0xB0` DOVI Video Stream Descriptor：版本 1.0 + 打包的 profile/level/rpu/el/bl。 */
    private fun doviVideoDescriptor(profile: Int, level: Int): ByteArray {
        // 位序与 ffmpeg lavf/mpegts 一致：dv_profile(7) dv_level(6) rpu(1) el(1) bl(1)
        val packed = (profile shl 9) or (level shl 3) or 0b101
        return byteArrayOf(
            0xB0.toByte(), 4,
            0x01, 0x00,
            ((packed shr 8) and 0xFF).toByte(), (packed and 0xFF).toByte(),
        )
    }

    private fun registrationDescriptor(identifier: String): ByteArray =
        byteArrayOf(0x05, 4) + identifier.toByteArray(Charsets.US_ASCII)

    private fun tsStream(pmt: ByteArray): ByteArray {
        val pmtPid = 0x100
        return tsPacket(pid = 0x0000, section = patSection(pmtPid)) + tsPacket(pid = pmtPid, section = pmt)
    }

    private fun patSection(pmtPid: Int): ByteArray = withSectionLength(
        byteArrayOf(
            0x00, // table_id
            0x00, 0x00, // section_length
            0x00, 0x01, // transport_stream_id
            0xC1.toByte(), // version + current_next
            0x00, // section_number
            0x00, // last_section_number
            0x00, 0x01, // program_number = 1
            (0xE0 or ((pmtPid shr 8) and 0x1F)).toByte(), (pmtPid and 0xFF).toByte(),
            0x00, 0x00, 0x00, 0x00, // CRC32（解析不校验）
        ),
    )

    private fun pmtSection(streamType: Int, esPid: Int, descriptors: ByteArray): ByteArray {
        val esInfoLength = descriptors.size
        val body = byteArrayOf(
            0x02, // table_id
            0x00, 0x00, // section_length
            0x00, 0x01, // program_number
            0xC1.toByte(), // version + current_next
            0x00, // section_number
            0x00, // last_section_number
            0xE0.toByte(), 0x00, // PCR_PID
            0xF0.toByte(), 0x00, // program_info_length = 0
            streamType.toByte(),
            (0xE0 or ((esPid shr 8) and 0x1F)).toByte(), (esPid and 0xFF).toByte(),
            (0xF0 or ((esInfoLength shr 8) and 0x0F)).toByte(), (esInfoLength and 0xFF).toByte(),
        ) + descriptors + byteArrayOf(0x00, 0x00, 0x00, 0x00)
        return withSectionLength(body)
    }

    /** 填 `section_length`（总长 - 3）。 */
    private fun withSectionLength(body: ByteArray): ByteArray {
        val sectionLength = body.size - 3
        body[1] = ((sectionLength shr 8) and 0x0F).toByte()
        body[2] = (sectionLength and 0xFF).toByte()
        return body
    }

    private fun tsPacket(pid: Int, section: ByteArray): ByteArray {
        val packet = ByteArray(188) { 0xFF.toByte() }
        packet[0] = 0x47
        packet[1] = (0x40 or ((pid shr 8) and 0x1F)).toByte() // payload_unit_start = 1
        packet[2] = (pid and 0xFF).toByte()
        packet[3] = 0x10 // 仅载荷
        packet[4] = 0x00 // pointer_field
        section.copyInto(packet, 5)
        return packet
    }
}
