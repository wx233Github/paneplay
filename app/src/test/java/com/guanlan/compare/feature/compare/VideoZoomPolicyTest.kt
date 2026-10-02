package com.guanlan.compare.feature.compare

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoZoomPolicyTest {
    @Test
    fun clampsScaleToSupportedRange() {
        assertEquals(1f, VideoZoomPolicy.clampScale(0.4f), 0.001f)
        assertEquals(4f, VideoZoomPolicy.clampScale(6f), 0.001f)
        assertEquals(2f, VideoZoomPolicy.clampScale(2f), 0.001f)
    }

    /**
     * 谁消费位移（决定捏合会不会被外层整页滚动抢走、未放大时整页还能不能滚、放大后能不能平移）。
     * 双向：三态各断言一条，只测「两指 = true」时「恒 true」也会绿。
     */
    @Test
    fun consumesGestureWithTwoFingersOrWhenZoomed() {
        assertFalse(
            "单指未放大 → 必须让给页面滚动（真机『只能从屏幕边缘滑动』就是判坏了这一态）",
            VideoZoomPolicy.shouldConsumeGesture(pressedPointers = 1, scale = 1f),
        )
        assertTrue(
            "单指已放大 → 必须平移画面（2026-10-02 报障：放大后单指仍滚页面，看不到局部）",
            VideoZoomPolicy.shouldConsumeGesture(pressedPointers = 1, scale = 2f),
        )
        assertTrue(
            "两指在手 → 必须抢占（真机「双指缩放触发不了」的根因就是这里让出去了）",
            VideoZoomPolicy.shouldConsumeGesture(pressedPointers = 2, scale = 1f),
        )
        assertTrue(
            "三指（快速捏合中的抖动）→ 同样消费",
            VideoZoomPolicy.shouldConsumeGesture(pressedPointers = 3, scale = 1f),
        )
    }
}
