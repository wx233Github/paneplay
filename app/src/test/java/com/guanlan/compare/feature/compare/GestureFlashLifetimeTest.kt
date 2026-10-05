package com.guanlan.compare.feature.compare

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 手势提示生命周期：**手势中常显、松手后延时收**。
 *
 * 门的意义：真机报障「上滑亮度持续久一点，提示一直不消失」。原实现用「每帧重开计时」
 * 近似「常显」，手指按住不动就不再刷新，计时反倒在手指还按着时先到。
 * 直接测生产类（不是测试里复制一份模式），锁住三个时刻：
 *  · 手势中 —— 无论过多久都不回收
 *  · 抬手后 —— 在 sustainedMs 之后回收，而不是立刻或无限延后
 *  · 一次性提示 —— 在 transientMs 之后回收
 *
 * 时间源由构造参数 `clock` 注入：下面的 `now` 就是假时钟，判据与线上完全同一条代码路径
 * （线上注入的是 `SystemClock.elapsedRealtime`，见 `LocalGestureFlashClock`）。
 */
class GestureFlashLifetimeTest {
    private val sustained = 1_500L
    private val transient = 700L

    @Test
    fun staysWhileGestureInProgress() {
        var now = 0L
        val f = GestureFlashLifetime(sustained, transient, clock = { now })
        f.showDuringGesture("亮度 62%")
        // 手指按住 10 秒不动（没有任何新的 onDrag 回调）
        now = 10_000L
        assertFalse("手势进行中不应回收", f.tick())
        assertEquals("亮度 62%", f.text)
    }

    @Test
    fun gestureUpdatesTextWithoutStartingTimer() {
        val f = GestureFlashLifetime(sustained, transient)
        f.showDuringGesture("音量 10%")
        f.showDuringGesture("音量 80%")
        assertEquals("音量 80%", f.text)
        assertNull("手势中不应有截止时间", f.deadlineMs)
    }

    @Test
    fun releasesAfterGestureEnds() {
        var now = 1_000L
        val f = GestureFlashLifetime(sustained, transient, clock = { now })
        f.showDuringGesture("亮度 62%")
        f.endGesture()
        now = 2_000L // 1000+1500=2500
        assertFalse("还没到点", f.tick())
        now = 2_500L
        assertTrue("到点应回收", f.tick())
        assertNull(f.text)
    }

    @Test
    fun sustainedLongerThanTransient() {
        var now = 0L
        val f = GestureFlashLifetime(sustained, transient, clock = { now })
        f.showOnce("+10s")
        now = 700L - 1
        assertFalse("一次性提示不应等到 1.5s", f.tick())
        now = 700L
        assertTrue(f.tick())
    }

    /** 手势期间没显示过任何东西就抬手：不该凭空造出一条提示。 */
    @Test
    fun endWithoutShowDoesNothing() {
        var now = 0L
        val f = GestureFlashLifetime(sustained, transient, clock = { now })
        f.endGesture()
        now = 9_999L
        assertFalse(f.tick())
        assertNull(f.text)
    }

    /** 手势中 → 抬手 → 又立刻按下（连续两次操作）：第二次仍应常显，不被上一次的 deadline 带走。 */
    @Test
    fun newGestureClearsPreviousDeadline() {
        var now = 0L
        val f = GestureFlashLifetime(sustained, transient, clock = { now })
        f.showDuringGesture("音量 30%")
        f.endGesture()
        f.showDuringGesture("音量 31%")
        now = 5_000L
        assertFalse("新一次手势开始后不应沿用上次的截止时间", f.tick())
    }

    @Test
    fun remainingDelayIsZeroOncePastDeadline() {
        var now = 0L
        val f = GestureFlashLifetime(sustained, transient, clock = { now })
        f.showOnce("▸▸")
        assertEquals(700L, f.remainingDelayMs())
        now = 500L
        assertEquals(200L, f.remainingDelayMs())
        now = 5_000L
        assertEquals(0L, f.remainingDelayMs())
    }
}
