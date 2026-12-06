package com.paneplay.playback

import android.content.Context
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.paneplay.diagnostics.RuntimeLog

/**
 * 视频解码方式（三档）：
 * - [HARDWARE] 自动（默认）：系统默认选择顺序 —— 硬解优先、**软解兜底**；
 * - [HARDWARE_ONLY] 仅硬解：只用硬件解码器，硬解不支持的文件会**无法播放**（诊断固定变量用；在对比页是危险档）；
 * - [SOFTWARE] 仅软解：只用软件解码器，兼容性最好，但耗电、高分辨率可能卡。
 */
enum class DecoderMode(
    val label: String,
    val prefValue: String
) {
    HARDWARE("自动（硬解优先）", "hardware"),
    HARDWARE_ONLY("仅硬解", "hardware_only"),
    SOFTWARE("仅软解", "software");

    /** 是否允许软件解码器参与（= 允许软解兜底）。仅 [HARDWARE_ONLY] 不允许。 */
    val allowsSoftware: Boolean get() = this != HARDWARE_ONLY

    /** 是否只用软件解码器。 */
    val softwareOnly: Boolean get() = this == SOFTWARE

    companion object {
        const val PREF_KEY = "decoder_mode"

        /** 缺省/未知值一律回落 [HARDWARE]（老存档与脏数据同一处理）。 */
        fun fromStoredValue(value: String?): DecoderMode =
            entries.firstOrNull { it.prefValue == value } ?: HARDWARE
    }
}

/**
 * 三档对「解码器清单元数据」的过滤规则（**纯函数**：不碰 Android 运行时，JVM 可直接测）。
 *
 * [DecoderMode.HARDWARE] 档原样返回 —— 硬解优先的顺序由 `MediaCodecSelector.DEFAULT` 自己保证，
 * 这里只做过滤、不重排。
 */
internal fun filterDecoderInfos(
    mode: DecoderMode,
    infos: List<MediaCodecInfo>,
): List<MediaCodecInfo> = when {
    mode.softwareOnly -> infos.filter { it.softwareOnly }
    mode.allowsSoftware -> infos
    else -> infos.filter { !it.softwareOnly }
}

/** 档位 → [MediaCodecSelector]。[DecoderMode.HARDWARE] 直接用默认选择器，不白包一层 lambda。 */
private fun selectorFor(mode: DecoderMode): MediaCodecSelector {
    // 块体而非表达式体：源码扫描门用 functionBody() 取函数体，表达式体取不到（项目既有教训）。
    if (mode == DecoderMode.HARDWARE) {
        return MediaCodecSelector.DEFAULT
    }
    return MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
        filterDecoderInfos(
            mode,
            MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder),
        )
    }
}

/**
 * 按解码方式构建 RenderersFactory（Media3 通过 MediaCodecSelector 控制解码器选择）：
 * - 自动：系统默认选择顺序（硬解优先、软解兜底），直接用 `MediaCodecSelector.DEFAULT`；
 * - 仅硬解：过滤掉 software-only，硬解不支持的文件将无法播放；
 * - 仅软解：只留 software-only，强制纯软解。
 *
 * [dolbyVisionHint] 为 true 表示「这一路已被判定为杜比视界，但容器没带系统解析器认得的
 * DV 信令」（判定见 `media/TsDolbyVisionProbe.kt`）：把 `video/dolby-vision` 的解码器
 * 排到 HEVC 之前。原因：这路报的 mime 是 `video/hevc`，普通 HEVC 解码器会把杜比视界
 * Profile 5 的 IPTPQc2 当 BT.2020 解 → 画面偏色。**优先而非替换**：设备没有 DV 解码器
 * 时自动回退到原顺序，不会把本来能播的流变成不能播。
 */
