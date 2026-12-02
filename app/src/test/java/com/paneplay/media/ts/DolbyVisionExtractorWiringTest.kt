package com.paneplay.media.ts

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.exoplayer.source.BundledExtractorsAdapter
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.ts.TsExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.zip.GZIPInputStream

/**
 * 端到端接线门：**整条链**（真实 TS 字节 → TsExtractor → 我们的 TsPayloadReader.Factory →
 * DolbyVisionH265Reader → TrackOutput.format）必须真的产出 `video/dolby-vision`。
 *
 * 为什么必须有这条：单测只能证明「工厂被调用时返回了 reader」，证不了
 * `DolbyVisionExtractorsFactory` 真的把 TsExtractor 换掉了、也证不了 PMT 里的 0xB0
 * 描述符能穿到 reader。源码扫描同样证不了。
 *
 * **码流来自 ffmpeg 真实产出**（`app/src/test/resources/ts/`），不是手写字节 —— 手写的
 * PSI section 极易在 `section_syntax_indicator` / CRC32 上出错，而 media3 的 `SectionReader`
 * 会直接丢弃 CRC 不对的 section（症状是「一条轨道都建不出来」，却容易让人误判成解析器有 bug）。
 * 两个资源只有 PMT 的 ES 描述符不同：`plain_hevc` 是 ffmpeg 原样（HEVC registration），
 * `dovi_profile5` 在其后追加了 `0xB0` 杜比视界描述符（profile 5 / level 6）并重算 CRC32。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DolbyVisionExtractorWiringTest {
    @Test
    fun tsWithDoviDescriptorYieldsDolbyVisionFormat() {
        val output = CollectingOutput()
        runExtractor(DolbyVisionExtractorsFactory(TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES), doviStream(), output)

        val format = output.videoFormat
        assertNotNull("视频轨 Format 未产出", format)
        assertEquals(MimeTypes.VIDEO_DOLBY_VISION, format!!.sampleMimeType)
        assertTrue("codecs=${format.codecs}", format.codecs!!.startsWith("dvhe."))
        // Profile 5 + 真实 SPS 未给 colorSpace/colorTransfer → 合成
        assertEquals(C.COLOR_SPACE_BT2020, format.colorInfo!!.colorSpace)
        assertEquals(C.COLOR_TRANSFER_ST2084, format.colorInfo!!.colorTransfer)
    }

    @Test
    fun tsWithoutDoviDescriptorStaysHevc() {
        val output = CollectingOutput()
        runExtractor(DolbyVisionExtractorsFactory(TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES), plainStream(), output)

        val format = output.videoFormat
        assertNotNull("视频轨 Format 未产出", format)
        assertEquals(MimeTypes.VIDEO_H265, format!!.sampleMimeType)
    }

    /** 普通 HEVC TS 也要能出样本 —— 证明替换 TsExtractor 没把非 DV 流弄坏。 */
    @Test
    fun plainHevcTsStillProducesSamples() {
        val output = CollectingOutput()
        runExtractor(DolbyVisionExtractorsFactory(TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES), plainStream(), output)
        assertTrue("samples=${output.sampleCount}", output.sampleCount > 0)
    }

    /** 对照：官方工厂对同一段字节产出 HEVC —— 证明差异确实来自我们的工厂。 */
    @Test
    fun officialFactoryOnDoviBytesStillReportsHevc() {
        val output = CollectingOutput()
        runExtractor(DefaultExtractorsFactory(), doviStream(), output)
        assertEquals(MimeTypes.VIDEO_H265, output.videoFormat?.sampleMimeType)
    }

    /**
     * 缩略图路径的**关键前提**：宽高必须在解析层就拿到，不能等渲染后的 `onVideoSizeChanged`。
     *
     * 为什么是硬前提（media3 1.11.1 真源）：`MediaCodecVideoRenderer.maybeNotifyVideoSizeChanged()`
     * 的三个调用点全在渲染路径内，即该回调**只在真的渲染出一帧之后**才发；而
     * `VideoThumbnailReader` 在拿到尺寸前不挂 surface、没有 surface 又不渲染 → 互相等待到超时
     * （读数 `stage=init` 即「一帧都没渲染过」）。破解办法是改用 `onTracksChanged` 里
     * `Format.width/height`（`H265Reader.parseMediaFormat` 由 SPS 解出）。
     * 本测试锁的就是这个前提：**DV 流的 Format 必须自带正宽高**。若解析器不再带宽高，
     * 缩略图会静默退回渲染回调那条死锁路 —— 这正是本测试要能变红的那一态。
     */
    @Test
    fun doviFormatCarriesDimensionsBeforeAnyRendering() {
        val output = CollectingOutput()
        runExtractor(DolbyVisionExtractorsFactory(TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES), doviStream(), output)

        val format = output.videoFormat
        assertNotNull("视频轨 Format 未产出", format)
        assertTrue("width=${format!!.width}", format.width > 0)
        assertTrue("height=${format.height}", format.height > 0)
    }

    /** 普通 HEVC TS 同理带宽高 —— 缩略图的兜底路径不能只对 DV 流成立。 */
    @Test
    fun plainHevcFormatCarriesDimensionsBeforeAnyRendering() {
        val output = CollectingOutput()
        runExtractor(DolbyVisionExtractorsFactory(TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES), plainStream(), output)

        val format = output.videoFormat
        assertNotNull("视频轨 Format 未产出", format)
        assertTrue("width=${format!!.width}", format.width > 0)
        assertTrue("height=${format.height}", format.height > 0)
    }

    // ---------- 装置 ----------

    /**
     * 用官方 [BundledExtractorsAdapter] 驱动（真机走的就是它）：它负责 sniff 后的 peek 复位、
     * 候选兜底等细节。手写循环很容易漏掉 `resetPeekPosition()`。
     */
    private fun runExtractor(factory: ExtractorsFactory, stream: ByteArray, output: CollectingOutput) {
        val adapter = BundledExtractorsAdapter(factory)
        var reader = ByteArrayReader(stream)
        adapter.init(reader, Uri.EMPTY, emptyMap(), /* position= */ 0, stream.size.toLong(), output)
        val positionHolder = PositionHolder()
        // 上界只是保护：真实流远到不了；一旦到达说明装置逻辑坏了（曾出现 RESULT_SEEK 死循环）。
        var guard = 0
        while (true) {
            val result = adapter.read(positionHolder)
            if (result == Extractor.RESULT_END_OF_INPUT) break
            if (result == Extractor.RESULT_SEEK) {
                // 复刻 ExoPlayer 的 Loader：RESULT_SEEK 表示「重开数据源到该位置再继续」。
                // BundledExtractorsAdapter.init 在 extractor 已存在时只替换 extractorInput
                // 并立即返回，正是为这一步准备的（见其源码）。
                reader = ByteArrayReader(stream, positionHolder.position)
                adapter.init(
                    reader,
                    Uri.EMPTY,
                    emptyMap(),
                    positionHolder.position,
                    stream.size.toLong(),
                    output,
                )
            }
            if (++guard > 40000) break
        }
        adapter.release()
    }

    private fun doviStream(): ByteArray = load("dovi_profile5.ts.gz")

    private fun plainStream(): ByteArray = load("plain_hevc.ts.gz")

    private fun load(name: String): ByteArray =
        GZIPInputStream(javaClass.classLoader!!.getResourceAsStream("ts/$name")!!).use { it.readBytes() }

    /** 把内存数组当文件的 DataReader。 */
    private class ByteArrayReader(
        private val data: ByteArray,
        start: Long = 0
    ) : DataReader {
        private var position = start.toInt().coerceIn(0, data.size)

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (position >= data.size) return C.RESULT_END_OF_INPUT
            val count = minOf(length, data.size - position)
            data.copyInto(buffer, offset, position, position + count)
            position += count
            return count
        }
    }

    private class CollectingOutput : ExtractorOutput {
        var videoFormat: Format? = null
        var sampleCount = 0

        override fun track(id: Int, type: Int): TrackOutput = object : TrackOutput {
            override fun format(format: Format) {
                if (type == C.TRACK_TYPE_VIDEO) videoFormat = format
            }

            override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
                data.skipBytes(length)
            }

            override fun sampleData(
                input: DataReader,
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
                if (type == C.TRACK_TYPE_VIDEO) sampleCount++
            }
        }

        override fun endTracks() = Unit

        override fun seekMap(seekMap: SeekMap) = Unit
    }
}
