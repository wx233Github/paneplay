package com.example.videocompare.playback

import com.example.videocompare.media.VideoPlaybackProfile

enum class VideoDynamicRange {
    SDR,
    HDR,
    DOLBY_VISION,
    UNKNOWN,
}

object VideoPlaybackPolicy {
    fun requiresConservativePlayback(profiles: List<VideoPlaybackProfile>): Boolean =
        profiles.any { profile ->
            profile.dynamicRange == VideoDynamicRange.HDR ||
                profile.dynamicRange == VideoDynamicRange.DOLBY_VISION ||
                profile.width >= 3840 ||
                profile.height >= 2160
        }

    fun shouldDisableAutomaticReseek(@Suppress("UNUSED_PARAMETER") profiles: List<VideoPlaybackProfile>): Boolean = false
}
