package com.guanlan.compare.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 菜单右边距的**位移量**判据：只补「超出 16dp 边距」的差额（用户 2026-10-19 拍板方案 B）。
 *
 * 为什么必须有：写成恒移 16dp 时，「本来就在安全区内」那几档照样绿，而那正是用户否掉的做法
 * （上一版把居中菜单也推偏、把「右对齐锚点」那种已经有边距的菜单又多移 16dp）。
 * 数值口径：1080px 屏、16dp 边距 = 48px。
 */
class AppDropdownMenuShiftTest {

    private fun shift(rawRightPx: Int) =
        menuShiftPx(rawRightPx = rawRightPx, screenWidthPx = 1080, edgeMarginPx = 48)

    @Test
    fun menusAlreadyInsideTheSafeAreaDoNotMove() {
        assertEquals("右边缘离屏边还很远 → 一动不动", 0, shift(900))
        assertEquals("右边缘正好在 1032（= 屏宽 − 16dp）→ 也不用移", 0, shift(1032))
    }

    @Test
    fun menusTouchingTheScreenEdgeGetTheFullMargin() {
        // 倍速菜单那一档：M3 把它贴到窗口右边缘（边距 0）
        assertEquals("贴到屏边 → 补满 16dp", 48, shift(1080))
    }

    @Test
    fun onlyTheOverflowIsShifted() {
        // ⋮ 菜单那一档：M3 选了「右对齐锚点」，本来已有约 16dp 边距
        assertEquals("已有 45px 边距（> 48px 的目标？不，45 < 48）→ 只补 3px 差额", 3, shift(1035))
        assertEquals("已有 60px 边距 → 超过 48px，不用移", 0, shift(1020))
    }

    /**
     * 上限：永远不移超过 16dp 本身。
     *
     * 这条挡的是「测到的坐标偏大」——实测 Robolectric 的 popup on-screen 坐标比真实位置大约 37px，
     * 没有上限时会算出 68px 的位移，把菜单推得比 16dp 更左（正是用户否掉的那一态）。
     */
    @Test
    fun shiftNeverExceedsTheMarginItself() {
        assertEquals("测到 1100（比屏宽 1080 还大）→ 最多只移 16dp", 48, shift(1100))
        assertEquals("更夸张的读数也一样", 48, shift(2000))
    }

    @Test
    fun wideMenuFollowsTheSameRule() {
        assertEquals("菜单很宽也一样：补差额而不是整块 16dp", 20, shift(1052))
    }
}
