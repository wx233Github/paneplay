package com.example.videocompare.playback

import android.media.MediaCodecList

/** 解码器软硬解判断：根据 ExoPlayer 上报的 decoderName 查 MediaCodecList。 */
object DecoderInfo {
    fun isHardware(decoderName: String): Boolean = runCatching {
        val info = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
            .firstOrNull { it.name == decoderName }
            ?: return false
        !info.isSoftwareOnly && !info.isEncoder
    }.getOrDefault(false)
}
