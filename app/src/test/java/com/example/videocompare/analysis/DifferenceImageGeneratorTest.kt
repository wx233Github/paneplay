package com.example.videocompare.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class DifferenceImageGeneratorTest {
    @Test
    fun equalPixelsBecomeBlack() {
        assertEquals(0xFF000000.toInt(), DifferenceImageGenerator.absoluteDifference(0xFF112233.toInt(), 0xFF112233.toInt()))
    }

    @Test
    fun channelDifferencesAreKeptInTheOutput() {
        assertEquals(0xFF330000.toInt(), DifferenceImageGenerator.absoluteDifference(0xFF000000.toInt(), 0xFF330000.toInt()))
    }
}
