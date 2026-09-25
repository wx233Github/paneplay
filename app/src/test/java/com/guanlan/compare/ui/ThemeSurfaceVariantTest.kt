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
     * AMOLED 下页面底为纯黑，卡片只能靠 `outlineVariant` 边框区分。
     *
     * ⚠ 2026-09-25：AMOLED 的中性容器改由 `amoledCrushedNeutrals` 压向黑（见
     * `amoledNeutralsAreCrushedTowardBlackNotEqualToDark`）。本门只守「卡片可辨」这一
     * **真实意图**（边框差 + 卡片差），不锁具体色值，故压暗后依然成立。
     */
    @Test
    fun amoledCardBorderStaysVisibleOnPureBlack() {
        val s = scheme(ThemeMode.AMOLED)
        assertEquals("AMOLED 页面底必须是纯黑", 0f, s.background.red + s.background.green + s.background.blue, 0.001f)
        val gap = s.outlineVariant.blue - s.background.blue
        assertTrue("AMOLED 边框与底色亮度差 $gap 太小，卡片会消失", gap >= 8f / 255f)
        // 卡片与页面底的差也必须够（体面不再是纯黑，卡片是否可辨要单独守）
        fun lum(c: androidx.compose.ui.graphics.Color) = c.red + c.green + c.blue
        val cardGap = kotlin.math.abs(lum(s.surfaceContainerHigh) - lum(s.background))
        assertTrue(
            "AMOLED 卡片与页面底差 ${cardGap * 255} / 255 太小，卡片会看不见",
            cardGap >= 12f / 255f,
        )
    }

    /**
     * AMOLED 的中性容器阶梯**必须整体压向黑**，不能与深色档同值。
     *
     * ⚠ 为什么必须有这一条（2026-09-25 真机报障「AMOLED 没效果了」）：本文件里另外三条
     * 涉及 AMOLED 的断言**全都发现不了这个回归**——它们只查了 `background`、
     * `outlineVariant`、`surfaceContainerHigh`、`outline` 这几个色位。
     * 而 `material-kolor` 生成器的 `isAmoled = true` **只改
     * `background`/`surface`/`onSurface` 三个色位**，其余 7 个（`surfaceDim`/`surfaceBright`/
     * `surfaceContainerLowest`/`Low`/`Container`/`Highest`…）**与 DARK 逐位完全相同**。
     * 于是「整屏交给生成器」之后，卡片与分段底色仍是深灰（实测 `surfaceContainerHigh`
     * DARK 与 AMOLED 都是 `#2B292F`，差 0/255），AMOLED 看着就是深色档——
     * 用户肉眼一眼看出，上述断言却**全部照样通过**。这是典型的「门只覆盖了子集」缺口。
     *
     * 判据：逐色位比对 AMOLED 与 DARK，**每一个中性容器都必须明显更暗**（亮度差 ≥20/255）。
     * 反向实验：去掉 `colorSchemeFor` 里 `amoledCrushedNeutrals()` 的调用 →
     * 本门在全部 7 个色位上报红（实测）。
     */
    @Test
    fun amoledNeutralsAreCrushedTowardBlackNotEqualToDark() {
        // ⚠ 判据用「**通道和差**」而不是相对亮度差：这些色位被压到黑附近后，相对亮度
        // （WCAG 线性化）在极暗区几乎分辨不出来——实测 `surfaceContainerLowest`
        // DARK `#0F0D13` vs AMOLED `#010101` 的亮度差只有 **1.0/255**，
        // 但通道和差是 **44/255**（压暗了 ~93%），肉眼就是「黑了 vs 没黑」的天壤之别。
        // 用亮度差会让本门对最暗的那几档失效（曾依此写出一个假绿判据）。
        fun chanSum(c: androidx.compose.ui.graphics.Color) = (c.red + c.green + c.blue) * 255f

        val amoled = scheme(ThemeMode.AMOLED)
        val dark = scheme(ThemeMode.DARK)
        listOf(
            "surfaceContainerLowest" to (dark.surfaceContainerLowest to amoled.surfaceContainerLowest),
            "surfaceContainerLow" to (dark.surfaceContainerLow to amoled.surfaceContainerLow),
            "surfaceContainer" to (dark.surfaceContainer to amoled.surfaceContainer),
            "surfaceContainerHigh" to (dark.surfaceContainerHigh to amoled.surfaceContainerHigh),
            "surfaceContainerHighest" to (dark.surfaceContainerHighest to amoled.surfaceContainerHighest),
            "surfaceDim" to (dark.surfaceDim to amoled.surfaceDim),
            "surfaceBright" to (dark.surfaceBright to amoled.surfaceBright),
        ).forEach { (name, pair) ->
            val (d, a) = pair
            val gap = kotlin.math.abs(chanSum(d) - chanSum(a))
            assertTrue(
                "AMOLED 的 $name 必须比深色档明显更暗（通道和差 ≥20/255），" +
                    "否则 AMOLED 看着就是深色档。实际差 ${"%.1f".format(gap)}/255" +
                    "（DARK ${"%.1f".format(chanSum(d))} vs AMOLED ${"%.1f".format(chanSum(a))}）",
                gap >= 20f,
            )
        }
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
