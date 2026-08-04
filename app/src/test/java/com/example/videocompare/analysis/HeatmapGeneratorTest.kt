package com.example.videocompare.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class HeatmapGeneratorTest {
    @Test
    fun zeroDifferenceIsDarkBlue() {
        assertEquals(0xFF1428A0.toInt(), HeatmapGenerator.colorForDifference(0))
    }

    @Test
    fun maximumDifferenceIsRed() {
        assertEquals(0xFFFF1F1F.toInt(), HeatmapGenerator.colorForDifference(255))
    }
}
