package com.example.videocompare.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PsnrAnalyzerTest {
    @Test
    fun identicalPixelsProduceInfinitePsnr() {
        val result = PsnrAnalyzer.calculate(intArrayOf(0xFF112233.toInt()), intArrayOf(0xFF112233.toInt()))

        assertTrue(result.isInfinite())
    }

    @Test
    fun oneChannelMaximumDifferenceProducesZeroPsnr() {
        val result = PsnrAnalyzer.calculate(intArrayOf(0xFF000000.toInt()), intArrayOf(0xFFFF0000.toInt()))

        assertEquals(4.7712, result, 0.001)
    }

    @Test(expected = IllegalArgumentException::class)
    fun differentPixelCountsAreRejectedInStrictMode() {
        PsnrAnalyzer.calculate(intArrayOf(0xFF000000.toInt()), intArrayOf(0xFF000000.toInt(), 0xFF000000.toInt()))
    }
}
