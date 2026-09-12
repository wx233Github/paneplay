package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「重新加载该路」的位置回写契约。
 *
 * 锁的是导致「参考路重载后从头播放 / 非参考路重载后缓冲很久」的那条回归：
 * 重载必须记账原位置，并在该路 READY 后回写。
 */
class ReloadRestorePolicyTest {
    @Test
    fun targetClampsToNegativeAndDuration() {
        assertEquals(0L, ReloadRestorePolicy.targetPositionMs(-500L, 10_000L))
        assertEquals(1_000L, ReloadRestorePolicy.targetPositionMs(1_000L, 10_000L))
        // 越过片尾：夹到时长
        assertEquals(10_000L, ReloadRestorePolicy.targetPositionMs(99_000L, 10_000L))
        // 时长未知（0）时不夹上界，否则大文件 prepare 未完成期间会被夹成 0（=从头播放）
        assertEquals(99_000L, ReloadRestorePolicy.targetPositionMs(99_000L, 0L))
    }

    @Test
    fun restoreOnlyWhenReadyWithinWindow() {
        assertTrue(ReloadRestorePolicy.shouldRestore(playbackState = 4, elapsedMs = 0L))
        assertTrue(ReloadRestorePolicy.shouldRestore(playbackState = 4, elapsedMs = ReloadRestorePolicy.TIMEOUT_MS))
        // 未 READY：不能回写（此时 seekTo 会被后续 prepare 覆盖）
        assertFalse(ReloadRestorePolicy.shouldRestore(playbackState = 2, elapsedMs = 100L))
        // 超窗口：放弃回写，不能让旧轮询写进后续重建的播放器
        assertFalse(ReloadRestorePolicy.shouldRestore(playbackState = 4, elapsedMs = ReloadRestorePolicy.TIMEOUT_MS + 1))
    }
}
