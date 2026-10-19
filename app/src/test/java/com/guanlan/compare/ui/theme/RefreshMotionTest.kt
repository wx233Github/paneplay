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
 * 刷新动效与指示器时长的机器判据（顶栏转圈 / 刷新完内容淡入 / 转圈最短可见）。
 *
 * 为什么必须有：用户要的是「刷新有反馈」这件事的**观感**，源码扫描判不出来 ——
 * 写了 `Animatable` 却直接 `snapTo(1f)` 与根本没动画，在源码上长得一模一样。
 * 判据拆成四件能判的事：①受控时钟下取中段必须落在起点与 1 之间（瞬移会正好是 1）；
 * ②起点必须**高于 0**（整块归零 = 先消失一帧再出现，真机读成"闪一下"）；
 * ③减动效必须当帧到位（项目纪律：减动效一律 snap）；
 * ④转圈最短可见时长：快查询要补、慢查询不补。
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
        // 300ms 的规格，取 90ms 作中段
        composeRule.mainClock.advanceTimeBy(90L)
        val mid = alpha.value
        assertTrue(
            "内容必须从起点**逐帧**拉起来：90ms 时应落在起点与 1 之间（实测 $mid；瞬移会正好是 1）",
            mid > RefreshContentFadeFrom && mid < 0.99f,
        )
        composeRule.mainClock.advanceTimeBy(2_000L)
        assertEquals("最终必须完全不透明", 1f, alpha.value, 0.001f)
    }

    /**
     * 淡入**不能从 0 起**：整块归零会先让列表消失一帧，观感是「闪一下再出现」
     * （用户 2026-10-18 报「整个视频列表直接闪了一下」）。起点改成 0.15 之后，
     * 第一帧就该在 0.15 附近，而不是 0。
     */
    @Test
    fun contentFadeStartsAboveZero() {
        composeRule.mainClock.autoAdvance = false
        lateinit var alpha: Animatable<Float, AnimationVector1D>
        composeRule.setContent {
            val a = remember { Animatable(1f) }
            alpha = a
            LaunchedEffect(Unit) { refreshContentFadeIn(a, RefreshContentFadeSpec) }
        }
        composeRule.mainClock.advanceTimeByFrame()
        // ⚠ 判据用**字面量下限**而不是 `RefreshContentFadeFrom`：拿常量自己比自己时，
        // 把常量改成 0 这条照样绿（反向实验实测）。0.1 是「明显不是从全透明起」的下限。
        assertTrue(
            "淡入起点必须高于 0（实测第一帧 ${alpha.value}；整块归零会先让列表消失一帧 = 闪一下）",
            alpha.value >= 0.1f,
        )
        assertTrue(
            "起点也不能高到看不出淡入（实测 ${alpha.value}）",
            alpha.value < 0.5f,
        )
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

    /**
     * 转圈**最短可见时长**：快查询要补、慢查询不补。
     *
     * 为什么必须判两态：写成恒 `delay(500)` 时「快查询」这条照样绿，而慢库上会白多转半秒 ——
     * 两态必须分得开才算判据。
     */
    @Test
    fun indicatorHoldCoversFastQueriesAndSkipsSlowOnes() {
        assertEquals(
            "20ms 就查完的小库必须补足到 500ms（否则转圈闪一帧 = 等于没有反馈）",
            RefreshIndicatorMinVisibleMs - 20L,
            refreshIndicatorRemainingMs(startedAtMs = 1_000L, nowMs = 1_020L),
        )
        assertEquals(
            "查了 900ms 的慢库不该再补（白等半秒）",
            0L,
            refreshIndicatorRemainingMs(startedAtMs = 1_000L, nowMs = 1_900L),
        )
        assertEquals(
            "正好到最短时长就不再补",
            0L,
            refreshIndicatorRemainingMs(
                startedAtMs = 1_000L,
                nowMs = 1_000L + RefreshIndicatorMinVisibleMs,
            ),
        )
    }
}
