package com.example.videocompare.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 返回预测动效契约。
 *
 * ⚠ 2026-09-16 按用户实拍视频（酷安返回手势）逐帧实测定形：**不缩放、两层同速同向、位移线性**。
 * 跟手 `x = 0.537W·p`（实测拖动段 7.4%→53.7% 屏宽、Δ≈2.2px/帧匀速）；
 * 底层 `x = 顶层位移 − W`（实测底层自身 Δ≈2.3px/帧，与顶层同速同向）；
 * 松手后 900ms 补到整屏（实测 1.95s 释放 → 2.07s 完全离屏）。
 *
 * 本文件是这次改动的**反向门**：若有人把缩放或曲线加回来，这里立刻红。
 */
class PredictiveBackMotionTest {

    @Test
    fun slideMatchesSystemBackGestureCurve() {
        assertEquals(0f, PredictiveBackMotion.slideFraction(0f), 1e-6f)
        assertEquals(1f, PredictiveBackMotion.slideFraction(1f), 1e-6f)
        // 系统曲线 (0.1,0.1,0,1)：progress=0.5 时输出 ≈0.895（前段非常快、后段缓）
        assertEquals(0.895f, PredictiveBackMotion.slideFraction(0.5f), 0.02f)
        var previous = -1f
        for (step in 0..20) {
            val value = PredictiveBackMotion.slideFraction(step / 20f)
            assertTrue("进度 $step 出现回退", value >= previous)
            previous = value
        }
    }

    @Test
    fun gesturePhaseDoesNotScale() {
        // 用户定案：返回动画不再缩放——整段手势进程里缩放恒为 1
        for (step in 0..20) {
            assertEquals("progress=${step / 20f} 时不应有任何缩放", 1f, PredictiveBackMotion.foregroundScale(step / 20f), 1e-6f)
        }
    }

    /**
     * 推进模型的核心几何：**两层同速同向、恒差一个屏宽**。
     *
     * 2026-09-16 按用户实拍视频（酷安返回手势）逐帧实测：拖动段顶层边缘 Δ≈2.2px/帧、
     * 底层内容自身 Δ≈2.3px/帧（@540 半分辨率）——速度相同、方向相同。
     * 所以底层位移 = 顶层位移 − W，两层永不留缝。
     */
    @Test
    fun bothLayersAdvanceTogetherKeepingOneScreenApart() {
        val width = 1080f
        for (step in 0..20) {
            val p = step / 20f
            val fg = PredictiveBackMotion.foregroundShiftPx(p, width)
            val bg = PredictiveBackMotion.backgroundShiftPx(fg, width)
            assertEquals("底层 = 顶层位移 − 屏宽", fg - width, bg, 1e-3f)
            // 顶层右缘与底层右缘恒相差一个屏宽 → 两层首尾相接、无空隙
            assertEquals("两层必须恒差一个屏宽", width, fg - bg, 1e-3f)
        }
    }

    /** 跟手幅度上限 = 0.537 屏宽（视频实测：拖动段 x 从 7.4% 推到 53.7%）。 */
    @Test
    fun gestureShiftMatchesMeasuredValue() {
        val width = 1080f
        assertEquals(0f, PredictiveBackMotion.foregroundShiftPx(0f, width), 1e-3f)
        assertEquals(
            "跟手到底 = 0.537 屏宽",
            width * 0.537f,
            PredictiveBackMotion.foregroundShiftPx(1f, width),
            1e-3f,
        )
        // 跟手到底**不等于**整屏：剩下的要靠松手补完（视频实测释放点 53.7% → 补到 100%）
        assertTrue(
            "跟手不得推到整屏（那样松手就没有补完段了）",
            PredictiveBackMotion.foregroundShiftPx(1f, width) < width * 0.6f,
        )
    }

    /** 提交段终点 = 整屏宽：要补完才能完全离屏。 */
    @Test
    fun flingTargetIsOneFullScreen() {
        val width = 1080f
        assertEquals("提交终点必须是整屏宽", width, PredictiveBackMotion.flingTargetPx(width), 1e-3f)
        assertTrue(
            "提交终点必须大于跟手终点（要有补完段）",
            PredictiveBackMotion.flingTargetPx(width) > PredictiveBackMotion.foregroundShiftPx(1f, width),
        )
    }

