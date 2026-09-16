package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 起播位置门：`setMediaItem(item, pos)` 传下去的那个值。
 *
 * 用户报「回到上次播放为什么视频要先从开头去跳转」——`setMediaItem(uri)` 起点恒为 0，
 * 只能在 prepare 后 `seekTo` 补，观感就是先从头再跳。门锁住「prepare 前就把位置算对」。
 */
class StartPositionPolicyTest {

    @Test
    fun nonDetachedUsesLogicalPlusOffset() {
        // 参考路（偏移 0）：起播位置 = 逻辑位
        assertEquals(58_000L, StartPositionPolicy.resolve(logicalPos = 58_000L, offsetMs = 0L, detachedPosMs = null))
        // 有偏移的路：逻辑位 + 该路偏移
        assertEquals(60_500L, StartPositionPolicy.resolve(logicalPos = 58_000L, offsetMs = 2_500L, detachedPosMs = null))
        // 负偏移
        assertEquals(55_000L, StartPositionPolicy.resolve(logicalPos = 58_000L, offsetMs = -3_000L, detachedPosMs = null))
    }

    @Test
    fun detachedUsesItsOwnPositionIgnoringLogicalAndOffset() {
        assertEquals(
            12_345L,
            StartPositionPolicy.resolve(logicalPos = 58_000L, offsetMs = 9_999L, detachedPosMs = 12_345L),
        )
    }

    @Test
    fun neverNegative() {
        // 负偏移大于逻辑位时不能给出负位置（seekTo 负值在 media3 会被夹到 0，但别依赖它）
        assertEquals(0L, StartPositionPolicy.resolve(logicalPos = 1_000L, offsetMs = -5_000L, detachedPosMs = null))
        assertEquals(0L, StartPositionPolicy.resolve(logicalPos = 0L, offsetMs = 0L, detachedPosMs = -1L))
    }

    @Test
    fun zeroLogicalPositionStaysZero() {
        // 全新会话（逻辑位 0）不得被偏移抬走：恢复链未介入时各路都从 0 起
        assertEquals(0L, StartPositionPolicy.resolve(logicalPos = 0L, offsetMs = 0L, detachedPosMs = null))
    }
}
