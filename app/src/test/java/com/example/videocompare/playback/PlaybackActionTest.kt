package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackActionTest {
    @Test
    fun playRestartsFromZeroWhenTimelineIsAtEnd() {
        assertEquals(0L, PlaybackAction.playPosition(3_000L, 3_000L))
    }

    @Test
    fun playKeepsCurrentPositionBeforeEnd() {
        assertEquals(2_500L, PlaybackAction.playPosition(2_500L, 3_000L))
    }
}
