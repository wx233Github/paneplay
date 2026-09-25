package com.guanlan.compare.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
/**
 * 主题对比度门（WCAG 2.1）。
 *
 * 为什么需要它：这两组 token 的对比度**只能算出来，看不出来**——
 * 浅色 `onSurfaceVariant` 原值 `#5F6368` 对容器是 **4.41:1**（门槛 4.5，差一点点，肉眼无感）；
 * `outline` 四套对容器只有 **1.30~2.00:1**（门槛 3），而它是 Switch 关态描边与输入框外框的
 * 唯一来源——不达标的后果是「控件边界看不清」，不是「不够好看」。
 *
 * 判据取自需求（可读性与控件可辨识），不是从实现反推：
 *  · 正文/次要文字 → 4.5:1
 *  · 识别控件所必需的图形（`outline`）→ 3:1
 *
 * 门直接读**真实的 `ColorScheme`** 现算，不解析源码：改了 token 但忘了算对比度时它就会红。
 */
class ThemeContrastTest {
    private fun channel(v: Float): Double {
        val x = v.toDouble()
        return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4)
    }

    private fun luminance(c: Color): Double =
        0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** 前景色实际会落在哪些底色上（各档容器 + 页面底）。 */
    private fun surfaces(s: ColorScheme): List<Pair<String, Color>> = listOf(
        "surface" to s.surface,
        "surfaceContainerLowest" to s.surfaceContainerLowest,
        "surfaceContainerLow" to s.surfaceContainerLow,
        "surfaceContainer" to s.surfaceContainer,
        "surfaceContainerHigh" to s.surfaceContainerHigh,
        "surfaceContainerHighest" to s.surfaceContainerHighest,
        "surfaceDim" to s.surfaceDim,
        "background" to s.background,
    )

    /**
     * 四档 × **全部 8 个种子色** 的配色。
     *
     * 为什么从「只有紫种子」扩到全色相：整套色阶现在由种子生成（联动），对比度成了
     * **种子的函数**——只测紫种子时，黄/橙这些极亮或极暗的色相若掉到门槛以下不会被发现。
     */
    private fun schemes(): List<Pair<String, ColorScheme>> = buildList {
        ThemeMode.entries.filter { it != ThemeMode.SYSTEM }.forEach { mode ->
            ToneSeed.entries.forEach { tone ->
                add(
                    "$mode/${tone.label}" to colorSchemeFor(
                        seed = tone.seedColor(),
                        themeMode = mode,
                        systemDark = false,
                    ),
                )
            }
        }
    }

    /** 取**最低**的那一档底色断言——前景色在它上面最不清楚。 */
    private fun assertMin(label: String, scheme: ColorScheme, fg: Color, min: Double) {
        val worst = surfaces(scheme).minBy { contrast(fg, it.second) }
        val ratio = contrast(fg, worst.second)
        assertTrue(
            "$label 对 ${worst.first} 只有 %.2f:1，低于门槛 %.1f".format(ratio, min),
            ratio >= min,
        )
    }

    @Test
    fun secondaryTextMeetsBodyContrast() {
        schemes().forEach { (name, s) ->
            assertMin("$name onSurfaceVariant", s, s.onSurfaceVariant, 4.5)
        }
    }

    @Test
    fun outlineMeetsComponentBoundaryContrast() {
        schemes().forEach { (name, s) ->
            assertMin("$name outline", s, s.outline, 3.0)
        }
    }
}
