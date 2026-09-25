package com.guanlan.compare.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * 主题揭示动画的几何门。
 *
 * 为什么需要：揭示圆半径若算错，**动效照样能播**、所有颜色门照样全绿，只是圆盖不满屏幕
 * （露出旧主题的残角）或白跑一段空动画——这是「只有真机才看得见」的缺陷类型。
 */
class ThemeRevealTest {

    private val screen = Size(1080f, 2400f)

    /**
     * 半径必须取「到**最远**一角」，否则靠近边角点击时盖不满屏幕。
     *
     * 常见错法是用 `max(width, height)` 或「到固定角的距离」：前者在圆心偏离中心时
     * 可能短于真实最远距离，后者会在反方向点击时偏小。两者都会让动画结束时
     * **屏幕某角仍是旧主题**。
     */
    @Test
    fun radiusCoversFarthestCornerNotJustMaxDimension() {
        // 从左下角落点击：最远角是右上，距离 = 全对角线
        val corner = Offset(0f, screen.height)
        val r = revealRadiusToFarthestCorner(corner, screen)
        assertEquals(
            "从左下角点击时半径必须等于整屏对角线（否则右上角盖不到）",
            hypot(screen.width, screen.height), r, 0.01f,
        )
        // 该情况正是「用 max(width,height) 会算错」的样本：max 只有 2400，而对角线约 2631
        assertTrue(
            "半径必须大于 max(width, height)，否则说明退回了错误的估算方式",
            r > maxOf(screen.width, screen.height),
        )
    }

    /** 从正中心点击：四角等距，半径必须是半对角线。 */
    @Test
    fun radiusFromCenterIsHalfDiagonal() {
        val center = Offset(screen.width / 2f, screen.height / 2f)
        assertEquals(
            "从中心点击时半径应为半对角线",
            hypot(screen.width / 2f, screen.height / 2f),
            revealRadiusToFarthestCorner(center, screen),
            0.01f,
        )
    }

    /**
     * 半径必须对**四个方向都对称**：同一位置翻转 x/y 后结果一致。
     *
     * 这条防「只算了到右下角的距离」这类非对称错法——那种写法在左上角点击时半径偏小。
     */
    @Test
    fun radiusIsSymmetricForAllFourQuadrants() {
        val base = Offset(200f, 300f)
        val r = revealRadiusToFarthestCorner(base, screen)
        val mirrors = listOf(
            Offset(screen.width - base.x, base.y),
            Offset(base.x, screen.height - base.y),
            Offset(screen.width - base.x, screen.height - base.y),
        )
        mirrors.forEach { m ->
            assertEquals(
                "半径对称性被破坏：$base 与 $m 应得到同一半径",
                r, revealRadiusToFarthestCorner(m, screen), 0.01f,
            )
        }
    }

    /** 揭示时长必须存在且为 420（与颜色过渡分开成两个常量）。 */
    @Test
    fun revealDurationIsDefined() {
        assertEquals(
            "揭示时长应为 420ms（与 ColorTransitionDurationMs 同级但独立）",
            420, ThemeRevealDurationMs,
        )
    }
}
