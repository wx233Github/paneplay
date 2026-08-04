package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class BufferingStatsTest {
    @Test
    fun defaultsToZero() {
        val stats = BufferingStats()

        assertEquals(0, stats.count)
        assertEquals(0L, stats.totalMs)
        assertEquals(0L, stats.totalSeconds)
    }

    @Test
    fun totalSecondsRoundsDown() {
        val stats = BufferingStats(count = 3, totalMs = 7_600L)

        assertEquals(3, stats.count)
        assertEquals(7L, stats.totalSeconds)
    }
}
