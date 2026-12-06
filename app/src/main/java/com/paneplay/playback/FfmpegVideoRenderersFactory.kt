package com.paneplay.playback

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.metadata.MetadataOutput
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.video.VideoRendererEventListener
import com.paneplay.diagnostics.RuntimeLog
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegAudioRenderer
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegLibrary
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegTextRenderer
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegVideoRenderer
import io.github.anilbeesetti.nextlib.media3ext.renderer.NextTextRenderer

/**
 * 在 media3 原生渲染器之外**再挂 FFmpeg 渲染器**的工厂：视频走 `FfmpegVideoRenderer`（10bit 软解兜底），
 * 字幕走 `FfmpegTextRenderer`（libass 逐帧渲染，还原 ASS 定位/动画，向 Only Player 看齐）。
 *
 * ## 视频部分：为什么需要 FFmpeg 视频渲染器
 * 2026-11-17 用户报的 4K MKV 黑屏，日志给出了确定结论：`avc1.6E003C` 是 10bit H.264（High 10），
 * 设备硬解器 `c2.qti.avc.decoder` 初始化成功、格式也下发成功，但能力判定为
 * `NO_EXCEEDS_CAPABILITIES` → 释放解码器 → `ERROR_CODE_DECODING_FAILED`。
 * Android 平台没有 10bit H.264 的系统软解器，所以「自动档的软解兜底」在这类文件上兜不住 ——
 * 必须有自带解码器的渲染器（nextlib 的 FFmpeg 扩展，`libavcodec` 里含 High 10）。
 *
 * ## 字幕部分：为什么换成 libass（2026-11-17 用户确认续做）
 * media3 原生 `TextRenderer` 只能显示「已解析成 Cue 的纯文本」，ASS 的定位、旋转、动画、特效全部丢失。
 * 要做到与 Only Player 一致，必须用 libass 逐帧渲染：nextlib 的 `FfmpegTextRenderer` 用 `libass`
 * 把 ASS 脚本直接栅格化成位图，再交给 `SubtitleView` 显示。故本工厂现在**同时**覆写
 * [buildTextRenderers]：把原生 `TextRenderer` 换成 `FfmpegTextRenderer` + `NextTextRenderer`
 * （`NextTextRenderer` 兜住非 ASS 的纯文本字幕）。这与 nextlib 自带 `NextRenderersFactory`、
 * 以及 Only Player 的 `NormalizingRenderersFactory` 做法一致。
 *
 * ### 视口同步（ASS 尺寸/定位的关键）
 * `FfmpegTextRenderer` 的绘制尺寸靠 `handleMessage(FfmpegTextRenderer.MSG_SET_VIEWPORT, Size)` 传入。
 * media3 的 `ExoPlayerImpl.maybeNotifySurfaceSizeChanged` 在 surface 尺寸变化时会自动给「文本类型」
 * 渲染器发 `sendRendererMessage(TRACK_TYPE_TEXT, 14, Size)`（14 即 `MSG_SET_VIEWPORT`）。但
 * `sendRendererMessage` 未必覆盖到当前未启用的那个文本渲染器，所以 [createRenderers] 里照 nextlib
 * 的做法给每个文本渲染器包一层 [TextViewportForwarder]：无论哪个文本渲染器收到视口消息，都转发给
 * 所有 `FfmpegTextRenderer`，保证切字幕轨时尺寸已经就绪。
 *
 * ## 挂在哪一档（仅约束视频渲染器）
 * - [DecoderMode.HARDWARE]（自动）与 [DecoderMode.SOFTWARE]：**追加**到视频渲染器表末尾 ——
 *   硬解能解就用硬解，硬解报不支持时由它接手；「仅软解」档同样允许它作为最后兜底。
 * - [DecoderMode.HARDWARE_ONLY]：视频**不挂** —— 那一档的语义是「硬解不行就别播」。
 *   字幕渲染与视频解码方式无关，仍按 `FfmpegLibrary` 是否可用来决定是否挂 libass。
 *
 * 视频追加而非插到最前：`DefaultTrackSelector` 按渲染器表顺序挑第一个「支持该格式」的渲染器，
 * 硬解报 `FORMAT_HANDLED` 时仍然选中硬解；只有硬解报 3（`FORMAT_EXCEEDS_CAPABILITIES`）或
 * 完全不支持时才会轮到它。
 *
 * 所有 nextlib 依赖都包了 `FfmpegLibrary.isAvailable()` 与 `runCatching`：native 库缺失（ABI 裁剪、
 * 包被裁剪）时静默回退到 media3 原生实现，宁可是原来的行为，也不要为了兜底把播放/字幕搞崩。
 */
