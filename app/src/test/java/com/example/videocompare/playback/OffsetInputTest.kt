package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OffsetInputTest {
    @Test
    fun parsesSignedMilliseconds() {
        assertEquals(-250L, OffsetInput.parse(" -250 "))
    }

    @Test
    fun rejectsNonNumericMilliseconds() {
        assertNull(OffsetInput.parse("250ms"))
    }
}
