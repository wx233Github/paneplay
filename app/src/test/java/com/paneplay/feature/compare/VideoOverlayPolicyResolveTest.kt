package com.paneplay.feature.compare

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.paneplay.hasSnippet

/**
 * 顶部标识层判定：**只开性能条时独立徽章也必须并排显示**。
 *
 * 门的意义：真机报障「只有性能条时，视频独立徽章没有和显示性能条时并排」。
 * 三个开关独立，原先判定只看视频标识开关 → 这一档漏掉。
 */
class VideoOverlayPolicyResolveTest {
    // ── 以下 5 条由 VideoOverlayPolicyTest 合并而来 ──
    // 合并理由：shouldShowDetachedBadge 在生产里**只被 resolve() 调用**（CompareScreen 那处
    // overlayActive 也走同一判定），所以旧文件那 5 条“单函数三态”用例与上面 resolve() 的
    // 组合用例覆盖同一逻辑，却多占一个类（Robolectric/JUnit 每类都有固定启动成本）。

    @Test
    fun showsMetadataWhenOverlayEnabled() {
        assertTrue(VideoOverlayPolicy.shouldShow(isEnabled = true))
    }

    @Test
    fun hidesMetadataWhenOverlayDisabled() {
        assertFalse(VideoOverlayPolicy.shouldShow(isEnabled = false))
    }

    /** 「独立」三态：标识开则常显；标识关则跟控件显隐；非独立路永不显示 */
    @Test
    fun detachedBadgeFollowsMetadataOverlayWhenEnabled() {
        assertTrue(VideoOverlayPolicy.shouldShowDetachedBadge(isEnabled = true, detached = true, controlsVisible = false))
        assertTrue(VideoOverlayPolicy.shouldShowDetachedBadge(isEnabled = true, detached = true, controlsVisible = true))
    }

    @Test
    fun detachedBadgeFollowsControlsWhenMetadataOverlayDisabled() {
        assertTrue(VideoOverlayPolicy.shouldShowDetachedBadge(isEnabled = false, detached = true, controlsVisible = true))
        assertFalse(VideoOverlayPolicy.shouldShowDetachedBadge(isEnabled = false, detached = true, controlsVisible = false))
    }

    @Test
    fun detachedBadgeHiddenForSynchronizedSource() {
        assertFalse(VideoOverlayPolicy.shouldShowDetachedBadge(isEnabled = true, detached = false, controlsVisible = true))
        assertFalse(VideoOverlayPolicy.shouldShowDetachedBadge(isEnabled = false, detached = false, controlsVisible = true))
    }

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

    /**
     * 顶部标识层只允许**一份**判定实现（源码级门）。
     *
     * 为什么需要它：本项目有两条渲染路径（逐路 VideoPane / 裁剪·整帧 CroppedVideoPane），
     * 曾各自拼了一套显隐判定——我修了逐路那条，裁剪那条仍旧代码，于是「只开性能条时
     * 独立徽章不并排」在裁剪模式下复发。同一判定两份实现 = 改一处必然漏一处。
     */
    @Test
    fun overlayDecisionHasSingleImplementation() {
        val dir = "src/main/java/com/paneplay/feature/compare"
        listOf("CompareScreen.kt", "ComparisonDisplaySurface.kt").forEach { name ->
            val src = File("$dir/$name").readText()
            assertTrue("$name 必须用 VideoOverlayPolicy.resolve() 判定标识层显隐", src.hasSnippet("VideoOverlayPolicy.resolve("))
            assertFalse(
                "$name 不得自行拼装完整判定（showBadge && shouldShow(...)），必须走 resolve()",
                Regex("""showBadge\s*&&\s*VideoOverlayPolicy\.shouldShow""").containsMatchIn(src),
            )
            // 水平内缩不得再由调用方自己补：两条路径各补一次会让标识条与性能条左侧错位
            // （真机报障「视频标识条和性能条左侧没有对齐」）。内缩只由 OverlayHorizontalInset 管。
            assertFalse(
                "$name 不得给性能条补水平内缩（会在 OverlayHorizontalInset 之外再加一次）",
                Regex("""Modifier\.padding\(start = 10\.dp\).*PerformanceStrip""", RegexOption.DOT_MATCHES_ALL)
                    .containsMatchIn(src),
            )
        }
    }

    /** 源码扫描：两条渲染路径必须共用同一个水平内缩常量。 */
    @Test
    fun overlayHorizontalInsetHasSingleSource() {
        val dir = "src/main/java/com/paneplay/feature/compare"
        val screen = File("$dir/CompareScreen.kt").readText()
        assertTrue("必须定义 OverlayHorizontalInset", screen.hasSnippet("internal val OverlayHorizontalInset"))
        assertTrue("标识条必须读 OverlayHorizontalInset", screen.hasSnippet("start = OverlayHorizontalInset"))
        assertTrue("性能条必须读 OverlayHorizontalInset", screen.hasSnippet("start = OverlayHorizontalInset,"))
    }
}
