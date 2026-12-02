package com.paneplay.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackTelemetryTest {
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
