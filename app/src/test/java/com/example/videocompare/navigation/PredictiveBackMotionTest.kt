package com.example.videocompare.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 返回预测动效契约（纯位移翻页 + 系统跟手曲线）。
 *
 * 关键回归点：
 * - 手势段离场页必须**整页滑出屏幕**（≥1 页宽）——只位移不对 SurfaceView 生效才是闪帧根源，
 *   淡出/圆角对 HDR 路（surfaceClass=SurfaceView）无效，不能作为隐藏手段；
 * - 底层视差在 progress→1 时归位为 0，落地帧不需要跳变（跳变=用户看到的闪）。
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
    fun closingPageSlidesFullyOffScreen() {
        val width = 1080f
        val density = 2.75f // 420dpi
        assertEquals(0f, PredictiveBackMotion.closingShiftPx(0f, width, density), 1e-4f)
        // 完成点 = 页宽 + 24dp 出屏余量：整页（含 SurfaceView 表面）已在屏幕外
        val end = PredictiveBackMotion.closingShiftPx(1f, width, density)
        assertTrue("离场页必须整页出屏，实际位移 $end", end > width)
        assertEquals(width + PredictiveBackMotion.OFFSCREEN_MARGIN_DP * density, end, 1e-3f)
        var previous = -1f
        for (step in 0..20) {
            val value = PredictiveBackMotion.closingShiftPx(step / 20f, width, density)
            assertTrue("滑出位移在第 $step 档回退", value >= previous)
            previous = value
        }
    }

    @Test
    fun backgroundParallaxSettlesToZeroAtEnd() {
        assertEquals(-0.03f, PredictiveBackMotion.backgroundParallaxFraction(0f), 1e-6f)
        // 提交段 progress 补到 1 → 视差恰好归位，落地帧无需跳变（防闪）
        assertEquals(0f, PredictiveBackMotion.backgroundParallaxFraction(1f), 1e-6f)
        var previous = -1f
        for (step in 0..20) {
            val value = PredictiveBackMotion.backgroundParallaxFraction(step / 20f)
            assertTrue("视差 $step 出现回退", value >= previous)
            previous = value
        }
    }

    @Test
    fun scrimHoldsDuringGestureAndFadesOnCommit() {
        assertEquals(PredictiveBackMotion.SCRIM_ALPHA, PredictiveBackMotion.backgroundScrimAlpha(0f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.backgroundScrimAlpha(1f), 1e-6f)
        assertTrue(PredictiveBackMotion.backgroundScrimAlpha(0.5f) in 0f..PredictiveBackMotion.SCRIM_ALPHA)
    }

    @Test
    fun outOfRangeAndNaNInputsAreClamped() {
        assertEquals(1f, PredictiveBackMotion.slideFraction(2f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.slideFraction(-3f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.slideFraction(Float.NaN), 1e-6f)
        // NaN 按「未提交」处理：scrim 保持恒定，不半途消失
        assertEquals(PredictiveBackMotion.SCRIM_ALPHA, PredictiveBackMotion.backgroundScrimAlpha(Float.NaN), 1e-6f)
        val width = 1080f
        assertEquals(0f, PredictiveBackMotion.closingShiftPx(Float.NaN, width, 2.75f), 1e-6f)
    }
}
