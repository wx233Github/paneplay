package com.example.videocompare.media

import com.example.videocompare.playback.VideoDynamicRange
import com.example.videocompare.playback.VideoPlaybackPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPlaybackPolicyTest {
    @Test
    fun fourKHdrPairUsesConservativePlaybackPolicy() {
        val profile = VideoPlaybackProfile(3840, 2160, VideoDynamicRange.HDR10)

        assertTrue(VideoPlaybackPolicy.requiresConservativePlayback(listOf(profile, profile)))
        assertFalse(VideoPlaybackPolicy.shouldDisableAutomaticReseek(listOf(profile, profile)))
    }

    @Test
    fun standardSdrPairKeepsAutomaticReseekAvailable() {
        val profile = VideoPlaybackProfile(1920, 1080, VideoDynamicRange.SDR)

        assertFalse(VideoPlaybackPolicy.requiresConservativePlayback(listOf(profile, profile)))
        assertFalse(VideoPlaybackPolicy.shouldDisableAutomaticReseek(listOf(profile, profile)))
    }

    @Test
    fun dolbyVisionIsAlwaysTreatedAsHighRisk() {
        val profile = VideoPlaybackProfile(1920, 1080, VideoDynamicRange.DOLBY_VISION)

        assertTrue(VideoPlaybackPolicy.requiresConservativePlayback(listOf(profile, profile)))
    }
}
