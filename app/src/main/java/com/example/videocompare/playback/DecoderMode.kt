package com.example.videocompare.playback

import android.content.Context
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector

/** 视频解码方式：硬解优先（默认）或纯软解。 */
enum class DecoderMode(val label: String, val description: String, val prefValue: String) {
    HARDWARE("硬解优先", "优先硬件解码，性能更好", "hardware"),
    SOFTWARE("软解", "只用软件解码，兼容性优先", "software");

    companion object {
        const val PREF_KEY = "decoder_mode"

        fun fromStoredValue(value: String?): DecoderMode =
            entries.firstOrNull { it.prefValue == value } ?: HARDWARE
    }
}

/**
 * 按解码方式构建 RenderersFactory（Media3 1.5.x 通过 MediaCodecSelector 控制解码器选择）：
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
    return DefaultRenderersFactory(context).setMediaCodecSelector(selector)
}
