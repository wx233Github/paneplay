package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackTelemetryTest {
    @Test
    fun calculatesRenderedFpsFromFrameDelta() {
        assertEquals(30f, PlaybackTelemetryCalculator.fps(120L, 4_000L)!!, 0.01f)
    }

    @Test
    fun doesNotReportFpsWithoutElapsedTime() {
        assertNull(PlaybackTelemetryCalculator.fps(10L, 0L))
    }

    @Test
    fun reportsDroppedAndSkippedFramesTogether() {
        val telemetry = PlaybackTelemetry(
            renderedFrames = 120L,
            droppedFrames = 3L,
            skippedFrames = 2L,
        )

        assertEquals(5L, telemetry.totalLostFrames)
    }

    @Test
    fun labelsDecoderKind() {
        assertEquals("硬解", PlaybackTelemetry(isHardwareDecoder = true).decoderLabel)
        assertEquals("软解", PlaybackTelemetry(isHardwareDecoder = false).decoderLabel)
        assertEquals("—", PlaybackTelemetry().decoderLabel)
    }
}
