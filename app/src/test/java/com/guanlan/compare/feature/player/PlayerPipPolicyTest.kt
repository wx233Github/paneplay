package com.guanlan.compare.feature.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 画中画的纯逻辑门（不需要设备）。
 *
 * 最关键的一条是**比例夹取**：`PictureInPictureParams.setAspectRatio` 对超出
 * `[0.4184, 2.39]` 的值直接抛 `IllegalArgumentException` —— 那不是「比例不准」，是崩溃。
 * 反向验证：把 `coerceIn` 去掉 → 超宽/超高两条断言红。
 */
class PlayerPipPolicyTest {

    @Test
    fun ordinaryAspectRatiosPassThrough() {
        assertEquals(
            "16:9 横屏视频按原生比例进 PiP",
            16f / 9f,
            PlayerPipPolicy.aspectRatio(1920, 1080),
            1e-4f,
        )
        assertEquals(
            "9:16 竖屏视频同样在允许区间内（0.5625 > 0.4184），不得被抬到 16:9",
            1080f / 1920f,
            PlayerPipPolicy.aspectRatio(1080, 1920),
            1e-4f,
        )
        assertEquals("4:3 老片", 4f / 3f, PlayerPipPolicy.aspectRatio(1440, 1080), 1e-4f)
    }

    @Test
    fun ultraWideIsClampedDownToThePlatformMaximum() {
        assertEquals(
            "2.56:1 超宽视频必须夹到 2.39：不夹就是 setAspectRatio 抛 IllegalArgumentException（点 PiP 直接崩）",
            PlayerPipPolicy.MAX_ASPECT_RATIO,
            PlayerPipPolicy.aspectRatio(2560, 1000),
            1e-4f,
        )
    }

    @Test
    fun veryTallVideoIsClampedUpToThePlatformMinimum() {
        assertEquals(
            "0.39:1 的极端竖屏（拼接长图式视频）必须抬到 0.4184，同样是为了不抛异常",
            PlayerPipPolicy.MIN_ASPECT_RATIO,
            PlayerPipPolicy.aspectRatio(1000, 2560),
            1e-4f,
        )
    }

    @Test
    fun unknownDimensionsFallBackToSixteenNine() {
        assertEquals(
            "元数据还没到时用 16:9 兜底（用户已经按下 PiP 按钮，不能因为读不到尺寸就不给）",
            PlayerPipPolicy.DEFAULT_ASPECT_RATIO,
            PlayerPipPolicy.aspectRatio(0, 0),
            1e-4f,
        )
        assertEquals("只有高读不出也一样兜底", PlayerPipPolicy.DEFAULT_ASPECT_RATIO, PlayerPipPolicy.aspectRatio(1920, 0), 1e-4f)
        assertEquals("负值同样按读不出处理", PlayerPipPolicy.DEFAULT_ASPECT_RATIO, PlayerPipPolicy.aspectRatio(-1, 1080), 1e-4f)
    }

    @Test
    fun pipHidesControlsAndDropsGestures() {
        assertFalse(
            "PiP 里不显示控件：窗口只有巴掌大，控件会盖满画面（系统自带展开/关闭按钮）",
            PlayerPipPolicy.showsControls(inPictureInPicture = true),
        )
        assertTrue("正常全屏时控件照常显示", PlayerPipPolicy.showsControls(inPictureInPicture = false))

        assertFalse(
            "PiP 里不接手势：窗口级拖动/缩放会与内容手势抢同一批位移，表现是「窗口抖一下然后没反应」",
            PlayerPipPolicy.acceptsGestures(inPictureInPicture = true),
        )
        assertTrue("正常全屏时手势照常", PlayerPipPolicy.acceptsGestures(inPictureInPicture = false))
    }

    @Test
    fun onlyThePlayerPageCanEnterPip() {
        assertTrue("播放页 + 设备支持 = 可以进", PlayerPipPolicy.canEnterPip(isPlayerPage = true, supported = true))
        assertFalse(
            "首页/工作区不得进 PiP：那里没有「正在看的这一支视频」的语义，" +
                "按 Home 弹一个 PiP 窗口会让用户莫名多出一个画面",
            PlayerPipPolicy.canEnterPip(isPlayerPage = false, supported = true),
        )
        assertFalse(
            "设备不支持时不得调用（调用会抛 UnsupportedOperationException）",
            PlayerPipPolicy.canEnterPip(isPlayerPage = true, supported = false),
        )
    }
}
