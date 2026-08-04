package com.example.videocompare.analysis

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisOperationTest {
    @Test
    fun onlyOneFrameOperationCanRunAtATime() {
        assertTrue(AnalysisOperation.canStart(isRunning = false))
        assertFalse(AnalysisOperation.canStart(isRunning = true))
    }
}
