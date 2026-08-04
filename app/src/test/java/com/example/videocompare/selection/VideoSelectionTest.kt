package com.example.videocompare.selection

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoSelectionTest {
    @Test
    fun comparisonRequiresAtLeastTwoVideos() {
        assertFalse(VideoSelection.canStartComparison(1))
        assertTrue(VideoSelection.canStartComparison(2))
        assertTrue(VideoSelection.canStartComparison(4))
    }

    @Test
    fun comparisonUsesAtMostFourVideosInTheSelectedOrder() {
        assertEquals(listOf("a", "b", "c", "d"), VideoSelection.limitForComparison(listOf("a", "b", "c", "d", "e")))
    }
}
