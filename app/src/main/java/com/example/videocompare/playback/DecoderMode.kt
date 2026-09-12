package com.example.videocompare.playback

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
        // 纠偏改速走 AudioTrack 原生变速（混音器层），而不是 media3 默认的
        // 「重采样 PCM → 立即排空音频处理器链」那条路。
        //
        // 默认（false）时 DefaultAudioSink.setAudioProcessorPlaybackParameters 只把新参数
        // 挂到 afterDrainParameters，等下一次喂数据先 drainToEndOfStream() 才生效——即
        // **每改一次速度就排空一次音频处理器链**（SonicAudioProcessor 状态被 flush，产生
        // 不连续 → 可听到的破音）。而漂移纠偏每 50ms 一拍、死区只有 20ms，两路 4K HDR
        // 60fps 的漂移实测长期在 60~250ms 区间来回 → 速度在 1.0↔0.97/1.03 反复改，
        // 日志 hb 的 skips 以 8~20 次/秒持续增长。
        //
        // 开启后参数在 AudioTrack 混音器层即刻生效（官方文档：「take effect more quickly
        // because they are applied at the audio mixer, rather than at the point of writing
        // data to the track」），不再排空管线。代价：缓冲区按 MAX_PLAYBACK_SPEED 放大
        // （几档 100KB 级），且设备若不支持该速度会静默回退（回调会再报一次旧速度）。
        .setEnableAudioTrackPlaybackParams(true)
}
