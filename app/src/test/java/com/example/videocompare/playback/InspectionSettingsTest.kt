package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class InspectionSettingsTest {
    @Test
    fun stepOptionsExposeSupportedDurations() {
        assertEquals(listOf(5_000L, 10_000L, 30_000L, 60_000L), InspectionSettings.stepTimeOptionsMs)
        assertEquals(listOf(1, 3, 5, 10), InspectionSettings.stepFrameOptions)
    }

    @Test
    fun stepLabelFormatsByMode() {
        assertEquals("10 秒", InspectionSettings.stepLabel(StepMode.TIME, 10_000L, 1))
        assertEquals("逐帧 · 5 帧", InspectionSettings.stepLabel(StepMode.FRAME, 5_000L, 5))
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
