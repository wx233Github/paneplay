package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSessionStateTest {
    @Test
    fun beginSeekStartsAtCurrentPosition() {
        val state = PlaybackSessionState(isPlaying = true, positionMs = 1_000L).beginSeek()

        assertTrue(state.isSeeking)
        assertEquals(1_000L, state.seekPositionMs)
    }

    @Test
    fun updateSeekMovesDisplayPositionWhileSeeking() {
        val state = PlaybackSessionState(isPlaying = true, positionMs = 1_000L).beginSeek()
        val moved = state.updateSeek(2_000L)

        assertEquals(2_000L, moved.displayPositionMs)
        assertEquals(1_000L, moved.positionMs)
    }

    @Test
    fun commitSeekKeepsLogicalPositionSetBySeek() {
        // seek() 已把逻辑位置设为目标（positionMs），commitSeek 只退出 seek 状态，
        // 不回退到 beginSeek 时保存的 seekPositionMs（否则进度条时间不更新、画面却已跳转）
        val state = PlaybackSessionState(isPlaying = true, positionMs = 2_000L, seekPositionMs = 1_000L)
            .commitSeek()

        assertFalse(state.isSeeking)
        assertEquals(2_000L, state.positionMs)
    }

    @Test
    fun cancelSeekRestoresPreSeekPosition() {
        val state = PlaybackSessionState(isPlaying = true, positionMs = 1_000L)
            .beginSeek()
            .updateSeek(3_000L)
            .cancelSeek()

        assertFalse(state.isSeeking)
        assertEquals(1_000L, state.positionMs)
    }
}
