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
    fun scrimFadesOutAtEnd() {
        assertEquals(0.35f, PredictiveBackMotion.backgroundScrimAlpha(0f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.backgroundScrimAlpha(1f), 1e-6f)
        assertTrue(PredictiveBackMotion.backgroundScrimAlpha(0.5f) in 0.05f..0.3f)
    }

    @Test
    fun backgroundParallaxSettlesToZeroAtEnd() {
        // 起始左偏 6% 页宽，结束时正好回到原位（归零=无残留位移）
        assertEquals(-0.06f, PredictiveBackMotion.backgroundParallaxFraction(0f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.backgroundParallaxFraction(1f), 1e-6f)
        // 单调回正，不出现反向过冲
        var previous = -1f
        for (step in 0..20) {
            val value = PredictiveBackMotion.backgroundParallaxFraction(step / 20f)
            assertTrue("视差 $step 出现回退", value >= previous)
            previous = value
        }
    }

    @Test
    fun cornerRadiusTracksSlideFraction() {
        assertEquals(0f, PredictiveBackMotion.foregroundCornerRadiusDp(0f), 1e-6f)
        assertEquals(
            PredictiveBackMotion.CORNER_RADIUS_DP,
            PredictiveBackMotion.foregroundCornerRadiusDp(1f), 1e-6f,
        )
        // 手势前 20% 就长到全值：0.2 进度即满圆角，拖动一出手就明显
        assertEquals(
            PredictiveBackMotion.CORNER_RADIUS_DP,
            PredictiveBackMotion.foregroundCornerRadiusDp(0.2f), 1e-6f,
        )
        assertEquals(
            PredictiveBackMotion.CORNER_RADIUS_DP * 0.5f,
            PredictiveBackMotion.foregroundCornerRadiusDp(0.1f), 1e-4f,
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
