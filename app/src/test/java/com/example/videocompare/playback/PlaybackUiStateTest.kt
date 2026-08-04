package com.example.videocompare.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackUiStateTest {
    @Test
    fun pauseClickImmediatelyChangesUiToPaused() {
        val state = PlaybackUiState(true)
        assertFalse(state.afterToggle())
    }

    @Test
    fun playClickImmediatelyChangesUiToPlaying() {
        val state = PlaybackUiState(false)
        assertTrue(state.afterToggle())
    }
}