internal class FfmpegVideoRenderersFactory(
    context: Context,
    /** 是否允许挂 FFmpeg 视频渲染器（「仅硬解」档为 false）。字幕不受此开关影响。 */
    private val allowFfmpegVideo: Boolean,
    /**
     * 是否让音频解码**优先**走 FFmpeg（`FfmpegAudioRenderer` 插表头，先于 `MediaCodecAudioRenderer`）。
     *
     * 凡允许软件解码的档（自动、仅软解）都由 [DecoderMode.videoRenderersFactory] 置为 true；「仅硬解」
     * 保持 false。原因：这条 AVC 文件的 AAC 音轨在 `MediaCodecAudioRenderer` 下始终不就绪
     * （`audio-advance` 永不触发、位置恒 0、永远 BUFFERING），关掉音轨后视频能正常播放；音频改走
     * FFmpeg 后音画俱正常（2026-12-05 真机日志，见 docs/design-log/playback.md）。
     */
    private val preferFfmpegAudio: Boolean = false,
) : DefaultRenderersFactory(context) {
    /**
     * 音频渲染器：仅在 [preferFfmpegAudio] 打开时把 `FfmpegAudioRenderer` 插到音频渲染器表**表头**，
     * 让它先于 `MediaCodecAudioRenderer` 被 `DefaultTrackSelector` 选中。
     *
     * 为什么需要：某条 AVC 文件的 AAC 音轨在 `MediaCodecAudioRenderer` 下始终不就绪
     * （`audio-advance` 永不触发，位置恒 0、永远 BUFFERING），关掉音轨后视频能正常播放；
     * 2026-12-05 真机定位：音频改走 FFmpeg 后音画俱正常（见 docs/design-log/playback.md）。
     *
     * 关键约束：**复用入参 [audioSink]，不新建 AudioSink、不套任何 AudioProcessor**。历史上「自定义
     * AudioSink + 音频处理器」会在倍速/纠偏改速时排空管线爆音；这里直接复用 media3 建好的默认
     * AudioSink，速度/纠偏行为与原生路径逐字一致，规避该破音根因。
     */
    override fun buildAudioRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        audioSink: AudioSink,
        eventHandler: Handler,
        eventListener: AudioRendererEventListener,
        out: ArrayList<Renderer>,
    ) {
        if (preferFfmpegAudio && ffmpegAvailable()) {
            val added = runCatching {
                out.add(0, FfmpegAudioRenderer(eventHandler, eventListener, audioSink))
            }.isSuccess
            RuntimeLog.log(
                if (added) "dec:ffmpeg audio-preferred" else "dec:ffmpeg audio-attach-failed，回退 media3 原生音频",
            )
        }
        super.buildAudioRenderers(
            context,
            extensionRendererMode,
            mediaCodecSelector,
            enableDecoderFallback,
            audioSink,
            eventHandler,
            eventListener,
            out,
        )
    }

    override fun buildVideoRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        eventHandler: Handler,
        eventListener: VideoRendererEventListener,
        allowedVideoJoiningTimeMs: Long,
        out: ArrayList<Renderer>,
    ) {
        // 原生那条路（硬解 + 系统软解）先按原样铺好，行为与改造前逐字一致
        super.buildVideoRenderers(
            context,
            extensionRendererMode,
            mediaCodecSelector,
            enableDecoderFallback,
            eventHandler,
            eventListener,
            allowedVideoJoiningTimeMs,
            out,
        )
        if (!allowFfmpegVideo) return
        // native 库加载失败（缺 ABI、包被裁剪）时静默跳过：宁可是原来的行为，也不要为了兜底把播放搞崩
        if (!ffmpegAvailable()) return
        runCatching {
            out.add(
                FfmpegVideoRenderer(
                    allowedVideoJoiningTimeMs,
                    eventHandler,
                    eventListener,
                    FFMPEG_DECODER_THREADS,
                ),
            )
        }.onSuccess {
            RuntimeLog.log("dec:ffmpeg attached version=${runCatching { FfmpegLibrary.getVersion() }.getOrDefault("?")}")
        }.onFailure {
            // 构造失败不该把整个播放器带崩（nextlib 自己的实现在这里抛 RuntimeException）
            RuntimeLog.log("dec:ffmpeg attach-failed ${it.javaClass.simpleName}: ${it.message}")
        }
    }

    /**
     * 把字幕渲染器换成 libass 通路：[FfmpegTextRenderer] 处理 ASS（含 MKV 内嵌字体），
     * [NextTextRenderer] 兜住纯文本字幕。**不调 `super`** —— 原生 `TextRenderer` 必须从表里拿掉，
     * 否则它和 libass 会争抢同一条字幕轨，且 raw ASS 样本喂给原生渲染器会解析失败。
     *
     * native 不可用或构造失败时回退 `super.buildTextRenderers`，字幕退回 media3 原生表现（不中断播放）。
     */
    override fun buildTextRenderers(
        context: Context,
        output: TextOutput,
        outputLooper: Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>,
    ) {
        if (!ffmpegAvailable()) {
            super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, out)
            return
        }
        // 先装进临时表再整体并入：避免「只加进去一半（FfmpegTextRenderer 成功、NextTextRenderer 失败）」
        // 导致既没有原生兜底、又缺纯文本渲染器的半残状态。
        val staged = ArrayList<Renderer>(2)
        val ok = runCatching {
            staged.add(FfmpegTextRenderer(context, output, outputLooper))
            staged.add(NextTextRenderer(output, outputLooper))
        }.isSuccess
        if (ok) {
            out.addAll(staged)
            RuntimeLog.log("sub:libass attached version=${runCatching { FfmpegLibrary.getVersion() }.getOrDefault("?")}")
        } else {
            super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, out)
            RuntimeLog.log("sub:libass attach-failed，回退 media3 原生 TextRenderer")
        }
    }

    /**
     * 复刻 nextlib `NextRenderersFactory` 的视口透传：把每个「文本类型」渲染器包一层
     * [TextViewportForwarder]，使 `MSG_SET_VIEWPORT` 消息能同时送达所有 `FfmpegTextRenderer`。
     *
     * 没有 `FfmpegTextRenderer`（native 不可用、已回退原生）时原样返回，零副作用。
     */
    override fun createRenderers(
        eventHandler: Handler,
        videoRendererEventListener: VideoRendererEventListener,
        audioRendererEventListener: AudioRendererEventListener,
        textRendererOutput: TextOutput,
        metadataRendererOutput: MetadataOutput,
    ): Array<Renderer> {
        val renderers = super.createRenderers(
            eventHandler,
            videoRendererEventListener,
            audioRendererEventListener,
            textRendererOutput,
            metadataRendererOutput,
        )
        val ffmpegTexts = renderers.filterIsInstance<FfmpegTextRenderer>()
        if (ffmpegTexts.isEmpty()) return renderers
        return renderers.map { renderer ->
            if (renderer.trackType == C.TRACK_TYPE_TEXT) TextViewportForwarder(renderer, ffmpegTexts) else renderer
        }.toTypedArray()
    }

    private fun ffmpegAvailable(): Boolean = runCatching { FfmpegLibrary.isAvailable() }.getOrDefault(false)

    /**
     * 文本渲染器的视口转发壳：自身收发的 `MSG_SET_VIEWPORT` 原样转给所有 [FfmpegTextRenderer]。
     * 只覆写 `handleMessage`，其余渲染行为全部委托给被包裹的渲染器。
     */
    private class TextViewportForwarder(
        delegate: Renderer,
        private val ffmpegTexts: List<FfmpegTextRenderer>,
    ) : ForwardingRenderer(delegate) {
        override fun handleMessage(messageType: Int, message: Any?) {
            super.handleMessage(messageType, message)
            if (messageType == TEXT_VIEWPORT_MESSAGE) {
                ffmpegTexts.forEach { it.handleMessage(messageType, message) }
            }
        }
    }

    private companion object {
        /**
         * 视口消息 id = 14。
         *
         * 用字面量而不是 `FfmpegTextRenderer.MSG_SET_VIEWPORT`：那个常量在 nextlib 里是
         * `internal`（Kotlin 模块内可见），本模块拿不到；它的值就是 14，与 media3
         * `ExoPlayerImpl.maybeNotifySurfaceSizeChanged` 里 `sendRendererMessage(TRACK_TYPE_TEXT, 14, Size)`
         * 发出的 id 一致（`NativeRenderer.handleMessage` 的 `id == 14 → Size → setViewportSize` 分支）。
         * 注释锁住对应关系，nextlib 若改值需同步改这里。
         */
        const val TEXT_VIEWPORT_MESSAGE = 14

        /**
         * 软解线程数。10bit 4K 单靠 2 线程跟不上 24fps，但给太多会把多路同框的另外三路挤掉；
         * 4 是本项目 2~4 路场景下的折中（单视频页只有一路时同样适用）。
         */
        const val FFMPEG_DECODER_THREADS = 4
    }
}
