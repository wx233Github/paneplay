package com.example.videocompare.analysis

import com.example.videocompare.export.ObservationPngComposer

import org.junit.Assert.assertEquals
import org.junit.Test

class DifferenceFrameCaptureTest {
    @Test
    fun outputHeightIncludesBothDifferenceAndRoiSections() {
        assertEquals(
            100 + 720 + (360 + 24) + (180 + 24),
            ObservationPngComposer.outputHeight(100, 720, 360, 180),
        )
    }

    @Test
    fun outputNameUsesTheCurrentLogicalPosition() {
        assertEquals("video_difference_1250ms.png", DifferenceFrameCapture.fileName(1_250L))
    }
}
