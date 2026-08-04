package com.example.videocompare.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class AnalysisTargetTest {
    @Test
    fun targetFallsBackToFirstNonReferenceSource() {
        assertEquals("video-1", AnalysisTarget.resolve("video-0", null, listOf("video-0", "video-1", "video-2")))
    }

    @Test
    fun targetKeepsValidUserSelection() {
        assertEquals("video-2", AnalysisTarget.resolve("video-0", "video-2", listOf("video-0", "video-1", "video-2")))
    }

    @Test
    fun targetNeverUsesTheReferenceSource() {
        assertEquals("video-1", AnalysisTarget.resolve("video-0", "video-0", listOf("video-0", "video-1")))
    }
}
