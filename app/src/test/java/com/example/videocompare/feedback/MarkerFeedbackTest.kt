package com.example.videocompare.feedback

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkerFeedbackTest {
    @Test
    fun markerMessageIsShort() {
        assertEquals("标记已添加", MarkerFeedback.added)
    }
}
