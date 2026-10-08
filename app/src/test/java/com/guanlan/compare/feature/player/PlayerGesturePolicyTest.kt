package com.guanlan.compare.feature.player

import com.guanlan.compare.playback.GestureSettings
import com.guanlan.compare.playback.GestureZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 播放页手势的纯逻辑门（不需要设备与 Compose）。
 *
 * 手势是「看不清的 bug」高发区：每一项都能编译、都能跑，错的是**边界与优先级**。
 * 每条断言对应一个真机上难复现的坑，message 里写明它挡的是哪一类。
 */
class PlayerGesturePolicyTest {

    private val allOn = GestureSettings(
        brightnessEnabled = true,
        volumeEnabled = true,
        seekEnabled = true,
        pinchZoomEnabled = true,
        doubleTapSeekEnabled = true,
        doubleTapPlayEnabled = true,
    )

    @Test
    fun verticalSideIsDecidedByTheGestureStartX() {
        assertEquals(
            "左半屏是亮度（用户口径「竖滑左亮度右音量」）",
            PlayerGestureSide.BRIGHTNESS,
            PlayerGesturePolicy.verticalSide(startX = 10f, width = 100f),
        )
        assertEquals("正中间偏左仍是亮度", PlayerGestureSide.BRIGHTNESS, PlayerGesturePolicy.verticalSide(50f, 100f))
        assertEquals("右半屏是音量", PlayerGestureSide.VOLUME, PlayerGesturePolicy.verticalSide(51f, 100f))
        assertEquals("极右是音量", PlayerGestureSide.VOLUME, PlayerGesturePolicy.verticalSide(100f, 100f))
        assertEquals(
            "宽度为 0（还没测量完）时按亮度兜底，不得崩、也不得除以 0",
            PlayerGestureSide.BRIGHTNESS,
            PlayerGesturePolicy.verticalSide(10f, 0f),
        )
    }

    @Test
    fun brightnessAccumulatesFromTheStartValueAndNeverReachesZero() {
        assertEquals(
            "从起始值加累计比例：0.5 + 0.25 = 0.75（反向验证：改成「当前值 + 本帧增量」上滑不动）",
            0.75f,
            PlayerGesturePolicy.brightnessAfter(startBrightness = 0.5f, accumulatedFraction = 0.25f),
            1e-6f,
        )
        assertEquals(
            "上限夹到 1，不允许超过满亮",
            1f,
            PlayerGesturePolicy.brightnessAfter(startBrightness = 0.9f, accumulatedFraction = 0.5f),
            1e-6f,
        )
        assertEquals(
            "下滑到底也只到 0.01：退到 0 会让窗口全黑、用户再也点不回来",
            PlayerGesturePolicy.MIN_BRIGHTNESS,
            PlayerGesturePolicy.brightnessAfter(startBrightness = 0.3f, accumulatedFraction = -5f),
            1e-6f,
        )
    }

    @Test
    fun volumePercentClampsToZeroHundred() {
        assertEquals(
            "音量是百分比整数：0.5 + 0.25 → 75",
            75,
            PlayerGesturePolicy.volumePercentAfter(startPercent = 50, accumulatedFraction = 0.25f),
        )
        assertEquals("上不封顶到 100", 100, PlayerGesturePolicy.volumePercentAfter(80, 1f))
        assertEquals("下不封顶到 0", 0, PlayerGesturePolicy.volumePercentAfter(20, -1f))
        assertEquals(
            "取整而不是截断：0.005 的增量也该把 50 推到 51（截断会吞掉正的小增量）",
            51,
            PlayerGesturePolicy.volumePercentAfter(50, 0.005f),
        )
    }

    @Test
    fun swipeSeekScalesWithWidth() {
        assertEquals("满屏宽 = 120 秒", 120_000L, PlayerGesturePolicy.swipeSeekMs(100f, 100f))
        assertEquals("半屏宽 = 60 秒", 60_000L, PlayerGesturePolicy.swipeSeekMs(50f, 100f))
        assertEquals("向左是负值（后退）", -120_000L, PlayerGesturePolicy.swipeSeekMs(-100f, 100f))
        assertEquals("宽度为 0 时返回 0，不产生 NaN/除零", 0L, PlayerGesturePolicy.swipeSeekMs(10f, 0f))
    }

    @Test
    fun zoomedStateWinsOverEveryDoubleTapZone() {
        for (zone in GestureZone.entries) {
            assertEquals(
                "缩放态下双击一律是「清缩放」（用户 2026-10-02 拍板的全页面口径）：" +
                    "放大看局部时按分区进退会把刚放大的位置一把清掉再跳 10 秒。zone=$zone",
                PlayerDoubleTapAction.RESET_ZOOM,
                PlayerGesturePolicy.doubleTapAction(zone = zone, zoomed = true, gestures = allOn),
            )
        }
    }

