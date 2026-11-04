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
 * 刷新反馈与指示器时长的机器判据（顶栏转圈 / 新增行高亮 / 骨架交接淡入）。
 *
 * 为什么必须有：用户要的是这一串反馈的**观感**，源码扫描判不出来 —— 写了 `Animatable` 却直接
 * `snapTo` 与根本没动画，在源码上长得一模一样。判据拆成四件能判的事：
 * ①受控时钟下取中段必须落在两端之间（瞬移会正好是端点）；
 * ②时长必须落在窗口里（「亮一下」不能短到看不见，也不能长到像选中态）；
 * ③减动效必须当帧到位（项目纪律：减动效一律 snap）；
 * ④转圈最短可见时长：快查询要补、慢查询不补。
 *
 * 2026-10-30 用户拍板方案 D：**整层内容淡入撤掉**（那正是「刷新完闪一下」的现场），
 * 反馈改成「新增行亮一下 600ms」，另给「骨架 → 内容」补 160ms 交接淡入。
 */
@RunWith(RobolectricTestRunner::class)
class RefreshMotionTest {

    @get:Rule
    val composeRule = createComposeRule()

    /**
     * 高亮是一支**线性时钟**（0 → 1）＋一个纯形状函数：时钟必须真的逐帧推进，
     * 形状由 [newRowFlashAlpha] 决定（亮起 → 停住 → 退）。
     *
     * 拆成两支的理由：动画曲线里写 keyframes 只能靠肉眼核「停住了多久」，
     * 而纯函数能被机器按读数判（`0.3` 必须是满强度、端点必须是 0）。
     */
    @Test
    fun newRowFlashRunsAClockWhoseShapeHoldsThenFades() {
        composeRule.mainClock.autoAdvance = false
        lateinit var clock: Animatable<Float, AnimationVector1D>
        composeRule.setContent {
            val a = remember { Animatable(0f) }
            clock = a
            LaunchedEffect(Unit) {
                a.snapTo(0f)
                a.animateTo(1f, NewRowFlashSpec)
            }
        }
        composeRule.mainClock.advanceTimeBy(600L)
        val mid = clock.value
        assertTrue(
            "时钟必须逐帧推进：600ms 时应落在 0 与 1 之间（实测 $mid；snap 会正好是 1）",
            mid > 0.05f && mid < 0.95f,
        )
        composeRule.mainClock.advanceTimeBy(2_000L)
        assertEquals("时钟最终要走到 1（形状函数在 1 处返回 0，于是这一层不再画）", 1f, clock.value, 0.001f)
    }

    /** 形状：0 → 亮起 → 停在满强度 → 退掉 → 0。 */
    @Test
    fun newRowFlashShapeRisesHoldsThenFades() {
        assertEquals("还没开始（0）什么都不画", 0f, newRowFlashAlpha(0f), 0.001f)
        assertEquals("亮起段中点必须是一半强度", 0.5f, newRowFlashAlpha(0.05f), 0.01f)
        assertEquals("亮起结束即满强度", 1f, newRowFlashAlpha(0.1f), 0.01f)
        assertEquals("停住段开头仍是满强度", 1f, newRowFlashAlpha(0.3f), 0.001f)
        assertEquals("停住段末尾仍是满强度", 1f, newRowFlashAlpha(0.6f), 0.001f)
        assertEquals("退场段中点是一半强度", 0.5f, newRowFlashAlpha(0.8f), 0.01f)
        assertEquals("结束（1）必须完全退掉", 0f, newRowFlashAlpha(1f), 0.001f)
        assertEquals("越界（>1）也不许残留", 0f, newRowFlashAlpha(1.4f), 0.001f)
    }

    /**
     * 「亮一下」的时长窗口：短于 900ms 用户真机报「太快、看不见」；长于 1800ms 就会被读成
     * 「选中态底色」，而不是「刚多了几行」。
     */
    @Test
    fun newRowFlashStaysInTheReadableWindow() {
        val ms = NewRowFlashSpec.durationMillis
        assertTrue("新增行高亮不得短于 900ms（否则等于没亮，实测 $ms）", ms >= 900)
        assertTrue("新增行高亮不得长于 1800ms（否则与选中态混淆，实测 $ms）", ms <= 1800)
        assertEquals(
            "总时长必须等于亮起 + 停住 + 退（改了两段忘改总时长会让形状拐点漂移）",
            NewRowFlashRiseMs + NewRowFlashHoldMs + NewRowFlashFadeMs,
            NewRowFlashDurationMs,
        )
    }

    /** 骨架 → 内容的交接必须从 0 淡上来（硬切就是用户报的「列表一下跳出来」）。 */
    @Test
    fun skeletonHandoffFadesTheContentIn() {
        composeRule.mainClock.autoAdvance = false
        lateinit var alpha: Animatable<Float, AnimationVector1D>
        composeRule.setContent {
            val a = remember { Animatable(0f) }
            alpha = a
            LaunchedEffect(Unit) { a.animateTo(1f, SkeletonHandoffFadeSpec) }
        }
        composeRule.mainClock.advanceTimeBy(60L)
        val mid = alpha.value
        assertTrue(
            "交接必须逐帧淡上来：60ms 时应落在 0 与 1 之间（实测 $mid；瞬移会正好是 1）",
            mid > 0.02f && mid < 0.99f,
        )
        composeRule.mainClock.advanceTimeBy(2_000L)
        assertEquals("交接结束必须完全不透明", 1f, alpha.value, 0.001f)
    }

    /** 交接要比「换一屏」快得多：它只是遮住骨架消失那一瞬，拖久了读成卡住。 */
    @Test
    fun skeletonHandoffIsBrief() {
        val ms = SkeletonHandoffFadeSpec.durationMillis
        assertTrue("骨架交接不得短于 100ms（否则等于硬切，实测 $ms）", ms >= 100)
        assertTrue("骨架交接不得长于 300ms（否则读成卡了一下，实测 $ms）", ms <= 300)
    }

    /** 减动效时两档都当帧到位（不闪、不拖）。 */
    @Test
    fun reducedMotionShowsBothFeedbacksImmediately() {
        composeRule.mainClock.autoAdvance = false
        lateinit var flash: Animatable<Float, AnimationVector1D>
        lateinit var handoff: Animatable<Float, AnimationVector1D>
        composeRule.setContent {
            val f = remember { Animatable(1f) }
            val h = remember { Animatable(0f) }
            flash = f
            handoff = h
            // 两档各起一个 effect：写在同一个 effect 里时后一档要等前一档 let 完，
            // 只推进一帧的话第二次挂起还没被唤醒（实测：高亮停在 1f）
            LaunchedEffect(Unit) { f.animateTo(0f, snap()) }
            LaunchedEffect(Unit) { h.animateTo(1f, snap()) }
        }
        composeRule.mainClock.advanceTimeBy(32L)
        assertEquals("减动效时高亮必须直接退掉", 0f, flash.value, 0.001f)
        assertEquals("减动效时交接必须直接到位", 1f, handoff.value, 0.001f)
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