fun videoRenderersFactory(
    context: Context,
    mode: DecoderMode,
    dolbyVisionHint: Boolean = false,
    preferFfmpegAudio: Boolean = false,
): DefaultRenderersFactory {
    val baseSelector = selectorFor(mode)
    val selector = if (dolbyVisionHint) {
        MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            val fallback = baseSelector.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
            if (mimeType != MimeTypes.VIDEO_H265) {
                fallback
            } else {
                val dolbyVision = baseSelector.getDecoderInfos(
                    MimeTypes.VIDEO_DOLBY_VISION,
                    requiresSecureDecoder,
                    requiresTunnelingDecoder,
                )
                RuntimeLog.log(
                    "dv:selector mime=$mimeType dv=[${dolbyVision.joinToString { it.name }}] " +
                        "fallback=[${fallback.joinToString { it.name }}]",
                )
                if (dolbyVision.isEmpty()) fallback else dolbyVision + fallback
            }
        }
    } else {
        baseSelector
    }
    // 用本项目的工厂而不是裸 DefaultRenderersFactory：它在原生渲染器之外追加一个 FFmpeg 视频渲染器，
    // 专门接住「硬解报 FORMAT_EXCEEDS_CAPABILITIES」的文件（10bit H.264 High 10 这类平台没有系统软解器的）。
    // 「仅硬解」档不挂（allowFfmpegVideo = mode.allowsSoftware），语义与下面的 setEnableDecoderFallback 一致。
    // 音频优先 FFmpeg：凡允许软件解码的档（自动、仅软解）都让音频走 FFmpeg 前置解码器。
    //
    // 为什么自动档也要开（2026-12-05 用户实测 + 20:46 诊断日志实证）：这条 AVC 文件的 AAC 音轨
    // 在 `MediaCodecAudioRenderer` 下「登记支持却渲染器永不就绪」，把整个 player 拖在 BUFFERING；
    // 同一文件「硬件视频 + FFmpeg 音频」能正常出画出声（日志 `video-init c2.qti.avc.decoder` +
    // `audio-init ffmpeg…-aac` + `first-frame` + `state READY`）。故音频与视频解耦：视频仍硬解优先，
    // 音频优先 FFmpeg、复用默认 audioSink（不建 AudioSink、不套 AudioProcessor，倍速破音不复现）。
    // 「仅硬解」档仍不挂 FFmpeg（语义=硬解不行就别播）。
    return FfmpegVideoRenderersFactory(
        context,
        allowFfmpegVideo = mode.allowsSoftware,
        preferFfmpegAudio = preferFfmpegAudio || mode.allowsSoftware,
    )
        .setMediaCodecSelector(selector)
        // 解码器 init 失败时允许换下一个（media3 默认关闭）。
        //
        // 为什么必须显式开：上面枚举的 KDoc 一直写着「自动档 = 硬解优先、软解兜底」，但
        // 「候选列表里有软解」≠「硬解 init 失败会自动降级」—— 后者由这个开关控制，关着时
        // 硬解在 `MediaCodec.init` 抛错就直接黑屏（2026-11-16 用户报 4K H.264 黑屏的候选之一）。
        // 「仅硬解」档保持关闭：那一档的语义就是「硬解不行就别播」，开兜底会让它退化成「自动」。
        .setEnableDecoderFallback(mode.allowsSoftware)
        // 纠偏改速**不使用** AudioOutput（AudioTrack）原生变速，走应用层处理。
        //
        // 历史：2026-09-12 曾把它打开（当时的 API 名是 setEnableAudioTrackPlaybackParams），
        // 理由是 media3 默认路径下 `DefaultAudioSink.setAudioProcessorPlaybackParameters` 只把
        // 新参数挂到 afterDrainParameters，下次喂数据先 drainToEndOfStream() —— 每改一次速度
        // 就排空一次音频处理器链，产生可听到的破音。
        //
        // 为什么现在关掉：升级到 media3 1.11.x 后该 API 已被废弃并**改名**为
        // setEnableAudioOutputPlaybackParameters（旧名只是转发到新名），音频管线同时被重做
        // （AudioSink.configure 参数改 data class、AudioProcessor 感知 seek、PCM 缓冲默认改固定
        // 500ms）。开启状态下真机出现「两路同时、固定时间段」的爆音，而 1.8.1 无此现象 ——
        // 即同一个开关在两代实现下行为不同。官方 KDoc 也明示这条路「more device-dependent,
        // less reliable」。
        //
        // 若关掉后旧破音复现，说明 1.11 的软件路径仍未解决 drain 问题，届时改回 true 并另寻他法。
        .setEnableAudioOutputPlaybackParameters(false)
}
