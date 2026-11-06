package com.guanlan.compare.feature.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 播放页进度条的纯逻辑门（不需要设备与 Compose）。
 *
 * 两条判据都是 R17 的核心、且都只看得到症状看不到原因：
 * **点击与拖动的区分**（规则明写「只在拖动时出预览，点击直接 seek」）与
 * **预览弹窗的坐标换算**（Popup offset 相对父布局，不减父容器原点就整体偏移）。
 */
class PlayerSeekPolicyTest {

    // ── 比例与位置 ────────────────────────────────────────────────────────────

    @Test
    fun fractionAndPositionRoundTrip() {
        assertEquals("拖到 25% = 30 秒（总长 120 秒）", 30_000L, PlayerSeekPolicy.positionForFraction(0.25f, 120_000L))
        assertEquals("比例超过 1 夹到片尾", 120_000L, PlayerSeekPolicy.positionForFraction(1.5f, 120_000L))
        assertEquals("负比例夹到 0", 0L, PlayerSeekPolicy.positionForFraction(-0.3f, 120_000L))
        assertEquals("位置 30 秒在 120 秒里是 25%", 0.25f, PlayerSeekPolicy.fractionFor(30_000L, 120_000L), 1e-6f)
        assertEquals(
            "时长未知（0）时比例为 0，不产生 NaN",
            0f,
            PlayerSeekPolicy.fractionFor(30_000L, 0L),
            1e-6f,
        )
        assertEquals("时长未知时位置恒为 0，不产生乱值", 0L, PlayerSeekPolicy.positionForFraction(0.5f, 0L))
    }

    // ── 点击 vs 拖动（R17 最关键的一条） ─────────────────────────────────────

    @Test
    fun tappingTheBarNeverShowsThePreview() {
        val session = PlayerSeekDragSession()

        // 点击进度条：只产生一次回调，值就是落点 → 位移 0
        val preview = session.onValueChanged(48_000L)

        assertFalse("点击不得弹预览图（规则：点击（无移动）直接 seek）", preview)
        assertEquals("但位置要跟着落点走", 48_000L, session.positionMs)
        assertEquals("抬手仍要提交到落点，否则「点了没反应」", 48_000L, session.finish())
    }

    @Test
    fun draggingPastTheThresholdShowsThePreviewAndKeepsItOn() {
        val session = PlayerSeekDragSession()

        session.onValueChanged(10_000L)
        assertFalse("刚起点还没构成拖动（位移 0）", session.previewActive)

        val firstDrag = session.onValueChanged(10_500L)
        assertFalse(
            "位移 500ms 未过阈值（${PlayerSeekPolicy.PREVIEW_THRESHOLD_MS}ms）仍不出预览：" +
                "阈值太小会让轻点也被判成拖动",
            firstDrag,
        )

        assertTrue("位移 1200ms 过阈值 → 出预览", session.onValueChanged(11_200L))
        assertTrue("之后持续为真（弹窗不能一帧一闪）", session.onValueChanged(20_000L))
        assertEquals("抬手提交的是最后位置", 20_000L, session.finish())
    }

    @Test
    fun finishAndCancelBothResetTheSession() {
        val session = PlayerSeekDragSession()
        session.onValueChanged(10_000L)
        session.onValueChanged(20_000L)
        assertEquals(20_000L, session.finish())

        assertNull("提交后位置清零（不残留上一次拖动）", session.positionMs)
        assertFalse("提交后预览开关清零", session.previewActive)
        assertFalse("提交后不再算「正在拖动」", session.active)

        // 取消路径：不提交，但同样清零
        session.onValueChanged(10_000L)
        session.onValueChanged(20_000L)
        session.cancel()
        assertNull("取消后位置清零", session.positionMs)
        assertFalse("取消后预览开关清零", session.previewActive)
    }

    @Test
    fun aSecondTapAfterADragStartsANewSession() {
        val session = PlayerSeekDragSession()
        session.onValueChanged(10_000L)
        session.onValueChanged(30_000L)
        session.finish()

        // 拖完再点一下：这一次是全新的点击，不得沿用上次的锚点（沿用就会立刻出预览）
        assertFalse("上一次拖动的锚点不得残留到下一次点击", session.onValueChanged(60_000L))
    }

    // ── 弹窗坐标 ─────────────────────────────────────────────────────────────

    @Test
    fun popupOffsetSubtractsTheParentOrigin() {
        val offset = PlayerSeekPolicy.previewPopupOffset(
            thumbXInWindow = 500f,
            trackTopInWindow = 800f,
            trackBottomInWindow = 820f,
            parentOriginX = 0f,
            parentOriginY = 0f,
            popupWidthPx = 200f,
            popupHeightPx = 112f,
            gapPx = 8f,
            windowWidthPx = 1000f,
        )
        assertEquals("水平居中于拇指", 400f, offset.x, 1e-3f)
        assertEquals("坐在轨道上方 gap 处", 800f - 112f - 8f, offset.y, 1e-3f)
    }

