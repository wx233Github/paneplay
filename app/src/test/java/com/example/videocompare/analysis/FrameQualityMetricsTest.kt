package com.example.videocompare.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class FrameQualityMetricsTest {
    @Test
    fun identicalRgbPixelsHavePerfectSsim() {
        assertEquals(1.0, FrameQualityMetrics.ssim(intArrayOf(0xFF112233.toInt()), intArrayOf(0xFF112233.toInt())), 0.0001)
    }
}
