package com.paneplay.playback

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 位置回写间隔的唯一判据。
 *
 * 这三条不是为了「算出 50 / 250」——那看一眼源码就知道；它锁的是**谁有权改这个频率**：
 * 只有这三项 UI 状态能让循环降频，设置页不再通过全局单例从旁门改它。
 */
class PositionPollPolicyTest {
    @Test
    fun activeWhenNothingCoversTheScreen() {
        assertEquals(50L, PositionPollPolicy.intervalMs(controlDrawerOpen = false, predictiveFlipOn = false, settingsOpen = false))
    }

    @Test
    fun throttledByAnyOverlay() {
        assertEquals(250L, PositionPollPolicy.intervalMs(controlDrawerOpen = true, predictiveFlipOn = false, settingsOpen = false))
        assertEquals(250L, PositionPollPolicy.intervalMs(controlDrawerOpen = false, predictiveFlipOn = true, settingsOpen = false))
        assertEquals(250L, PositionPollPolicy.intervalMs(controlDrawerOpen = false, predictiveFlipOn = false, settingsOpen = true))
    }

    @Test
    fun twoFramesOfActivePollingAreStillFarBelowOneSecond() {
        // 守住「50ms 是常态」这个量级：若有人把常态改成 250ms，tile 时间会肉眼可见地跳
        assertEquals(1_000L / PositionPollPolicy.ACTIVE_MS, 20L)
        assertEquals(250L, PositionPollPolicy.THROTTLED_MS)
    }
}
