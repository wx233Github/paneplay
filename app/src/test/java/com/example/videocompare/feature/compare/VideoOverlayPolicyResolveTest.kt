package com.example.videocompare.feature.compare

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 顶部标识层判定：**只开性能条时独立徽章也必须并排显示**。
 *
 * 门的意义：真机报障「只有性能条时，视频独立徽章没有和显示性能条时并排」。
 * 三个开关独立，原先判定只看视频标识开关 → 这一档漏掉。
 */
class VideoOverlayPolicyResolveTest {
    @Test
    fun performanceOnlyWithDetachedStillShowsBadge() {
        val v = VideoOverlayPolicy.resolve(
            videoOverlayEnabled = false,
            performanceOverlayEnabled = true,
            detached = true,
            controlsVisible = false,
        )
        assertTrue("只开性能条 + 独立路：独立徽章必须显示", v.showBadge)
        assertTrue("这一档只报独立状态，不铺开角色/参数", v.markOnly)
    }

    @Test
    fun performanceOnlyNotDetachedShowsNoBadge() {
        val v = VideoOverlayPolicy.resolve(
            videoOverlayEnabled = false,
            performanceOverlayEnabled = true,
            detached = false,
            controlsVisible = false,
        )
        assertFalse("非独立 + 标识关：没有内容可显示，不能凭空多出一枚圆点", v.showBadge)
    }

    @Test
    fun videoOverlayOnShowsFullBadge() {
        val v = VideoOverlayPolicy.resolve(
            videoOverlayEnabled = true,
            performanceOverlayEnabled = true,
            detached = true,
            controlsVisible = false,
        )
        assertTrue(v.showBadge)
        assertFalse("标识开着就显示完整信息（含角色点与参数）", v.markOnly)
    }

    @Test
    fun detachedWithControlsVisibleStillShowsBadge() {
        val v = VideoOverlayPolicy.resolve(
            videoOverlayEnabled = false,
            performanceOverlayEnabled = false,
            detached = true,
            controlsVisible = true,
        )
        assertTrue("标识关但控件在：独立徽章跟控件显隐", v.showBadge)
        assertFalse("没有性能条陪同时不算 markOnly", v.markOnly)
    }

    @Test
    fun everythingOffShowsNothing() {
        val v = VideoOverlayPolicy.resolve(false, false, false, false)
        assertFalse(v.showBadge)
        assertFalse(v.markOnly)
    }
}
