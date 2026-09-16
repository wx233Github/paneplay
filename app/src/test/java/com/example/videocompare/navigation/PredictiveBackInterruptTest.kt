package com.example.videocompare.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 打断动画门：新手势从**页面当前的实际位移**续上，不回到 identity。
 *
 * 用户报「连续快滑返回还是会循环」「从设置页返回到项目页界面会变暗，滑动一下又恢复」。
 * 根因是「已提交」标志只在 onDone 里清、而 onDone 在被取消时不执行 → 一旦被取消就永久为真
 * → 此后 progress 卡在半路（半路 = scrim 的 alpha 不为 0 = 变暗）。
 * 解法是打断动画：被取消的那发本来就不需要任何人去撤销。
 */
class PredictiveBackInterruptTest {

    @Test
    fun staticPageStartsFromZeroSoGestureIsUnchanged() {
        // 静止态（最常见）：起点 0，映射退化为恒等 —— 常规手势手感必须不变
        val start = PredictiveBackMotion.interruptStart(0f, 0f)
        assertEquals(0f, start, 1e-6f)
        for (raw in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            assertEquals("静止态下 $raw 应原样透传", raw, PredictiveBackMotion.applyGestureProgress(start, raw), 1e-6f)
        }
    }

    @Test
    fun interruptedCommitContinuesFromCurrentPositionNotIdentity() {
        // 提交段被中断：位移已推到整屏（progress=1 是完整行程），起点必须≈1 而不是 0
        val start = PredictiveBackMotion.interruptStart(1f, 0f)
        assertEquals(1f, start, 1e-6f)
        // 已飞走的页面不会被新手指拽回
        assertEquals(1f, PredictiveBackMotion.applyGestureProgress(start, 0f), 1e-6f)
    }

    @Test
    fun interruptStartCountsFlingCompletion() {
        // progress 停在 0.3、fling 补到 1 → 实际位移已是整屏，起点必须是 1
        val start = PredictiveBackMotion.interruptStart(0.3f, 1f)
        assertEquals("fling 补完量必须计入起点", 1f, start, 1e-6f)
    }

    @Test
    fun midFlightInterruptStartsExactlyWherePageIs() {
        // progress 0.4、fling 0.5 → 合成位移 0.4 + 0.5×0.6 = 0.7
        val start = PredictiveBackMotion.interruptStart(0.4f, 0.5f)
        assertEquals(0.7f, start, 1e-5f)
        // 续上的行程：手指滑完剩下的 30% 即到终态
        assertEquals(0.7f, PredictiveBackMotion.applyGestureProgress(start, 0f), 1e-5f)
        assertEquals(1f, PredictiveBackMotion.applyGestureProgress(start, 1f), 1e-5f)
    }

    @Test
    fun mappingIsMonotonicAndClamped() {
        val start = 0.6f
        var prev = -1f
        for (i in 0..20) {
            val v = PredictiveBackMotion.applyGestureProgress(start, i / 20f)
            assertTrue("必须单调递增：$v <= $prev", v > prev)
            prev = v
        }
        // 越界与 NaN 都被夹住
        assertEquals(1f, PredictiveBackMotion.applyGestureProgress(start, 5f), 1e-6f)
        assertEquals(start, PredictiveBackMotion.applyGestureProgress(start, -5f), 1e-6f)
        assertEquals(start, PredictiveBackMotion.applyGestureProgress(start, Float.NaN), 1e-6f)
    }
}
