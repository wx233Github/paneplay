package com.example.videocompare.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翻页动效参数契约：端点必须落在语义值上，中间段必须单调推进。
 * 回归表现=手势拖一半页面才走一点点（线性观感）或松手后底层页没回正。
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
    fun backgroundSettlesToIdentityAtEnd() {
        assertEquals(0.9f, PredictiveBackMotion.backgroundScale(0f), 1e-6f)
        assertEquals(1f, PredictiveBackMotion.backgroundScale(1f), 1e-6f)
        assertEquals(0.75f, PredictiveBackMotion.backgroundAlpha(0f), 1e-6f)
        assertEquals(1f, PredictiveBackMotion.backgroundAlpha(1f), 1e-6f)
        // 结束时视差必须归零，否则底层页留在一半位置
        assertEquals(0f, PredictiveBackMotion.backgroundParallaxPx(1f, 1080f), 1e-3f)
    }

    @Test
    fun outOfRangeAndNaNInputsAreClamped() {
        assertEquals(1f, PredictiveBackMotion.slideFraction(2f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.slideFraction(-3f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.slideFraction(Float.NaN), 1e-6f)
    }

    @Test
    fun edgeShadowPeaksMidGestureAndVanishesAtEnds() {
        assertEquals(0f, PredictiveBackMotion.edgeShadowAlpha(0f), 1e-3f)
        assertEquals(0f, PredictiveBackMotion.edgeShadowAlpha(1f), 1e-3f)
        assertTrue(PredictiveBackMotion.edgeShadowAlpha(0.5f) > 0f)
    }
}
