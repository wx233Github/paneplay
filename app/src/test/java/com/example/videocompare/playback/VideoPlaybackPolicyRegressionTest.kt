package com.example.videocompare.playback

import com.example.videocompare.media.VideoPlaybackProfile
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPlaybackPolicyRegressionTest {
    @Test
    fun unknownMetadataDoesNotTriggerConservativeMode() {
        val unknown = VideoPlaybackProfile(0, 0, VideoDynamicRange.UNKNOWN, decoderAvailable = true)

        assertFalse(VideoPlaybackPolicy.requiresConservativePlayback(listOf(unknown, unknown)))
    }

    @Test
    fun onlyExplicitHighRiskProfilesAreIdentifiedForAdmission() {
        val fourK = VideoPlaybackProfile(3840, 2160, VideoDynamicRange.SDR)
        val sdr = VideoPlaybackProfile(1920, 1080, VideoDynamicRange.SDR)

        assertTrue(VideoPlaybackPolicy.requiresConservativePlayback(listOf(fourK, sdr)))
    }
}
