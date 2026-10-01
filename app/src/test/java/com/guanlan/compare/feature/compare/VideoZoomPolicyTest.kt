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
     * 谁消费位移（决定捏合会不会被外层整页滚动抢走）。双向：三态各断言一条，
     * 只测「两指=true」时「恒 true」也会绿。
     */
    @Test
    fun consumesGestureOnlyWhenPinchingOrAlreadyZoomed() {
        assertFalse(
            "未放大且单指 → 必须让给页面滚动（否则整页滚不动）",
            VideoZoomPolicy.shouldConsumeGesture(pressedPointers = 1, scale = 1f),
        )
        assertTrue(
            "两指在手 → 必须抢占（真机「双指缩放触发不了」的根因就是这里让出去了）",
            VideoZoomPolicy.shouldConsumeGesture(pressedPointers = 2, scale = 1f),
        )
        assertTrue(
            "已放大时单指 → 消费（平移画面而不是滚页面）",
            VideoZoomPolicy.shouldConsumeGesture(pressedPointers = 1, scale = 2f),
        )
    }
}
