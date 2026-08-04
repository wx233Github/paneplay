package com.example.videocompare.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SsimAnalyzerTest {
    @Test
    fun identicalGrayscaleSamplesHavePerfectSimilarity() {
        assertEquals(1.0, SsimAnalyzer.calculate(doubleArrayOf(10.0, 20.0, 30.0), doubleArrayOf(10.0, 20.0, 30.0)), 0.0001)
    }

    @Test
    fun changedGrayscaleSamplesHaveLowerSimilarity() {
        val result = SsimAnalyzer.calculate(doubleArrayOf(10.0, 20.0, 30.0), doubleArrayOf(200.0, 210.0, 220.0))

        assertTrue(result < 1.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unequalSampleCountsAreRejected() {
        SsimAnalyzer.calculate(doubleArrayOf(10.0), doubleArrayOf(10.0, 20.0))
    }
}
