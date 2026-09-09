package com.example.videocompare.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翻页动效参数契约：变换只落在离场的当前页上，父页保持静止（系统预测返回的层次）。
 * 回归表现＝拖一半页面才走一点点（线性跟手），或父页跟着被缩放（观感不对）。
 */
class PredictiveBackMotionTest {

    @Test
    fun slideIsNonLinearAndHitsBothEnds() {
        assertEquals(0f, PredictiveBackMotion.slideFraction(0f), 1e-6f)
        assertEquals(1f, PredictiveBackMotion.slideFraction(1f), 1e-6f)
        // ease-out：半程必须已走出 >50%，否则就是被投诉的线性跟手
        assertTrue(PredictiveBackMotion.slideFraction(0.5f) > 0.5f)
    }

    @Test
    fun slideIsMonotonic() {
        var previous = -1f
        for (step in 0..20) {
            val value = PredictiveBackMotion.slideFraction(step / 20f)
            assertTrue("进度 $step 出现回退", value >= previous)
            previous = value
        }
    }

    @Test
    fun leavingPageCarriesAllTheTransform() {
        // 滑出：结束时整页离屏
        assertEquals(0f, PredictiveBackMotion.foregroundSlidePx(0f, 1080f), 1e-3f)
        assertEquals(1080f, PredictiveBackMotion.foregroundSlidePx(1f, 1080f), 1e-3f)
        // 圆角与阴影随进度长出，静止时为 0（不污染正常渲染路径）
        assertEquals(0f, PredictiveBackMotion.foregroundCornerRadiusDp(0f), 1e-6f)
        assertEquals(PredictiveBackMotion.CORNER_RADIUS_DP,
            PredictiveBackMotion.foregroundCornerRadiusDp(1f), 1e-3f)
        assertEquals(0f, PredictiveBackMotion.foregroundShadowDp(0f), 1e-6f)
        assertTrue(PredictiveBackMotion.foregroundShadowDp(1f) > 0f)
        // 离场页只轻缩小，不能缩成一团
        assertEquals(1f, PredictiveBackMotion.foregroundScale(0f), 1e-6f)
        assertTrue(PredictiveBackMotion.foregroundScale(1f) in 0.9f..0.98f)
    }

    @Test
    fun backgroundSettlesToIdentityAtEnd() {
        assertEquals(0.9f, PredictiveBackMotion.backgroundScale(0f), 1e-6f)
        assertEquals(1f, PredictiveBackMotion.backgroundScale(1f), 1e-6f)
        assertEquals(0.75f, PredictiveBackMotion.backgroundAlpha(0f), 1e-6f)
        assertEquals(1f, PredictiveBackMotion.backgroundAlpha(1f), 1e-6f)
    }

    @Test
    fun cornerRadiusTracksSlideFraction() {
        assertEquals(0f, PredictiveBackMotion.foregroundCornerRadiusDp(0f), 1e-6f)
        assertEquals(
            PredictiveBackMotion.CORNER_RADIUS_DP,
            PredictiveBackMotion.foregroundCornerRadiusDp(1f), 1e-6f,
        )
        // 手势前半程就长到全值：0.5 进度时必须已满圆角，拖动早段就要明显
        assertEquals(
            PredictiveBackMotion.CORNER_RADIUS_DP,
            PredictiveBackMotion.foregroundCornerRadiusDp(0.5f), 1e-6f,
        )
        assertEquals(
            PredictiveBackMotion.CORNER_RADIUS_DP * 0.5f,
            PredictiveBackMotion.foregroundCornerRadiusDp(0.25f), 1e-4f,
        )
    }

    @Test
    fun outOfRangeAndNaNInputsAreClamped() {
        assertEquals(1f, PredictiveBackMotion.slideFraction(2f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.slideFraction(-3f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.slideFraction(Float.NaN), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.foregroundCornerRadiusDp(Float.NaN), 1e-6f)
    }
}
