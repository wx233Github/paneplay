package com.guanlan.compare.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 菜单边距的**位移量**判据：只在会贴边时才左移（用户 2026-10-19 拍板）。
 *
 * 为什么必须有：写成恒移 16dp 时「离边很远」那几档照样绿，而它们正是用户不接受的那部分
 * （上一版就是恒移，把解码方式那种居中菜单也一起挪了）。
 * 数值口径：1080px 屏、16dp 边距 = 48px（3x 密度）。
 */
class AppDropdownMenuShiftTest {

    private fun shift(anchorLeftPx: Int, contentWidthPx: Int) =
        menuShiftPx(
            anchorLeftPx = anchorLeftPx,
            contentWidthPx = contentWidthPx,
            screenWidthPx = 1080,
            edgeMarginPx = 48,
        )

    @Test
    fun menusFarFromTheEdgeDoNotMove() {
        assertEquals("离右边很远（100+300=400 < 1032）必须一动不动", 0, shift(100, 300))
        assertEquals("右边缘正好在 1032（= 屏宽 − 16dp）也不用移", 0, shift(732, 300))
    }

    @Test
    fun onlyTheOverflowIsShifted() {
        // 倍速菜单那一档：锚点 790 + 宽 310 = 1100，M3 会把它压到屏幕内（右边缘 1080）
        assertEquals("超出 16dp 边距多少就移多少（不能多移）", 48, shift(790, 310))
    }

    @Test
    fun clampedMenusStillGetTheirMargin() {
        // ⋮ 菜单那一档：锚点 960 + 宽 415 = 1375，M3 会夹到屏幕内 → 右边缘仍按 1080 算
        assertEquals("已被夹紧的菜单也要补到 16dp", 48, shift(960, 415))
    }

    @Test
    fun unknownContentWidthMovesNothing() {
        assertEquals("还没量到内容宽时不能瞎移", 0, shift(1000, 0))
    }
}