    @Test
    fun popupOffsetKeepsTheParentOriginSubtracted() {
        val base = PlayerSeekPolicy.previewPopupOffset(
            thumbXInWindow = 500f,
            trackTopInWindow = 800f,
            trackBottomInWindow = 820f,
            parentOriginX = 0f,
            parentOriginY = 0f,
            popupWidthPx = 200f,
            popupHeightPx = 112f,
            gapPx = 8f,
            windowWidthPx = 1000f,
        )
        val shifted = PlayerSeekPolicy.previewPopupOffset(
            thumbXInWindow = 500f,
            trackTopInWindow = 800f,
            trackBottomInWindow = 820f,
            // 父容器整体右下移（分屏/带 inset 的窗口）：弹窗必须跟着**反方向**抵消掉这段位移
            parentOriginX = 40f,
            parentOriginY = 100f,
            popupWidthPx = 200f,
            popupHeightPx = 112f,
            gapPx = 8f,
            windowWidthPx = 1000f,
        )
        assertEquals(
            "减去父原点 X：不减的话弹窗会随父容器整体右移（工作区那条规则的坑）",
            base.x - 40f,
            shifted.x,
            1e-3f,
        )
        assertEquals("减去父原点 Y 同理", base.y - 100f, shifted.y, 1e-3f)
    }

    @Test
    fun popupOffsetClampsIntoTheWindowAndFallsBelowWhenThereIsNoRoomAbove() {
        val leftEdge = PlayerSeekPolicy.previewPopupOffset(
            thumbXInWindow = 10f,
            trackTopInWindow = 800f,
            trackBottomInWindow = 820f,
            parentOriginX = 0f,
            parentOriginY = 0f,
            popupWidthPx = 200f,
            popupHeightPx = 112f,
            gapPx = 8f,
            windowWidthPx = 1000f,
        )
        assertEquals("贴左边缘拖动时弹窗不得出屏", 0f, leftEdge.x, 1e-3f)

        val rightEdge = PlayerSeekPolicy.previewPopupOffset(
            thumbXInWindow = 995f,
            trackTopInWindow = 800f,
            trackBottomInWindow = 820f,
            parentOriginX = 0f,
            parentOriginY = 0f,
            popupWidthPx = 200f,
            popupHeightPx = 112f,
            gapPx = 8f,
            windowWidthPx = 1000f,
        )
        assertEquals("贴右边缘同理（夹到窗口内）", 800f, rightEdge.x, 1e-3f)

        val noRoomAbove = PlayerSeekPolicy.previewPopupOffset(
            thumbXInWindow = 500f,
            trackTopInWindow = 50f,
            trackBottomInWindow = 70f,
            parentOriginX = 0f,
            parentOriginY = 0f,
            popupWidthPx = 200f,
            popupHeightPx = 112f,
            gapPx = 8f,
            windowWidthPx = 1000f,
        )
        assertEquals(
            "轨道太靠上时弹窗改放轨道**下方**（否则上半截被裁掉，什么都看不到）",
            70f + 8f,
            noRoomAbove.y,
            1e-3f,
        )
    }

    // ── 时间读数 ─────────────────────────────────────────────────────────────

    @Test
    fun timeTextShowsPositionAndTotal() {
        assertEquals("12:34 / 1:02:03", "12:34 / 1:02:03", PlayerSeekPolicy.timeText(754_000L, 3_723_000L))
        assertEquals("不足一分钟补零：0:09", "0:09 / 0:30", PlayerSeekPolicy.timeText(9_000L, 30_000L))
    }

    @Test
    fun timeTextDoesNotInventATotalWhenDurationIsUnknown() {
        assertEquals(
            "片长读不出（0）时只给当前位置 —— 编一个 0:00 会让用户以为片子只有几秒",
            "5:00",
            PlayerSeekPolicy.timeText(300_000L, 0L),
        )
        assertEquals("连当前位置都读不出时退到 0:00", "0:00", PlayerSeekPolicy.timeText(-1L, 0L))
    }

    @Test
    fun remainingTextCountsDownFromTheTotal() {
        assertEquals("-1:02:03", PlayerSeekPolicy.remainingText(0L, 3_723_000L))
        assertEquals(
            "进度回写会短暂越过片长，剩余不得变成负数",
            "-0:00",
            PlayerSeekPolicy.remainingText(3_800_000L, 3_723_000L),
        )
    }

    @Test
    fun remainingTextIsNullWhenTheDurationIsStillUnknown() {
        assertNull(
            "没有总长就算不出剩余；编一个 -0:00 是假读数，调用方应退回当前位置",
            PlayerSeekPolicy.remainingText(300_000L, 0L),
        )
    }
}
