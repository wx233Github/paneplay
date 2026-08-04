package com.example.videocompare.playback

import androidx.media3.common.Player
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BufferingIndicatorPolicyTest {
    @Test
    fun pausedBufferingDoesNotShowSpinner() {
        assertFalse(BufferingIndicatorPolicy.shouldShow(false, false, Player.STATE_BUFFERING))
    }

    @Test
    fun playingBufferingShowsSpinner() {
        assertTrue(BufferingIndicatorPolicy.shouldShow(true, false, Player.STATE_BUFFERING))
    }

    @Test
    fun seekingHidesSpinnerEvenWhilePlaying() {
        assertFalse(BufferingIndicatorPolicy.shouldShow(true, true, Player.STATE_BUFFERING))
    }
}
