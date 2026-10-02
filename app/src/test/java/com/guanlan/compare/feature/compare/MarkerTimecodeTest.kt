package com.guanlan.compare.feature.compare

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 标记列表短时码门（`formatMarkerTime`）：**单位随时长切换 + 截断到 0.1 秒**。
 *
 * 为什么单独立门：这段是纯函数、判据能完全机器判，而且它顶上了一条真机体验问题——
 * 列表行首原来显示全毫秒 `00:07.804`（9 字符、宽 62dp、备注只有 22dp），视觉主体变成了数字。
 * 门锁三档单位切换与「不进位」这条容易写错的边界。
 */
class MarkerTimecodeTest {

    @Test
    fun belowOneMinuteUsesSecondsWithUnit() {
        assertEquals("0.0s", formatMarkerTime(0L))
        assertEquals("7.8s", formatMarkerTime(7_804L))
        assertEquals("59.9s", formatMarkerTime(59_900L))
    }

    /** 截断而不是四舍五入：59.96 秒不能进位成 `1:00.0`（那就把「不到一分钟」说成一分钟了）。 */
    @Test
    fun truncatesTenthsInsteadOfRoundingUp() {
        assertEquals("59.9s", formatMarkerTime(59_960L))
        assertEquals("59.9s", formatMarkerTime(59_999L))
        assertEquals("1:00.0", formatMarkerTime(60_000L))
    }

    @Test
    fun betweenOneMinuteAndOneHourUsesMinutes() {
        assertEquals("1:00.0", formatMarkerTime(60_000L))
        assertEquals("1:23.4", formatMarkerTime(83_400L))
        assertEquals("59:59.9", formatMarkerTime(3_599_900L))
    }

    @Test
    fun fromOneHourAddsHours() {
        assertEquals("1:00:00.0", formatMarkerTime(3_600_000L))
        assertEquals("1:03:21.4", formatMarkerTime(3_801_400L))
        assertEquals("10:00:00.0", formatMarkerTime(36_000_000L))
    }

    @Test
    fun negativeClampsToZero() {
        assertEquals("0.0s", formatMarkerTime(-1L))
    }
}
