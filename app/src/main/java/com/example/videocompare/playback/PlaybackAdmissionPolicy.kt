package com.example.videocompare.playback

import com.example.videocompare.media.VideoPlaybackProfile

object PlaybackAdmissionPolicy {
    fun allowedSourceIds(
        profiles: List<VideoPlaybackProfile>,
        memoryClassMb: Int,
    ): Set<String> {
        val ids = profiles.indices.map { "video-$it" }
        val highMemorySources = profiles.withIndex()
            .filter { (_, profile) -> profile.width >= 3840 && profile.height >= 2160 }
            .map { it.index }
        val maxSources = when {
            memoryClassMb <= 256 && highMemorySources.size > 1 -> 1
            memoryClassMb <= 384 && highMemorySources.size > 2 -> 2
            else -> ids.size
        }
        return ids.take(maxSources).toSet()
    }

    fun warningFor(
        profiles: List<VideoPlaybackProfile>,
        memoryClassMb: Int,
    ): String? = if (allowedSourceIds(profiles, memoryClassMb).size < profiles.size) {
        "设备可用内存不足，已只播放部分高分辨率视频以避免闪退"
    } else {
        null
    }
}
