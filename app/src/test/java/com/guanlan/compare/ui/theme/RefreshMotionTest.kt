package com.guanlan.compare.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.snap
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 刷新动效的两条机器判据（顶栏转圈 / 刷新完内容淡入）。
 *
 * 为什么必须有：用户要的是「刷新有反馈」这件事的**观感**，源码扫描判不出来 ——
 * 写了 `Animatable` 却直接 `snapTo(1f)` 与根本没动画，在源码上长得一模一样。
 * 判据拆成两件能判的事：①受控时钟下取中段必须落在 0 与 1 之间（瞬移会正好是 1）；
 * ②减动效必须当帧到位（项目纪律：减动效一律 snap）。
 */
@RunWith(RobolectricTestRunner::class)
class RefreshMotionTest {

    @get:Rule
    val composeRule = createComposeRule()

    /** 刷新完成后内容必须**逐帧**淡入，而不是直接出现。 */
    @Test
    fun contentFadesInInsteadOfSnapping() {
        composeRule.mainClock.autoAdvance = false
        lateinit var alpha: Animatable<Float, AnimationVector1D>
        composeRule.setContent {
            val a = remember { Animatable(1f) }
            alpha = a
            LaunchedEffect(Unit) { refreshContentFadeIn(a, RefreshContentFadeSpec) }
        }
        // 220ms 的规格，取 60ms 作中段
        composeRule.mainClock.advanceTimeBy(60L)
        val mid = alpha.value
        assertTrue(
            "内容必须从透明**逐帧**拉起来：60ms 时应落在 0 与 1 之间（实测 $mid；瞬移会正好是 1）",
            mid > 0.01f && mid < 0.99f,
        )
        composeRule.mainClock.advanceTimeBy(2_000L)
        assertEquals("最终必须完全不透明", 1f, alpha.value, 0.001f)
    }

    /** 减动效时当帧到位（不闪、不拖）。 */
    @Test
    fun reducedMotionShowsTheContentImmediately() {
        composeRule.mainClock.autoAdvance = false
        lateinit var alpha: Animatable<Float, AnimationVector1D>
        composeRule.setContent {
            val a = remember { Animatable(0f) }
            alpha = a
            LaunchedEffect(Unit) { refreshContentFadeIn(a, snap()) }
        }
        composeRule.mainClock.advanceTimeByFrame()
        assertEquals("减动效时必须直接到位", 1f, alpha.value, 0.001f)
    }

    /** 转圈的淡入淡出规格必须短于内容淡入：转圈是「控件出现了」，内容淡入是「换了一屏」。 */
    @Test
    fun indicatorFadesFasterThanTheContent() {
        assertTrue(
            "转圈淡入必须比内容淡入短（否则读成卡了一下）",
            RefreshIndicatorFadeSpec.durationMillis < RefreshContentFadeSpec.durationMillis,
        )
    }
}
