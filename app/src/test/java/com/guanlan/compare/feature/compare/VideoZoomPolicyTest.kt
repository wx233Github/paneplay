package com.guanlan.compare.feature.compare

import androidx.compose.ui.geometry.Offset
import com.guanlan.compare.ui.gesture.VideoZoomPolicy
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

    /** 缩放态判据（手势分派单一真源）：放大或残留平移都算「在缩放态」。 */
    @Test
    fun isZoomedWithScaleOrResidualOffset() {
        assertFalse("未缩放且无偏移 → 不在缩放态", VideoZoomPolicy.isZoomed(1f, Offset.Zero))
        assertTrue("已放大 → 缩放态", VideoZoomPolicy.isZoomed(1.5f, Offset.Zero))
        assertTrue("有残留平移 → 也算缩放态（否则清零偏移动不了）", VideoZoomPolicy.isZoomed(1f, Offset(3f, 0f)))
        assertTrue("缩放且平移 → 缩放态", VideoZoomPolicy.isZoomed(2f, Offset(-10f, 20f)))
    }

    /**
     * 平移限位：余量必须正好是「溢出的一半」（`graphicsLayer` 以中心为原点缩放，再按父坐标平移）。
     * 双向：界内不动、越界夹回，且未放大时**任何**偏移都归零。
     */
    @Test
    fun clampsPanOffsetToHalfTheOverflow() {
        // 2x：宽 1000 → 余量 500；高 600 → 余量 300
        assertEquals(
            "界内不得改动",
            Offset(300f, -200f),
            VideoZoomPolicy.clampOffset(Offset(300f, -200f), boxWidth = 1000f, boxHeight = 600f, scale = 2f),
        )
        assertEquals(
            "越界必须夹到余量边界",
            Offset(500f, 300f),
            VideoZoomPolicy.clampOffset(Offset(9000f, 9000f), boxWidth = 1000f, boxHeight = 600f, scale = 2f),
        )
        assertEquals(
            "反方向同样夹回",
            Offset(-500f, -300f),
            VideoZoomPolicy.clampOffset(Offset(-9000f, -9000f), boxWidth = 1000f, boxHeight = 600f, scale = 2f),
        )
        assertEquals(
            "未放大：任何残留偏移都归零（捏回 1x 即居中）",
            Offset.Zero,
            VideoZoomPolicy.clampOffset(Offset(120f, 80f), boxWidth = 1000f, boxHeight = 600f, scale = 1f),
        )
        assertEquals(
            "缩小到 1x 以下也归零（不出现反方向余量）",
            Offset.Zero,
            VideoZoomPolicy.clampOffset(Offset(120f, 80f), boxWidth = 1000f, boxHeight = 600f, scale = 0.5f),
        )
    }
}
