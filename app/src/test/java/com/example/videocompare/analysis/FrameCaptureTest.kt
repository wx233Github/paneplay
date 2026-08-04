package com.example.videocompare.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class FrameCaptureTest {
    @Test
    fun convertsMillisecondsToRetrieverMicroseconds() {
        assertEquals(2_500_000L, FrameCapture.timestampUs(2_500L))
    }
}
