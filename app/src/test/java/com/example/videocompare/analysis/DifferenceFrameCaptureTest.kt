package com.example.videocompare.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class DifferenceFrameCaptureTest {
    @Test
    fun outputNameUsesTheCurrentLogicalPosition() {
        assertEquals("video_difference_1250ms.png", DifferenceFrameCapture.fileName(1_250L))
    }
}
