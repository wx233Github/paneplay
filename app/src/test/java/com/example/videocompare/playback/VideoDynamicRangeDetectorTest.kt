package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class VideoDynamicRangeDetectorTest {
    @Test
    fun dolbyVisionCodecStringTakesPriorityOverHevcMime() {
        assertEquals(
            VideoDynamicRange.DOLBY_VISION,
            VideoDynamicRangeDetector.detect("video/hevc", "dvhe.08.06", hdrTransfer = false),
        )
    }

    @Test
    fun hdrTransferIsDetectedWhenCodecIsNotDolbyVision() {
        assertEquals(
            VideoDynamicRange.HDR,
            VideoDynamicRangeDetector.detect("video/hevc", "hvc1.2.4.L153", hdrTransfer = true),
        )
    }

    @Test
    fun unsupportedDolbyVisionIsBlockedInsteadOfShowingInvalidColors() {
        assertEquals(
            VideoPlaybackDecision.BLOCK_DOLBY_VISION,
            VideoPlaybackDecisionPolicy.forDevice(
                dynamicRange = VideoDynamicRange.DOLBY_VISION,
                decoderAvailable = false,
            ),
        )
    }

    @Test
    fun dolbyVisionPlaybackRequiresDisplaySupport() {
        assertEquals(
            VideoPlaybackDecision.BLOCK_DOLBY_VISION,
            VideoPlaybackDecisionPolicy.forDevice(
                dynamicRange = VideoDynamicRange.DOLBY_VISION,
                decoderAvailable = true,
                displaySupportsDolbyVision = false,
            ),
        )
        assertFalse(
            VideoPlaybackDecisionPolicy.forDevice(
                dynamicRange = VideoDynamicRange.HDR,
                decoderAvailable = true,
                displaySupportsDolbyVision = false,
            ) == VideoPlaybackDecision.BLOCK_DOLBY_VISION,
        )
    }
}
