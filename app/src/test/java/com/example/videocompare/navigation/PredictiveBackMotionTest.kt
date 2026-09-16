package com.example.videocompare.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 返回预测动效契约。
 *
 * ⚠ 2026-09-15 用户定案改出手势段形态：**不缩放、两层同向推进一整屏宽、位移线性**。
 * 顶层 `x = W·p`、底层 `x = W·(p−1)`——速度相同、首尾相接，跟手到底时顶层刚好完全
 * 出屏、底层刚好完全占满。提交段只是把 progress 补到 1（不再多飞 96dp、不再淡出，
 * 否则「刚好」不成立）。
 *
 * 本文件是这次改动的**反向门**：若有人把缩放或曲线加回来，这里立刻红。
 */
class PredictiveBackMotionTest {

    @Test
    fun slideMatchesSystemBackGestureCurve() {
        assertEquals(0f, PredictiveBackMotion.slideFraction(0f), 1e-6f)
        assertEquals(1f, PredictiveBackMotion.slideFraction(1f), 1e-6f)
        // 系统曲线 (0.1,0.1,0,1)：progress=0.5 时输出 ≈0.895（前段非常快、后段缓）
        assertEquals(0.895f, PredictiveBackMotion.slideFraction(0.5f), 0.02f)
        var previous = -1f
        for (step in 0..20) {
            val value = PredictiveBackMotion.slideFraction(step / 20f)
            assertTrue("进度 $step 出现回退", value >= previous)
            previous = value
        }
    }

    @Test
    fun gesturePhaseDoesNotScale() {
        // 用户定案：返回动画不再缩放——整段手势进程里缩放恒为 1
        for (step in 0..20) {
            assertEquals("progress=${step / 20f} 时不应有任何缩放", 1f, PredictiveBackMotion.foregroundScale(step / 20f), 1e-6f)
        }
    }

    /**
     * 推进模型的核心几何：**顶层与底层速度相同、首尾相接**。
     *
     * 顶层 `x = W·p`，底层 `x = W·(p−1)`。两者右缘始终相差一个屏宽 ——
     * 所以跟手全程都不会出现空隙（不会露出下面什么都没有的背景色），
     * 且 p=1 时顶层正好整屏出屏、底层正好整屏占满。
     */
    @Test
    fun bothLayersAdvanceTogetherAndTileExactly() {
        val width = 1080f
        for (step in 0..20) {
            val p = step / 20f
            val fg = PredictiveBackMotion.foregroundShiftPx(p, width)
            val bg = PredictiveBackMotion.backgroundShiftPx(p, width)
            assertEquals("顶层位移 = W·p", width * p, fg, 1e-3f)
            assertEquals("底层位移 = W·(p−1)", width * (p - 1f), bg, 1e-3f)
            // 两层右缘相差恰好一个屏宽 → 永远首尾相接、无空隙
            assertEquals("两层右缘必须相差一个屏宽", width, (fg + width) - (bg + width), 1e-3f)
            // 同向（都向右）
            if (p > 0f) assertTrue("底层也必须是向右推进（不是反向）", bg > width * (p - 1f) - 1f)
        }
    }

    @Test
    fun atGestureEndTopIsGoneAndBottomFillsScreen() {
        val width = 1080f
        // 跟手到底：顶层左缘 = 屏宽（正好完全出屏）
        assertEquals(width, PredictiveBackMotion.foregroundShiftPx(1f, width), 1e-3f)
        // 跟手到底：底层位移 = 0（正好与屏幕重合、完全占满）
        assertEquals(0f, PredictiveBackMotion.backgroundShiftPx(1f, width), 1e-3f)
        // 手势起点：顶层在原位，底层完全在屏外左侧
        assertEquals(0f, PredictiveBackMotion.foregroundShiftPx(0f, width), 1e-3f)
        assertEquals(-width, PredictiveBackMotion.backgroundShiftPx(0f, width), 1e-3f)
    }

    @Test
    fun linearNotCurved() {
        val width = 1080f
        // 半程位移必须正好是一半（线性）。系统曲线 (0.1,0.1,0,1) 会给出 0.895·W ≈ 966px。
        assertEquals("跟手必须是线性的", width * 0.5f, PredictiveBackMotion.foregroundShiftPx(0.5f, width), 1e-3f)
        assertEquals(width * 0.25f, PredictiveBackMotion.foregroundShiftPx(0.25f, width), 1e-3f)
        assertTrue(
            "位移不得走系统曲线（那会读成先猛冲再拖住）",
            kotlin.math.abs(PredictiveBackMotion.foregroundShiftPx(0.5f, width) - width * 0.5f) < 1f,
        )
    }

    @Test
    fun flingTargetEqualsOneFullScreen() {
        val width = 1080f
        // 提交段终点 = 整屏宽，与 progress=1 的位移**相等**（不多飞 96dp）
        assertEquals(width, PredictiveBackMotion.flingTargetPx(width), 1e-3f)
        assertEquals(
            "提交段终点必须等于跟手到底的位移（多飞会破坏「刚好」）",
            PredictiveBackMotion.foregroundShiftPx(1f, width),
            PredictiveBackMotion.flingTargetPx(width),
            1e-3f,
        )
    }

    @Test
    fun cornerRadiusIsFullValueDuringGesture() {
        // AOSP：手势一开始圆角即满值（不随进度渐长），静止无圆角
        assertEquals(0f, PredictiveBackMotion.foregroundCornerRadiusDp(0f), 1e-6f)
        assertEquals(
            PredictiveBackMotion.CORNER_RADIUS_DP,
            PredictiveBackMotion.foregroundCornerRadiusDp(0.05f), 1e-6f,
        )
        assertEquals(
            48f,
            PredictiveBackMotion.foregroundCornerRadiusDp(0.5f, maxRadiusDp = 48f), 1e-6f,
        )
    }

    @Test
    fun bothShiftsAreMonotonic() {
        val width = 1080f
        var prevFg = Float.NEGATIVE_INFINITY
        var prevBg = Float.NEGATIVE_INFINITY
        for (step in 0..20) {
            val p = step / 20f
            val fg = PredictiveBackMotion.foregroundShiftPx(p, width)
            val bg = PredictiveBackMotion.backgroundShiftPx(p, width)
            assertTrue("顶层位移在 $p 回退", fg >= prevFg)
            assertTrue("底层位移在 $p 回退（应越来越靠右）", bg >= prevBg)
            prevFg = fg
            prevBg = bg
        }
    }

    @Test
    fun outOfRangeProgressIsClampedForShifts() {
        val width = 1080f
        assertEquals(width, PredictiveBackMotion.foregroundShiftPx(9f, width), 1e-3f)
        assertEquals(0f, PredictiveBackMotion.foregroundShiftPx(-9f, width), 1e-3f)
        assertEquals(0f, PredictiveBackMotion.foregroundShiftPx(Float.NaN, width), 1e-3f)
        assertEquals(0f, PredictiveBackMotion.backgroundShiftPx(9f, width), 1e-3f)
        assertEquals(-width, PredictiveBackMotion.backgroundShiftPx(Float.NaN, width), 1e-3f)
    }

    @Test
    fun outOfRangeAndNaNInputsAreClamped() {
        assertEquals(1f, PredictiveBackMotion.slideFraction(2f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.slideFraction(-3f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.slideFraction(Float.NaN), 1e-6f)
        // NaN 按 fling=0 处理：scrim 恒定（不半途消失）
        assertEquals(PredictiveBackMotion.SCRIM_ALPHA, PredictiveBackMotion.backgroundScrimAlpha(Float.NaN), 1e-6f)
    }
}