    /** 松手补完段：底层必须跟着顶层一起补完，不能只补顶层（否则末帧露白）。 */
    @Test
    fun bottomLayerFollowsThroughDuringCommit() {
        val width = 1080f
        // 释放点（跟手到底）
        val p = 1f
        val fgAtRelease = PredictiveBackMotion.foregroundShiftPx(p, width)
        // 补完终点
        val fgAtEnd = PredictiveBackMotion.flingTargetPx(width)
        // 两层在终点仍恒差一个屏宽
        assertEquals(width, fgAtEnd - PredictiveBackMotion.backgroundShiftPx(fgAtEnd, width), 1e-3f)
        assertEquals(0f, PredictiveBackMotion.backgroundShiftPx(fgAtEnd, width), 1e-3f)
        // 底层在释放点必须还在屏外（不能已经就位）
        assertTrue(
            "释放瞬间底层仍在屏外（要跟着补完）",
            PredictiveBackMotion.backgroundShiftPx(fgAtRelease, width) < 0f,
        )
    }

    @Test
    fun linearNotCurved() {
        val width = 1080f
        // 半程位移必须正好是一半（线性）。系统曲线 (0.1,0.1,0,1) 会给出 0.895×上限。
        assertEquals(
            "跟手必须是线性的",
            width * 0.537f * 0.5f,
            PredictiveBackMotion.foregroundShiftPx(0.5f, width),
            1e-3f,
        )
        assertEquals(width * 0.537f * 0.25f, PredictiveBackMotion.foregroundShiftPx(0.25f, width), 1e-3f)
    }

    /** 提交段时长 = 900ms（视频实测：1.95s 释放 → 2.07s 完全离屏）。 */
    @Test
    fun commitDurationMatchesMeasurement() {
        assertEquals(900L, PredictiveBackMotion.FLING_DURATION_MS)
    }

    @Test
    fun cornerRadiusIsFullValueDuringGesture() {
        // AOSP：手势一开始圆角即满值（不随进度渐长），静止无圆角
        assertEquals(0f, PredictiveBackMotion.foregroundCornerRadiusDp(0f), 1e-6f)
        assertEquals(
            PredictiveBackMotion.CORNER_RADIUS_DP,
            PredictiveBackMotion.foregroundCornerRadiusDp(0.05f), 1e-6f,
        )
        assertEquals(
            48f,
            PredictiveBackMotion.foregroundCornerRadiusDp(0.5f, maxRadiusDp = 48f), 1e-6f,
        )
    }

    @Test
    fun bothShiftsAreMonotonic() {
        val width = 1080f
        var prevFg = Float.NEGATIVE_INFINITY
        var prevBg = Float.NEGATIVE_INFINITY
        for (step in 0..20) {
            val p = step / 20f
            val fg = PredictiveBackMotion.foregroundShiftPx(p, width)
            val bg = PredictiveBackMotion.backgroundShiftPx(fg, width)
            assertTrue("顶层位移在 $p 回退", fg >= prevFg)
            assertTrue("底层位移在 $p 回退（应越来越靠右）", bg >= prevBg)
            prevFg = fg
            prevBg = bg
        }
    }

    @Test
    fun outOfRangeProgressIsClampedForShifts() {
        val width = 1080f
        val max = width * 0.537f
        assertEquals(max, PredictiveBackMotion.foregroundShiftPx(9f, width), 1e-3f)
        assertEquals(0f, PredictiveBackMotion.foregroundShiftPx(-9f, width), 1e-3f)
        assertEquals(0f, PredictiveBackMotion.foregroundShiftPx(Float.NaN, width), 1e-3f)
        // 底层跟着顶层位移走，只是减一屏宽
        assertEquals(max - width, PredictiveBackMotion.backgroundShiftPx(max, width), 1e-3f)
        assertEquals(-width, PredictiveBackMotion.backgroundShiftPx(0f, width), 1e-3f)
    }

    @Test
    fun outOfRangeAndNaNInputsAreClamped() {
        assertEquals(1f, PredictiveBackMotion.slideFraction(2f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.slideFraction(-3f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.slideFraction(Float.NaN), 1e-6f)
        // NaN 按 fling=0 处理：scrim 恒定（不半途消失）
        assertEquals(PredictiveBackMotion.SCRIM_ALPHA, PredictiveBackMotion.backgroundScrimAlpha(Float.NaN), 1e-6f)
    }
}
