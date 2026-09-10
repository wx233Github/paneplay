package com.example.videocompare.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 返回预测动效契约（数值对齐 AOSP Shell 跨 Activity 预测返回）：
 * 手势段=缩到 0.9+右移 ~5% 屏宽（不离屏）；提交段=450ms 飞出 96dp+alpha 前 20% 清零。
 * 回归表现＝手势段页面滑出 85% 屏宽（底层整页露出），或提交段没有先淡出就换页。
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
    fun gesturePhaseKeepsPageOnScreen() {
        val width = 1080f
        val density = 2.75f // 420dpi
        // 缩放端点：1 → 0.9（AOSP MAX_SCALE）
        assertEquals(1f, PredictiveBackMotion.foregroundScale(0f), 1e-6f)
        assertEquals(0.9f, PredictiveBackMotion.foregroundScale(1f), 1e-6f)
        // 手势段右移 ≈ (1-0.9)/2×1080 − 8dp×2.75 = 54 − 22 = 32px：远小于页宽（不离屏）
        val shift = PredictiveBackMotion.foregroundShiftPx(1f, width, density)
        assertTrue("手势段位移应远小于页宽，实际 $shift", shift in 0f..width * 0.2f)
        assertEquals(0f, PredictiveBackMotion.foregroundShiftPx(0f, width, density), 1e-4f)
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
    fun backgroundParallaxSettlesToZeroAtEnd() {
        assertEquals(-0.03f, PredictiveBackMotion.backgroundParallaxFraction(0f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.backgroundParallaxFraction(1f), 1e-6f)
        var previous = -1f
        for (step in 0..20) {
            val value = PredictiveBackMotion.backgroundParallaxFraction(step / 20f)
            assertTrue("视差 $step 出现回退", value >= previous)
            previous = value
        }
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
