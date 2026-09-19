package com.guanlan.compare.ui

import androidx.compose.material3.ColorScheme
import com.guanlan.compare.ui.theme.ToneSeed
import com.guanlan.compare.ui.theme.ThemeMode
import com.guanlan.compare.ui.theme.colorSchemeFor
import com.guanlan.compare.ui.theme.seedColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 四套 surface 中性色阶（浅色 / 奶油 / 深色 / 纯黑）的机器判据。
 *
 * 这些约束都是「改 hex 时无声破坏、只有真机看图才发现」的类型，所以放在门里：
 * 奶油色是否真的偏暖、AMOLED 卡片边框是否真的看得见、各档底色是否真的互不相同。
 */
class ThemeSurfaceVariantTest {

    private fun scheme(mode: ThemeMode): ColorScheme =
        colorSchemeFor(ToneSeed.PURPLE.seedColor(), mode, systemDark = false)

    /** 五档必须有四套不同底色——写错 copy 参数会让某两档悄悄变成同一个颜色。 */
    @Test
    fun eachModeHasItsOwnSurfaceColor() {
        val light = scheme(ThemeMode.LIGHT).background
        val cream = scheme(ThemeMode.CREAM).background
        val dark = scheme(ThemeMode.DARK).background
        val amoled = scheme(ThemeMode.AMOLED).background
        assertEquals("AMOLED 必须是纯黑", 0f, amoled.red + amoled.green + amoled.blue, 0.001f)
        assertEquals("跟随系统在浅色系统下应等于浅色档", light, scheme(ThemeMode.SYSTEM).background)
        val distinct = setOf(light, cream, dark, amoled)
        assertEquals("四套底色必须互不相同", 4, distinct.size)
    }

    /** 奶油色是暖白：R ≥ G ≥ B 且 R-B 有可感知的间隔（只调亮度会掉进「发灰」而不是「发暖」）。 */
    @Test
    fun creamySurfaceIsWarm() {
        val bg = scheme(ThemeMode.CREAM).background
        assertTrue("奶油底色应 R ≥ G ≥ B", bg.red >= bg.green && bg.green >= bg.blue)
        assertTrue("奶油底色的暖调差应 ≥ 3/255", bg.red - bg.blue >= 3f / 255f)
    }

    /**
     * AMOLED 下页面底与卡片体面同为纯黑，卡片只能靠 `outlineVariant` 边框区分。
     * 边框与底色的亮度差必须够用（实测阈值取 8/255——低于这个数在纯黑上基本看不出来，
     * 项目里大量卡片用「Lowest 体面 + outlineVariant 边框」这一组合）。
     */
    @Test
    fun amoledCardBorderStaysVisibleOnPureBlack() {
        val s = scheme(ThemeMode.AMOLED)
        assertEquals("体面与页面底同为纯黑是 AMOLED 的设计前提", s.background, s.surfaceContainerLowest)
        val gap = s.outlineVariant.blue - s.background.blue
        assertTrue("AMOLED 边框与底色亮度差 $gap 太小，卡片会消失", gap >= 8f / 255f)
    }

    /**
     * 卡片（`surfaceContainerHigh`，设置页分段与工具条胶囊都用它）必须与页面底拉开可感知亮度差。
     * 参考实现 omni 原值是 `#F8F9FA` 页 / `#F1F3F4` 卡（差 7/255），直接搬过来卡片在
     * 本项目里等于看不见——这条是被 `SettingsSegmentGeometryTest` 实测变红后才补上的。
     */
    @Test
    fun cardColorSeparatesFromPageBackground() {
        ThemeMode.entries.forEach { mode ->
            val s = scheme(mode)
            fun lum(c: androidx.compose.ui.graphics.Color) = c.red + c.green + c.blue
            val gap = kotlin.math.abs(lum(s.surfaceContainerHigh) - lum(s.background))
            assertTrue(
                "$mode 的卡片色与页面底亮度差 ${gap * 255} / 255 太小，卡片会看不出来",
                gap >= 12f / 255f,
            )
        }
    }

    /**
     * 描边色必须与最高一档容器色拉开亮度差。
     *
     * `Switch` 关态的 track/thumb 描边、`DropdownMenu` 外框都取 `outline`，而它们常压在
     * `surfaceContainerHighest` 上；两者同值时关态开关**整个看不见**（真机报障
     * 「浅色的关闭下按钮看不出来可点击」）。参考实现 omni 的浅色 `outline = #DADCE0`
     * 恰好与本项目拉伸后的 `Highest` 撞值（差 0/255），所以这条不能只靠「抄原值」。
     */
    @Test
    fun outlineSeparatesFromHighestContainer() {
        ThemeMode.entries.forEach { mode ->
            val s = scheme(mode)
            fun lum(c: androidx.compose.ui.graphics.Color) = c.red + c.green + c.blue
            val gap = kotlin.math.abs(lum(s.outline) - lum(s.surfaceContainerHighest))
            assertTrue(
                "$mode 的 outline 与 surfaceContainerHighest 亮度差 ${gap * 255 / 3} / 255 太小，控件轮廓会消失",
                gap / 3f >= 12f / 255f,
            )
        }
    }

    /** 页面底与 surface 必须同色：`Scaffold` 用 `background`、顶栏用 `surface`，不同值会出现顶部色带。 */
    @Test
    fun topBarMatchesPageBackground() {
        ThemeMode.entries.forEach { mode ->
            val s = scheme(mode)
            assertEquals("$mode 的 surface 与 background 不同色，顶栏会出现一条色带", s.background, s.surface)
        }
    }

    /** 每档内部层级自洽：Lowest < Low < Container < High < Highest（浅色系往深走、深色系往亮走）。 */
    @Test
    fun containerLadderIsMonotonic() {
        ThemeMode.entries.forEach { mode ->
            val s = scheme(mode)
            val ladder = listOf(
                s.surfaceContainerLowest, s.surfaceContainerLow, s.surfaceContainer,
                s.surfaceContainerHigh, s.surfaceContainerHighest,
            )
            val lum = ladder.map { it.red + it.green + it.blue }
            val ascending = lum.zipWithNext { a, b -> b >= a }.all { it }
            val descending = lum.zipWithNext { a, b -> b <= a }.all { it }
            assertTrue("$mode 的容器色阶既非递增也非递减：$lum", ascending || descending)
        }
    }
}
