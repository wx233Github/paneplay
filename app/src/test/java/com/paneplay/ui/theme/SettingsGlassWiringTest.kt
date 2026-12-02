package com.paneplay.ui.theme

import com.paneplay.hasSnippet
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 「玻璃质感」总档的接线门（用户 2026-11-11：四处三选一收成一个总档 + 一个按位置覆盖）。
 *
 * 为什么必须是源码门而不是行为门：这段缺陷的形态是「界面看起来对、某一处没跟着走」——
 * 总档改了但某一路档位没写、或只写了新键没写四个旧键（重启后总档被旧值推回去）。
 * 这几种都编译得过、也都能点，只有把「四处都写、五个键都落盘」写成判据才分得出两态。
 */
class SettingsGlassWiringTest {
    private val main = File("src/main/java/com/paneplay/MainActivity.kt").readText()
    private val settings = File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText()
    private val home = File("src/main/java/com/paneplay/feature/home/HomeScreen.kt").readText()

    @Test
    fun theGlassLevelMovesEverySurfaceAndPersistsEveryKey() {
        val start = main.indexOf("private fun applyGlassLevel(")
        assertTrue("总档的落点必须是一个函数（applyGlassLevel）", start > 0)
        val body = main.substring(start, main.indexOf("\n    }\n", start))
        listOf(
            "toolbarGlassMode = level.toToolbarGlassMode()",
            "panelGlassMode = level.toPanelGlassMode()",
            "sliderGlassMode = level.toSliderGlassMode()",
            "bottomBarStyle = level.toBottomBarStyle()",
        ).forEach { assertTrue("总档必须同时改四处，缺：$it", body.contains(it)) }
        listOf(
            "putString(GLASS_LEVEL_KEY",
            "putString(TOOLBAR_GLASS_MODE_KEY",
            "putString(PANEL_GLASS_KEY",
            "putString(SLIDER_GLASS_KEY",
            "putString(BOTTOM_BAR_STYLE_KEY",
        ).forEach { assertTrue("总档必须把五个键一起落盘，缺：$it", body.contains(it)) }
        assertTrue(
            "覆盖开关要单独落盘（否则重启后总档与四处的关系会错）",
            main.hasSnippet("putBoolean(GLASS_OVERRIDE_KEY, enabled)"),
        )
    }

    @Test
    fun theAppearancePageShowsOneLevelDropDownInsteadOfFourChoiceRows() {
        assertTrue("总档要走共用的选择行（SettingsPickerRow）", settings.hasSnippet("SettingsPickerRow("))
        assertTrue("总档的标题是「玻璃质感」", settings.hasSnippet("\"玻璃质感\""))
        assertTrue("覆盖开关要有自己的行", settings.hasSnippet("\"按位置覆盖\""))
        listOf("\"工具栏观感\"", "\"面板观感\"", "\"滑块条观感\"", "\"底栏观感\"").forEach {
            assertFalse("四处并列的三选一已被总档取代，不该再有 $it", settings.contains(it))
        }
        // 覆盖关闭时那四行不出现：段数必须随开关变化（写死 3 或写死 7 都会让圆角/序号错）
        assertTrue(
            "段数要随覆盖开关变化",
            settings.hasSnippet("val overrideRows = if (glassOverrideEnabled) 4 else 0") &&
                settings.hasSnippet("val topBarRows = 1") &&
                settings.hasSnippet("val interfaceSegmentCount = 3 + overrideRows + topBarRows"),
        )
    }

    @Test
    fun theFloatingDockIsSixtyFourTallWithEightDpMargins() {
        assertTrue(
            "悬浮胶囊外间距上下 8dp（64+8+8=80，与停靠档同重）",
            home.hasSnippet(".padding(horizontal = 16.dp, vertical = 8.dp)"),
        )
        assertTrue(
            "胶囊内容边距 6dp",
            home.hasSnippet("PaddingValues(horizontal = 8.dp, vertical = 6.dp)"),
        )
    }
}
