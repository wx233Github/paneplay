package com.example.videocompare.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 返回预测动效契约。
 *
 * ⚠ 2026-09-15 用户定案改了手势段形态：**不再缩放**，改为顶层右移 25% 屏宽 +
 * 底层反向左移 8% 屏宽的**相对平移**，且位移走线性（不再用系统的前快后缓曲线——
 * 大位移下会读成「先猛冲再拖住」）。提交段（450ms 飞出 + 前 20% 淡出）保持不变。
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

    @Test
    fun gesturePhaseTranslatesBothLayersRelatively() {
        val width = 1080f
        val density = 2.75f // 420dpi
        // 顶层右移 25% 屏宽（仍在屏内，松手后才飞出）
        assertEquals(0f, PredictiveBackMotion.foregroundShiftPx(0f, width, density), 1e-3f)
        assertEquals(width * 0.25f, PredictiveBackMotion.foregroundShiftPx(1f, width, density), 1e-3f)
        // 线性：半程 = 一半位移（不是系统曲线那条「先猛冲再拖住」）
        assertEquals(
            width * 0.125f,
            PredictiveBackMotion.foregroundShiftPx(0.5f, width, density),
            1e-3f,
        )
        assertTrue("顶层位移不得超出屏宽", PredictiveBackMotion.foregroundShiftPx(1f, width, density) < width)
    }

    @Test
    fun backgroundLayerMovesOppositeDirection() {
        val width = 1080f
        assertEquals(0f, PredictiveBackMotion.backgroundShiftPx(0f, width), 1e-3f)
        // 底层左移 8%（负值），与顶层右移构成相对平移
        assertEquals(-width * 0.08f, PredictiveBackMotion.backgroundShiftPx(1f, width), 1e-3f)
        assertEquals(-width * 0.04f, PredictiveBackMotion.backgroundShiftPx(0.5f, width), 1e-3f)
        // 方向相反：同一进度下顶层为正、底层为负
        assertTrue(PredictiveBackMotion.foregroundShiftPx(0.5f, width, 2.75f) > 0f)
        assertTrue(PredictiveBackMotion.backgroundShiftPx(0.5f, width) < 0f)
    }

    @Test
    fun flingPhaseFliesOutAndFadesFast() {
        val width = 1080f
        val density = 2.75f
        // 飞出目标 = 整页宽 + 96dp：完全离屏
        assertTrue(PredictiveBackMotion.flingTargetPx(width, density) > width)
        // alpha 前 20% 清零（AOSP 1−lp·5）
        assertEquals(1f, PredictiveBackMotion.closingAlpha(0f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.closingAlpha(0.2f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.closingAlpha(1f), 1e-6f)
        assertTrue(PredictiveBackMotion.closingAlpha(0.1f) in 0.4f..0.6f)
        // scrim 提交段随 fling 淡出
        assertEquals(PredictiveBackMotion.SCRIM_ALPHA, PredictiveBackMotion.backgroundScrimAlpha(0f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.backgroundScrimAlpha(1f), 1e-6f)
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
        var prevBg = Float.POSITIVE_INFINITY
        for (step in 0..20) {
            val p = step / 20f
            val fg = PredictiveBackMotion.foregroundShiftPx(p, width, 2.75f)
            val bg = PredictiveBackMotion.backgroundShiftPx(p, width)
            assertTrue("顶层位移在 $p 回退", fg >= prevFg)
            assertTrue("底层位移在 $p 回退（应越来越左）", bg <= prevBg)
            prevFg = fg
            prevBg = bg
        }
    }

    @Test
    fun outOfRangeProgressIsClampedForShifts() {
        val width = 1080f
        assertEquals(width * 0.25f, PredictiveBackMotion.foregroundShiftPx(9f, width, 2.75f), 1e-3f)
        assertEquals(0f, PredictiveBackMotion.foregroundShiftPx(-9f, width, 2.75f), 1e-3f)
        assertEquals(0f, PredictiveBackMotion.foregroundShiftPx(Float.NaN, width, 2.75f), 1e-3f)
        assertEquals(-width * 0.08f, PredictiveBackMotion.backgroundShiftPx(9f, width), 1e-3f)
        assertEquals(0f, PredictiveBackMotion.backgroundShiftPx(Float.NaN, width), 1e-3f)
    }

    @Test
    fun outOfRangeAndNaNInputsAreClamped() {
        assertEquals(1f, PredictiveBackMotion.slideFraction(2f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.slideFraction(-3f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.slideFraction(Float.NaN), 1e-6f)
        // NaN 按 fling=0 处理：页面完全可见、scrim 恒定（不半途消失）
        assertEquals(1f, PredictiveBackMotion.closingAlpha(Float.NaN), 1e-6f)
        assertEquals(PredictiveBackMotion.SCRIM_ALPHA, PredictiveBackMotion.backgroundScrimAlpha(Float.NaN), 1e-6f)
    }
}
