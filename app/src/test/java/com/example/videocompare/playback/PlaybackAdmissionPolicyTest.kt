package com.example.videocompare.playback

import com.example.videocompare.media.VideoPlaybackProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackAdmissionPolicyTest {
    @Test
    fun lowMemoryDeviceLimitsMultipleFourKSources() {
        val profiles = listOf(
            VideoPlaybackProfile(3840, 2160, VideoDynamicRange.HDR10),
            VideoPlaybackProfile(3840, 2160, VideoDynamicRange.HDR10),
        )

        assertEquals(setOf("video-0"), PlaybackAdmissionPolicy.allowedSourceIds(profiles, 256))
    }

    @Test
    fun ordinarySourcesAreNotLimited() {
        val profiles = listOf(
            VideoPlaybackProfile(1920, 1080, VideoDynamicRange.SDR),
            VideoPlaybackProfile(1920, 1080, VideoDynamicRange.SDR),
        )

        assertEquals(setOf("video-0", "video-1"), PlaybackAdmissionPolicy.allowedSourceIds(profiles, 256))
        assertNull(PlaybackAdmissionPolicy.warningFor(profiles, 256))
    }
}
