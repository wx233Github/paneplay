package com.guanlan.compare.media.ts

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.container.DolbyVisionConfig
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.ts.SeiReader
import androidx.media3.extractor.ts.TsPayloadReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 杜比视界 TS 解析门（移植上游 PR #3280 的三处改动）。
 *
 * 三条判据，全部来自真机实测的根因，而不是从实现反推：
 *
 * 1. **RPU 必须进样本**：`isVclBodyNalUnit` 原实现只认 `< 32 || == 40`，NAL 62/63 被排除在
 *    样本之外。真机 600 个样本少 432,299 字节 ≈ 587 个 RPU（≈736 B/帧）。这里用「加与不加
 *    NAL 62」的样本尺寸差把这条钉死。
 * 2. **Profile 5 必须合成色彩**：Profile 5 是唯一非交叉兼容档，基础层用私有 IPT-PQ-c2，
 *    SPS VUI 不带色彩信令 → 解码器拿到 0:0:0:0 渲染成绿/品红。
 * 3. **交叉兼容档不得覆盖**：8.x 的基础层是标准 HEVC、SPS 已给正确色彩（可能是 HLG 而非 PQ）。
 *
 * 参数集用真实 libx265 产出的字节（64x64 单帧），不是编造的假 NAL —— 否则
 * `parseH265SpsNalUnit` 解不出色彩字段，色彩判据就成了空断言。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DolbyVisionH265ReaderTest {

    /** 真实 libx265（x265 3.5）产出的 VPS。 */
    private val vps = hex("40010c01ffff0408000003009e2800000300001eba0240")

    /** 真实 SPS：VUI 不带色彩信令（正是 Profile 5 的形态）。 */
    private val sps = hex(
        "4201010408000003009e2800000300001e90041020b2dd49265780b7020200040000030004000003000420",
    )

    /** 真实 PPS。 */
    private val pps = hex("4401c172860c0224")

    /** 极小的 IDR slice：真实 slice 头，足以触发 first_slice_segment_in_pic_flag。 */
    private val slice = hex("2601af09c0")

    /** AUD（NAL 35）：非画面体，用来闭合当前样本使 sampleMetadata 落地。 */
    private val aud = hex("460150")

    // ---------- 判据 1：RPU / 增强层进样本 ----------

    @Test
    fun dolbyRpuNalIsCountedInsideSample() {
        val baseline = firstSampleSize(bytes(vps, sps, pps, slice, aud), dolbyVision = null)
        val withRpu = firstSampleSize(bytes(vps, sps, pps, slice, rpu(62), aud), dolbyVision = null)
        // 差值 = 4 字节起始码 + 32 字节 RPU；改动前该差值为 0（RPU 被丢弃）
        assertEquals(36L, withRpu - baseline)
    }

    @Test
    fun dolbyEnhancementLayerNalIsCountedInsideSample() {
        val baseline = firstSampleSize(bytes(vps, sps, pps, slice, aud), dolbyVision = null)
        val withEl = firstSampleSize(bytes(vps, sps, pps, slice, rpu(63), aud), dolbyVision = null)
        assertEquals(36L, withEl - baseline)
    }

    /** 未指定类型（32，既非画面体也非 prefix）仍应被排除在样本之外 —— 改动不能放大到所有 NAL。 */
    @Test
    fun unspecifiedNalTypeRemainsOutsideSample() {
        val baseline = firstSampleSize(bytes(vps, sps, pps, slice, aud), dolbyVision = null)
        val withUnspecified = firstSampleSize(bytes(vps, sps, pps, slice, rpu(32), aud), dolbyVision = null)
        assertEquals(0L, withUnspecified - baseline)
    }

    // ---------- 判据 2/3：色彩合成 ----------

    @Test
    fun profile5SynthesizesColorWhenSpsOmitsIt() {
        val format = requireNotNull(formatFor(profile = 5))
        assertEquals(MimeTypes.VIDEO_DOLBY_VISION, format.sampleMimeType)
        val color = requireNotNull(format.colorInfo)
        // 真实 SPS 的 colorSpace/colorTransfer 是 NO_VALUE（VUI 不带色彩信令）→ 合成
        assertEquals(C.COLOR_SPACE_BT2020, color.colorSpace)
        assertEquals(C.COLOR_TRANSFER_ST2084, color.colorTransfer)
        // colorRange 例外：该 SPS 明确给了 1（FULL），PR 的条件是「仅 NO_VALUE 才合成」，
        // 所以这里保留 SPS 原值而不是被覆盖成 LIMITED —— 覆盖已给的信号才是错的。
        assertEquals(C.COLOR_RANGE_FULL, color.colorRange)
    }

    @Test
    fun crossCompatibleProfileKeepsSpsColorUntouched() {
        val format = requireNotNull(formatFor(profile = 8))
        assertEquals(MimeTypes.VIDEO_DOLBY_VISION, format.sampleMimeType)
        val color = requireNotNull(format.colorInfo)
        // 8.x 不做合成：真实 SPS 无色彩信令，于是保持 NO_VALUE（不冒充 BT2020/PQ）
        assertEquals(Format.NO_VALUE, color.colorSpace)
        assertEquals(Format.NO_VALUE, color.colorTransfer)
    }

    @Test
    fun plainHevcWithoutDolbyVisionConfigStaysHevc() {
        val format = requireNotNull(formatFor(profile = null))
        assertEquals(MimeTypes.VIDEO_H265, format.sampleMimeType)
    }

    /** codecs 必须换成 DV 的 `dvhe.xx.xx`：它经 getCodecProfileAndLevel 写进 MediaFormat 的 profile 键。 */
    @Test
    fun dolbyVisionConfigReplacesHevcCodecsString() {
        val format = requireNotNull(formatFor(profile = 5))
        assertNotNull(format.codecs)
        assertTrue("codecs=${format.codecs}", format.codecs!!.startsWith("dvhe."))
    }

    // ---------- 判据：PMT 描述符解析 ----------

    @Test
    fun dolbyVisionDescriptorProducesHevcReader() {
        val esInfo = esInfo(streamType = 0x24, descriptors = descriptor(0xB0, dvBody(profile = 5, level = 6)))
        val reader = DolbyVisionTsPayloadReaderFactory().createPayloadReader(0x24, esInfo)
        assertNotNull(reader)
    }

    @Test
    fun privatePesWithDoviRegistrationIsRoutedToHevc() {
        // stream_type = 0x06 + DOVI registration：TsExtractor 不认 DOVI，会把 streamType 解析成 -1
        val esInfo = esInfo(streamType = -1, descriptors = descriptor(0x05, "DOVI".toByteArray()))
        assertNotNull(DolbyVisionTsPayloadReaderFactory().createPayloadReader(-1, esInfo))
    }

    @Test
    fun unrelatedPrivatePesIsNotRoutedToHevc() {
        // 非 DOVI 的 private PES（如 AC-3）不能被误接成 H265
        val esInfo = esInfo(streamType = -1, descriptors = descriptor(0x05, "AC-3".toByteArray()))
        assertNull(DolbyVisionTsPayloadReaderFactory().createPayloadReader(-1, esInfo))
    }

    @Test
    fun plainHevcEsInfoStillProducesReader() {
        val esInfo = esInfo(streamType = 0x24, descriptors = ByteArray(0))
        assertNotNull(DolbyVisionTsPayloadReaderFactory().createPayloadReader(0x24, esInfo))
    }

    // ---------- 装置 ----------

    private fun firstSampleSize(stream: ByteArray, dolbyVision: DolbyVisionConfig?): Long {
        val output = RecordingOutput()
        val reader = DolbyVisionH265Reader(
            SeiReader(emptyList(), MimeTypes.VIDEO_MP2T),
            MimeTypes.VIDEO_MP2T,
            dolbyVision,
        )
        reader.createTracks(output, TsPayloadReader.TrackIdGenerator(0, 1))
        reader.packetStarted(0, 0)
        reader.consume(ParsableByteArray(stream))
        reader.endOfInputReached()
        return output.firstSampleSize
    }

    private fun formatFor(profile: Int?): Format? {
        val output = RecordingOutput()
        val reader = DolbyVisionH265Reader(
            SeiReader(emptyList(), MimeTypes.VIDEO_MP2T),
            MimeTypes.VIDEO_MP2T,
            profile?.let(::dolbyVisionConfig),
        )
        reader.createTracks(output, TsPayloadReader.TrackIdGenerator(0, 1))
        reader.packetStarted(0, 0)
        reader.consume(ParsableByteArray(bytes(vps, sps, pps, slice)))
        return output.format
    }

    /** 走官方 parse 拿配置（其构造器私有），字节布局同 0xB0 描述符体。 */
    private fun dolbyVisionConfig(profile: Int, level: Int = 6): DolbyVisionConfig =
        requireNotNull(DolbyVisionConfig.parse(ParsableByteArray(dvBody(profile, level))))

    private fun dvBody(profile: Int, level: Int): ByteArray {
        val packed = (profile shl 9) or (level shl 3) or 0b101
        return byteArrayOf(0x01, 0x00, ((packed shr 8) and 0xFF).toByte(), (packed and 0xFF).toByte())
    }

    private fun descriptor(tag: Int, body: ByteArray): ByteArray =
        byteArrayOf(tag.toByte(), body.size.toByte()) + body

    private fun esInfo(streamType: Int, descriptors: ByteArray) =
        TsPayloadReader.EsInfo(streamType, null, 0, null, descriptors)

    /** NAL 类型 [nalType] 的 32 字节占位 NAL。 */
    private fun rpu(nalType: Int): ByteArray = ByteArray(32).also { it[0] = (nalType shl 1).toByte() }

    /** 拼成一串带 4 字节起始码的 Annex-B 码流。 */
    private fun bytes(vararg parts: ByteArray): ByteArray {
        val out = ByteArray(parts.sumOf { 4 + it.size })
        var at = 0
        parts.forEach { part ->
            out[at + 3] = 1
            part.copyInto(out, at + 4)
            at += 4 + part.size
        }
        return out
    }

    private fun hex(s: String): ByteArray =
        ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    /** 只记第一个样本尺寸与 Format，断言用的最小 ExtractorOutput。 */
    private class RecordingOutput : ExtractorOutput {
        var format: Format? = null
        var firstSampleSize: Long = -1

        override fun track(id: Int, type: Int): TrackOutput = object : TrackOutput {
            override fun format(format: Format) {
                this@RecordingOutput.format = format
            }

            override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
                data.skipBytes(length)
            }

            override fun sampleData(
                input: androidx.media3.common.DataReader,
                length: Int,
                allowEndOfInput: Boolean,
                sampleDataPart: Int,
            ): Int = length

            override fun sampleMetadata(
                timeUs: Long,
                flags: Int,
                size: Int,
                offset: Int,
                encryptionData: TrackOutput.CryptoData?,
            ) {
                if (firstSampleSize < 0) firstSampleSize = size.toLong()
            }
        }

        override fun endTracks() = Unit

        override fun seekMap(seekMap: SeekMap) = Unit
    }
}
