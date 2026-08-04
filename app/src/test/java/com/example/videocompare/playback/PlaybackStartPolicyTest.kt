package com.example.videocompare.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackStartPolicyTest {
    @Test
    fun playbackWaitsUntilEveryActiveSourceIsReady() {
        assertFalse(
            PlaybackStartPolicy.canStart(
                setOf("video-0", "video-1"),
                mapOf("video-0" to true, "video-1" to false),
            ),
        )
        assertTrue(
            PlaybackStartPolicy.canStart(
                setOf("video-0", "video-1"),
                mapOf("video-0" to true, "video-1" to true),
            ),
        )
    }
}
