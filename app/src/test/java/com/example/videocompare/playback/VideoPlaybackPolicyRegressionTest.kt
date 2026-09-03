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

    @Test
    fun nearFourKResolutionBelowAxisThresholdsIsStillHighRisk() {
        // 真机案例：3168×1440（4.5MP）横竖都低于 3840/2160，但解压能力已属 4K 级
        val ultrawide = VideoPlaybackProfile(3168, 1440, VideoDynamicRange.SDR)
        val portrait = VideoPlaybackProfile(1440, 3168, VideoDynamicRange.SDR)
        val qhd = VideoPlaybackProfile(2560, 1440, VideoDynamicRange.SDR)

        assertTrue(VideoPlaybackPolicy.requiresConservativePlayback(listOf(ultrawide)))
        assertTrue(VideoPlaybackPolicy.requiresConservativePlayback(listOf(portrait)))
        assertFalse(VideoPlaybackPolicy.requiresConservativePlayback(listOf(qhd)))
    }
}
