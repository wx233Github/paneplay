package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class SeekRequestPolicyTest {
    @Test
    fun latestSeekReplacesPendingTarget() {
        val policy = SeekRequestPolicy()

        policy.submit(100L)
        policy.submit(900L)

        assertEquals(900L, policy.takeLatest())
    }
}
