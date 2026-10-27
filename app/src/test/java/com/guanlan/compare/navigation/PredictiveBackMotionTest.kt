package com.guanlan.compare.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 返回预测动效契约。
 *
 * ⚠ 2026-09-16 按用户给的三张图 + 视频做**逐像素拟合**定形：**不缩放、两层同向向右、
 * 底层速度 = 顶层 1/4、位移线性、底层暗化随进度渐亮**。
 * 顶层 `x = W·p`；底层 `x = 0.25·(顶层x − W)`；暗化 `0.5·(1−p)`；
 * 松手后 900ms 补完（实测 1.95s 释放 → 2.07s 完全离屏）。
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
     * 叠加模型（2026-09-16 用户给图定案）：两层**同向向右**，底层速度 = 顶层 1/4。
     *
     * 顶层 `x = W·p`；底层 `x = 0.25·(顶层x − W)`。p=1 时顶层正好整屏出屏、底层正好归位 0
     * —— 与用户「从右直线滑到左，整个顶层划出去、整个底层显示出来」一致。
     *
     * 实测依据：图1/图2 两点拟合误差 0.5~1.2px（@1440 宽），视频 12 点交叉验证 2.7~3.7px。
     */
    @Test
    fun bottomLayerMovesSameDirectionAtQuarterSpeed() {
        val width = 1080f
        for (step in 0..20) {
            val p = step / 20f
            val fg = PredictiveBackMotion.foregroundShiftPx(p, width)
            val bg = PredictiveBackMotion.backgroundShiftPx(fg, width)
            assertEquals("顶层 = W·p", width * p, fg, 1e-3f)
            assertEquals("底层 = 0.25·(顶层−W)", 0.25f * (fg - width), bg, 1e-3f)
            // 同向：两者都随 p 增大（底层从负值向 0 靠）
            if (p > 0f) assertTrue("底层必须同向向右（不是反向）", bg > -width * 0.25f - 1e-3f)
        }
    }

    @Test
    fun atGestureEndTopIsGoneAndBottomIsHome() {
        val width = 1080f
        // 划到底：顶层正好整屏出屏、底层正好归位（0）
        assertEquals(width, PredictiveBackMotion.foregroundShiftPx(1f, width), 1e-3f)
        assertEquals(0f, PredictiveBackMotion.backgroundShiftPx(width, width), 1e-3f)
        // 起点：顶层在原位、底层在屏幕左侧外 1/4 屏
        assertEquals(0f, PredictiveBackMotion.foregroundShiftPx(0f, width), 1e-3f)
        assertEquals(-width * 0.25f, PredictiveBackMotion.backgroundShiftPx(0f, width), 1e-3f)
    }

    /** 跟手上限 = 整屏宽（用户确认「从右滑到左能把整个顶层划出去」）。 */
    @Test
    fun gestureRangeIsOneFullScreen() {
        val width = 1080f
        assertEquals(1f, PredictiveBackMotion.GESTURE_SHIFT_SCREENS, 1e-6f)
        assertEquals(width, PredictiveBackMotion.foregroundShiftPx(1f, width), 1e-3f)
        // 提交段终点 = 跟手终点（跟手上限本就是整屏，不存在额外补飞）
        assertEquals(
            PredictiveBackMotion.foregroundShiftPx(1f, width),
            PredictiveBackMotion.flingTargetPx(width),
            1e-3f,
        )
    }

    /** 底层暗化：0.5·(1−合成进度)，划到底完全不暗（用户：「也是从右往左逐渐亮起来」）。 */
    @Test
    fun scrimBrightensAsGestureProgresses() {
        // 上限取 Scrim.Modal = 0.32（用户 2026-10-27 拍板：对齐 Material 3 scrim；
        // 原先 0.5 偏重，与面板的 0.6 一起收到同一个真源）
        assertEquals(com.guanlan.compare.ui.theme.Scrim.Modal, PredictiveBackMotion.backgroundScrimAlpha(0f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.backgroundScrimAlpha(1f), 1e-6f)
        // 同一曲线，按新上限等比：p=0 → 0.32；p=0.101 → 0.32×0.899 = 0.2877；p=0.18 → 0.32×0.82 = 0.2624
        assertEquals(0.2877f, PredictiveBackMotion.backgroundScrimAlpha(0.101f), 0.005f)
        assertEquals(0.2624f, PredictiveBackMotion.backgroundScrimAlpha(0.18f), 0.005f)
        // 单调变亮
        var prev = 1f
        for (step in 0..20) {
            val v = PredictiveBackMotion.backgroundScrimAlpha(step / 20f)
            assertTrue("暗化在 $step 变暗了（应单调变亮）", v <= prev + 1e-6f)
            prev = v
        }
    }

    /** 合成进度：手势中用 progress，提交段把 fling 并进来，全程连续 0→1。 */
    @Test
    fun mergedProgressIsContinuousAcrossGestureAndCommit() {
        // 手势中 fling=0 → 就是 progress
        assertEquals(0.3f, PredictiveBackMotion.mergedProgress(0.3f, 0f), 1e-6f)
        // 释放点 p=0.3、fling=0 → 0.3；fling=1 → 1（补完）
        assertEquals(0.3f, PredictiveBackMotion.mergedProgress(0.3f, 0f), 1e-6f)
        assertEquals(1f, PredictiveBackMotion.mergedProgress(0.3f, 1f), 1e-6f)
        assertEquals(0.65f, PredictiveBackMotion.mergedProgress(0.3f, 0.5f), 1e-6f)
        // 单调
        var prev = -1f
        for (i in 0..10) {
            val v = PredictiveBackMotion.mergedProgress(0.3f, i / 10f)
            assertTrue("合成进度回退", v >= prev); prev = v
        }
    }

    @Test
    fun linearNotCurved() {
        val width = 1080f
        // 半程位移必须正好是一半（线性）。系统曲线 (0.1,0.1,0,1) 会给出 0.895W。
        assertEquals("跟手必须是线性的", width * 0.5f, PredictiveBackMotion.foregroundShiftPx(0.5f, width), 1e-3f)
        assertEquals(width * 0.25f, PredictiveBackMotion.foregroundShiftPx(0.25f, width), 1e-3f)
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
        val max = width
        assertEquals(max, PredictiveBackMotion.foregroundShiftPx(9f, width), 1e-3f)
        assertEquals(0f, PredictiveBackMotion.foregroundShiftPx(-9f, width), 1e-3f)
        assertEquals(0f, PredictiveBackMotion.foregroundShiftPx(Float.NaN, width), 1e-3f)
        // 底层 = 0.25·(顶层位移 − 屏宽)
        assertEquals(0f, PredictiveBackMotion.backgroundShiftPx(max, width), 1e-3f)
        assertEquals(-width * 0.25f, PredictiveBackMotion.backgroundShiftPx(0f, width), 1e-3f)
    }

    @Test
    fun outOfRangeAndNaNInputsAreClamped() {
        assertEquals(1f, PredictiveBackMotion.slideFraction(2f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.slideFraction(-3f), 1e-6f)
        assertEquals(0f, PredictiveBackMotion.slideFraction(Float.NaN), 1e-6f)
        // NaN 按 p=0 处理：暗化取最大值（不半途消失）
        assertEquals(PredictiveBackMotion.BACKGROUND_SCRIM_MAX, PredictiveBackMotion.backgroundScrimAlpha(Float.NaN), 1e-6f)
    }

    /**
     * **提交段必须线性**（2026-09-16 用户「松手时返回动画慢一点结束」）。
     *
     * 反向实验：改回 `PathInterpolator(0.05,0.7,0.1,1)` 时本测试立刻红 ——
     * 那条曲线前 10% 就走完 0.62（真机日志实测），900ms 行程前 90ms 用光、后面拖着不动。
     */
    @Test
    fun commitPhaseIsLinear() {
        val it = PredictiveBackMotion.commitInterpolator()
        // 线性：任意 10% 时点应等于 0.10（容差给插值器求值误差）
        for (step in 1..9) {
            val x = step / 10f
            assertEquals("提交段 $x 处应线性", x, it.getInterpolation(x), 0.02f)
        }
    }

    /**
     * **入场时长 420ms**（用户「进入播放页的动画太快了」）。
     *
     * 反向实验：改回 340 时立即红。
     */
    @Test
    fun enterDurationIsLongEnough() {
        assertEquals(420L, PredictiveBackMotion.ENTER_DURATION_MS)
    }
}
