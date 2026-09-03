package com.example.videocompare.playback

import com.example.videocompare.media.VideoPlaybackProfile

enum class VideoDynamicRange {
    SDR,
    HDR,
    DOLBY_VISION,
    UNKNOWN,
}

object VideoPlaybackPolicy {
    /** 4K 级判定用像素数：3168×1440 这类横竖都低于 3840/2160 阈值的 4.5MP 视频也要命中，2560×1440（3.7MP）不误伤 */
    const val CONSERVATIVE_PIXEL_THRESHOLD = 4_000_000L

    fun requiresConservativePlayback(profiles: List<VideoPlaybackProfile>): Boolean =
        profiles.any { profile ->
            profile.dynamicRange == VideoDynamicRange.HDR ||
                profile.dynamicRange == VideoDynamicRange.DOLBY_VISION ||
                profile.width.toLong() * profile.height >= CONSERVATIVE_PIXEL_THRESHOLD
        }

    fun shouldDisableAutomaticReseek(@Suppress("UNUSED_PARAMETER") profiles: List<VideoPlaybackProfile>): Boolean = false
}
