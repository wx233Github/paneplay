package com.example.videocompare.session

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionUriAccessTest {
    @Test
    fun acceptsSessionWhenEveryVideoIsAccessible() {
        assertTrue(SessionUriAccess.canRestore(listOf(true, true)))
    }

    @Test
    fun rejectsSessionWhenAnyVideoIsUnavailable() {
        assertFalse(SessionUriAccess.canRestore(listOf(true, false)))
    }
}
