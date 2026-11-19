package com.guanlan.compare.media.ts

import android.net.Uri
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.ts.TsExtractor
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegSubtitleExtractorsFactory

/**
 * 播放用解复用工厂：同时满足「杜比视界感知的 TS 解析」与「libass 需要原始 ASS 样本」两条要求。
 *
 * ## 为什么不能直接用 [DolbyVisionExtractorsFactory]
 * 那个工厂只把官方 `DefaultExtractorsFactory` 的 `TsExtractor` 换掉；而官方
 * `DefaultExtractorsFactory` 默认 `textTrackTranscodingEnabled = true`，会把 MKV 里的 ASS
 * **转码成纯文本 Cue**（丢定位/动画）。libass（`FfmpegTextRenderer`）要的是**原始 ASS 样本**，
 * 所以字幕这一路必须换成 nextlib 的 [FfmpegSubtitleExtractorsFactory]：它把 `MatroskaExtractor`
 * 换成 `SubtitleMatroskaExtractor`（保留 MKV 内嵌字体、输出原始 ASS 样本），且不转码。
 *
 * ## 组合方式
 * 先让 [FfmpegSubtitleExtractorsFactory] 产出 base（Matroska 已被正确替换），再把其中残留的
 * 普通 [TsExtractor] 换成本项目的「杜比视界感知」TS 解复用器。二者互不重叠（一个只动 MKV，
 * 一个只动 TS），组合后其余容器仍由官方工厂原样产出。
 *
 * ## 前提
 * 仅在 `FfmpegLibrary.isAvailable()` 为 true 时由调用方选用本工厂；native 缺失时应回退
 * [DolbyVisionExtractorsFactory]（配合原生 `TextRenderer`，用转码后的 Cue），否则原始 ASS
 * 交给原生渲染器会解析失败。缩略图抓帧不需要字幕，仍用 [DolbyVisionExtractorsFactory]。
 *
 * @param tsTimestampSearchBytes 同 [DolbyVisionExtractorsFactory]：TS 算时长的时间戳扫描窗口。
 */
@UnstableApi
class DolbyVisionSubtitleExtractorsFactory(
    private val tsTimestampSearchBytes: Int,
) : ExtractorsFactory {

    /**
     * nextlib 工厂：内部已把 Matroska 换成 `SubtitleMatroskaExtractor` 并保留原始 ASS 样本。
     * 显式关掉「文本轨转码」，避免任何分支把 ASS 提前解析成 Cue。
     */
    private val subtitleBase: FfmpegSubtitleExtractorsFactory =
        FfmpegSubtitleExtractorsFactory().experimentalSetTextTrackTranscodingEnabled(false)

    override fun createExtractors(): Array<Extractor> = createExtractors(Uri.EMPTY, emptyMap())

    override fun createExtractors(
        uri: Uri,
        responseHeaders: Map<String, List<String>>,
    ): Array<Extractor> {
        val base = subtitleBase.createExtractors(uri, responseHeaders)
        return Array(base.size) { index ->
            val extractor = base[index]
            if (extractor is TsExtractor) dolbyVisionTsExtractor() else extractor
        }
    }

    private fun dolbyVisionTsExtractor(): TsExtractor = TsExtractor(
        TsExtractor.MODE_SINGLE_PMT,
        /* extractorFlags= */ 0,
        DefaultSubtitleParserFactory(),
        TimestampAdjuster(/* firstSampleTimestampUs= */ 0),
        DolbyVisionTsPayloadReaderFactory(),
        tsTimestampSearchBytes,
    )
}
