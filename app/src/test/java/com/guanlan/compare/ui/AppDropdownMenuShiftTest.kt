package com.guanlan.compare.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 菜单定位的**纯函数门**（替代旧的「位移量」门）。
 *
 * 定位在布局前一次算好，所以判据可以直接钉死坐标：候选顺序照 M3（start→end→贴窗口），
 * 但贴窗口那档必须留 16dp。数值口径：1080px 屏、边距 48px、菜单宽 300px。
 */
class AppDropdownMenuShiftTest {

    private fun x(anchorLeft: Int, anchorRight: Int, menuWidth: Int = 300, windowWidth: Int = 1080) =
        menuPositionX(
            anchorLeft = anchorLeft,
            anchorRight = anchorRight,
            menuWidth = menuWidth,
            windowWidth = windowWidth,
            margin = 48,
            rtl = false,
        )

    @Test
    fun menuFollowsTheAnchorWhenItFits() {
        assertEquals("锚点在左边：左边缘对齐锚点", 100, x(100, 140))
    }

    @Test
    fun menuAlignsToAnchorEndWhenStartDoesNotFit() {
        // 锚点 800..840：左对齐会到 1100 超窗 → 右边缘对齐锚点右边缘 = 840
        assertEquals("放不下就右边缘对齐锚点右边缘", 840 - 300, x(800, 840))
    }

    @Test
    fun menuNeverTouchesTheScreenEdge() {
        // 锚点 1000..1040：end 对齐也是 740..1040 > 1032 → 贴窗口，但必须留 16dp
        assertEquals("贴窗口时必须留 16dp（不是贴到 0）", 1080 - 48 - 300, x(1000, 1040))
    }

    @Test
    fun wideMenuStaysInsideWithMargin() {
        assertEquals("很宽的菜单：两侧都不许越过 16dp", 48, x(0, 40, menuWidth = 1000))
    }

    @Test
    fun verticalPrefersBelowThenAboveThenClamped() {
        assertEquals(
            "优先在锚点下方（留 4dp 间距）",
            104,
            menuPositionY(anchorTop = 50, anchorBottom = 100, menuHeight = 200, windowHeight = 800, gap = 4, margin = 48),
        )
        assertEquals(
            "下方放不下就翻到上方",
            300 - 4 - 200,
            menuPositionY(anchorTop = 300, anchorBottom = 700, menuHeight = 200, windowHeight = 800, gap = 4, margin = 48),
        )
        assertEquals(
            "上下都放不下就夹进窗口（底部留 16dp）",
            800 - 48 - 700,
            menuPositionY(anchorTop = 300, anchorBottom = 400, menuHeight = 700, windowHeight = 800, gap = 4, margin = 48),
        )
    }
}
