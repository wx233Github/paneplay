package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class InspectionSettingsTest {
    @Test
    fun stepOptionsExposeThreeSupportedDurations() {
        assertEquals(listOf(100L, 500L, 1_000L), InspectionSettings.stepOptionsMs)
    }

    @Test
    fun frameStepUsesReferenceFrameRate() {
        assertEquals(40L, FrameStepPolicy.stepMs(25f))
        assertEquals(17L, FrameStepPolicy.stepMs(60f))
    }

    @Test
    fun frameIndexUsesReferenceFrameRate() {
        assertEquals(25L, FrameStepPolicy.frameIndex(1_000L, 25f))
    }

    @Test
    fun referenceChangeUsesReferenceForAudioWhenFollowingReference() {
        assertEquals("video-2", InspectionSettings.audioSourceAfterReferenceChange("video-0", "video-2", true))
    }

    @Test
    fun referenceChangePreservesManualAudioSelection() {
        assertEquals("video-1", InspectionSettings.audioSourceAfterReferenceChange("video-1", "video-2", false))
    }
}
