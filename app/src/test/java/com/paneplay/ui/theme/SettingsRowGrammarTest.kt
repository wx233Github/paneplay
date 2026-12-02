/*
 * 设置页行语法（2026-11-12 用户拍板）：选择 / 开关 / 跳转三种行共用一套骨架、一枚箭头、一种选中标记。
 *
 * 为什么是源码门而不是界面门：这四条判据都「编译得过、界面也能跑」，只有把形态本身钉住才不回流 ——
 * 值放回右端、右件换回 ▾、图标忘在某一行、菜单缩回 112dp，四种都能在真机上看起来「只是不太对」。
 */
package com.paneplay.ui.theme

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.paneplay.hasSnippet

class SettingsRowGrammarTest {

    private val settings: String
        get() = File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText()

    private val menu: String
        get() = File("src/main/java/com/paneplay/ui/AppDropdownMenu.kt").readText()

    @Test
    fun theThreeRowTypesShareOneSkeleton() {
        val src = settings
        assertTrue("要有共用骨架", src.hasSnippet("private fun SettingsRow("))
        assertTrue("骨架里必须有图标槽", src.hasSnippet("SettingsRowIcon(icon)"))
        assertTrue("跳转行走共用骨架", src.hasSnippet("private fun SettingsLinkRow("))
        assertTrue("选择行走共用骨架", src.hasSnippet("private fun <T> SettingsPickerRow("))
        assertTrue("开关行走共用骨架", src.hasSnippet("private fun SettingsSwitchRow("))
        listOf("SettingsLinkRow(", "SettingsPickerRow(", "SettingsSwitchRow(").forEach { call ->
            assertTrue("$call 至少要有一处调用点，否则门就白钉了", src.contains(call))
        }
    }

    /**
     * 图标**必传**。
     *
     * 判据是「形参没有默认值」：有默认值就能悄悄少传一枚图标，而页面照常渲染；
     * 无默认值时漏传会直接编译失败，这里只负责挡住「给它加一个默认值」这条路。
     */
    @Test
    fun everyRowTakesAnIconWithoutADefault() {
        val src = settings
        assertFalse("图标形参不许有默认值（漏传必须编译失败）", src.hasSnippet("icon: ImageVector = "))
        assertTrue(
            "手势组的七行也要带图标（列表里逐项带，不靠行内再猜）",
            src.hasSnippet("private data class SettingsSwitchItem("),
        )
        assertTrue("手势组按带图标的列表渲染", src.hasSnippet("SettingsSwitchItem(Icons.Outlined.VolumeUp"))
    }

    /** 右件唯一：`›`。不再出现 `▾` —— 两种箭头并存时「有的转、有的不转」看起来像坏了一半。 */
    @Test
    fun theTrailingAffordanceIsAlwaysTheSameChevron() {
        val src = settings
        assertTrue("共用一枚 ›", src.hasSnippet("private fun SettingsRowChevron("))
        assertTrue(
            "用的必须是无圈/无旋转的向右箭头",
            src.hasSnippet("Icons.AutoMirrored.Filled.KeyboardArrowRight"),
        )
        assertFalse("不许再出现 ▾ 图标", src.hasSnippet("Icons.Filled.ArrowDropDown("))
        assertFalse("不许再有第二枚右箭头（ArrowForwardIos 时代的两套箭头）", src.hasSnippet("ArrowForwardIos"))
        assertTrue(
            "设置首页的组行也用同一枚",
            src.hasSnippet("SettingsRowChevron()"),
        )
    }

    /** 菜单里的选中一律单选圈（对勾只用在「已看完」这类状态标记上，两套语义不混）。 */
    @Test
    fun theMenuMarksTheSelectionWithARadio() {
        val src = settings
        assertTrue(src.hasSnippet("RadioButton(selected = isSelected, onClick = null)"))
        assertFalse(
            "设置页不该再出现对勾图标（对勾只用于播放列表的「已看完」状态）",
            src.hasSnippet("Icons.Outlined.Check"),
        )
    }

    /** 菜单最小宽度 200dp：112dp 排不下「单选圈 + 液态玻璃」，档位名会被挤成省略号。 */
    @Test
    fun theMenuIsWideEnoughForALevelName() {
        assertTrue("菜单最小宽度是 200dp", menu.hasSnippet("internal val MinMenuWidth = 200.dp"))
    }

    /** 行的几何只有一套：图标 24 / 内边距 h16·v10 / 图标与文字间距 12。 */
    @Test
    fun theRowGeometryHasASingleSource() {
        val src = settings
        listOf(
            "private val SettingsRowIconSize = 24.dp",
            "private val SettingsRowIconGap = 12.dp",
        ).forEach { assertTrue("缺少 $it", src.contains(it)) }
        // 行内不许再叠一层内边距：段的 16/12 是唯一来源（叠了就是 32dp 缩进 + 88dp 段高）
        assertFalse("行自己不许加 padding", src.hasSnippet("SettingsRowHorizontalPadding"))
    }
}
