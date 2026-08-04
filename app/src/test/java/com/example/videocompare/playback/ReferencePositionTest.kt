package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class ReferencePositionTest {
    @Test
    fun logicalPositionRemovesReferenceOffset() {
        assertEquals(1_000L, ReferencePosition.logicalPosition(1_320L, 320L, 10_000L))
    }
}
