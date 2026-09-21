package com.guanlan.compare.playback

import android.content.Context
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector

/** 视频解码方式：硬解（默认）或纯软解。 */
enum class DecoderMode(val label: String, val prefValue: String) {
    HARDWARE("硬解优先", "hardware"),
    SOFTWARE("纯软解", "software");

    companion object {
        const val PREF_KEY = "decoder_mode"

        fun fromStoredValue(value: String?): DecoderMode =
            entries.firstOrNull { it.prefValue == value } ?: HARDWARE
    }
}

/**
 * 按解码方式构建 RenderersFactory（Media3 1.8.1 通过 MediaCodecSelector 控制解码器选择）：
 * - 软解模式：selector 过滤出 software-only 解码器，强制纯软解；
 * - 硬解模式：系统默认选择顺序（硬解优先、软解兜底）。
 */
fun videoRenderersFactory(context: Context, mode: DecoderMode): DefaultRenderersFactory {
    val selector = if (mode == DecoderMode.SOFTWARE) {
        MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
                .filter { it.softwareOnly }
        }
    } else {
        MediaCodecSelector.DEFAULT
    }
    return DefaultRenderersFactory(context)
        .setMediaCodecSelector(selector)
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
