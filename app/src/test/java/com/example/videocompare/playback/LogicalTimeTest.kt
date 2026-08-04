package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class LogicalTimeTest {
    @Test
    fun unknownDurationDoesNotCreateAnEmptyClampRange() {
        assertEquals(320L, LogicalTime.playerPosition(0L, 320L, Long.MIN_VALUE + 1L))
    }
    @Test
    fun playerPositionAppliesPositiveOffset() {
        assertEquals(1_320L, LogicalTime.playerPosition(1_000L, 320L, 10_000L))
    }

    @Test
    fun playerPositionClampsBeforeStart() {
        assertEquals(0L, LogicalTime.playerPosition(100L, -320L, 10_000L))
    }

    @Test
    fun playerPositionClampsAtDuration() {
        assertEquals(10_000L, LogicalTime.playerPosition(9_900L, 320L, 10_000L))
    }

    @Test
    fun logicalPositionRemovesOffset() {
        assertEquals(1_000L, LogicalTime.logicalPosition(1_320L, 320L, 10_000L))
    }
}