    @Test
    fun doubleTapHonoursEachSwitchIndependently() {
        assertEquals(
            "左三分之一 = 快退",
            PlayerDoubleTapAction.SEEK_BACKWARD,
            PlayerGesturePolicy.doubleTapAction(GestureZone.LEFT, zoomed = false, gestures = allOn),
        )
        assertEquals(
            "右三分之一 = 快进",
            PlayerDoubleTapAction.SEEK_FORWARD,
            PlayerGesturePolicy.doubleTapAction(GestureZone.RIGHT, zoomed = false, gestures = allOn),
        )
        assertEquals(
            "中三分之一 = 播放/暂停",
            PlayerDoubleTapAction.TOGGLE_PLAY,
            PlayerGesturePolicy.doubleTapAction(GestureZone.CENTER, zoomed = false, gestures = allOn),
        )
        assertEquals(
            "关掉「双击进退」后左右分区各自不动作（但仍命中 NONE，事件照样被消费）",
            PlayerDoubleTapAction.NONE,
            PlayerGesturePolicy.doubleTapAction(
                GestureZone.LEFT,
                zoomed = false,
                gestures = allOn.copy(doubleTapSeekEnabled = false),
            ),
        )
        assertEquals(
            "关掉「双击中央播放」后中间分区不动作",
            PlayerDoubleTapAction.NONE,
            PlayerGesturePolicy.doubleTapAction(
                GestureZone.CENTER,
                zoomed = false,
                gestures = allOn.copy(doubleTapPlayEnabled = false),
            ),
        )
    }

    @Test
    fun seekTargetIsClampedToTheVideoRange() {
        assertEquals(
            "正常快退：60s - 10s = 50s",
            50_000L,
            PlayerGesturePolicy.seekTargetMs(60_000L, PlayerDoubleTapAction.SEEK_BACKWARD, 10_000L, 120_000L),
        )
        assertEquals(
            "片头再快退夹到 0，不给负数",
            0L,
            PlayerGesturePolicy.seekTargetMs(3_000L, PlayerDoubleTapAction.SEEK_BACKWARD, 10_000L, 120_000L),
        )
        assertEquals(
            "片尾再快进夹到 duration",
            120_000L,
            PlayerGesturePolicy.seekTargetMs(115_000L, PlayerDoubleTapAction.SEEK_FORWARD, 10_000L, 120_000L),
        )
        assertEquals(
            "时长未知（0）时不得把目标顶到 0 以外的乱值",
            0L,
            PlayerGesturePolicy.seekTargetMs(5_000L, PlayerDoubleTapAction.SEEK_FORWARD, 10_000L, 0L),
        )
        assertEquals(
            "非进退动作不改变位置",
            60_000L,
            PlayerGesturePolicy.seekTargetMs(60_000L, PlayerDoubleTapAction.TOGGLE_PLAY, 10_000L, 120_000L),
        )
    }

    @Test
    fun doubleTapFlashOnlyForSeekActions() {
        assertEquals("快退提示带左箭头", "◂◂ 10 秒", PlayerGesturePolicy.doubleTapFlash(PlayerDoubleTapAction.SEEK_BACKWARD, 10_000L))
        assertEquals("快进提示带右箭头", "10 秒 ▸▸", PlayerGesturePolicy.doubleTapFlash(PlayerDoubleTapAction.SEEK_FORWARD, 10_000L))
        assertNull("播放/暂停没有读数提示（按钮图标本身就是反馈）", PlayerGesturePolicy.doubleTapFlash(PlayerDoubleTapAction.TOGGLE_PLAY, 10_000L))
        assertNull("清缩放自带「已复位」文案，不走这一支", PlayerGesturePolicy.doubleTapFlash(PlayerDoubleTapAction.RESET_ZOOM, 10_000L))
    }

    @Test
    fun holdRequiresPlayingAndNotZoomed() {
        assertTrue("播放态长按 = 变速快进", PlayerGesturePolicy.shouldEnterHold(isPlaying = true, zoomed = false))
        assertFalse(
            "暂停态长按不进入：无效果的长按只会留一个假的「倍速播放中」徽章",
            PlayerGesturePolicy.shouldEnterHold(isPlaying = false, zoomed = false),
        )
        assertFalse(
            "缩放态长按不进入（缩放态下除双击/平移外的单指手势一律不认）",
            PlayerGesturePolicy.shouldEnterHold(isPlaying = true, zoomed = true),
        )
    }

    @Test
    fun holdFlashShowsTheSpeedWithoutTrailingZeros() {
        assertEquals("2x 显示成 2x（不是 2.0x）", "倍速播放中 2x", PlayerGesturePolicy.holdFlash(2f))
        assertEquals("1.5x 保留小数", "倍速播放中 1.5x", PlayerGesturePolicy.holdFlash(1.5f))
    }
}
