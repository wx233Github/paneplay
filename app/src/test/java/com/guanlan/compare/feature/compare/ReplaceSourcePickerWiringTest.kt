package com.guanlan.compare.feature.compare

import com.guanlan.compare.stripComments
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「更换该路视频」入口的接线门（源码扫描）。
 *
 * 锁两件事：
 * 1. 点击「更换该路视频」不再直接拉起系统文件选择器，而是先弹视频库选择面板
 *    （`replacePickerIndex = idx`）；
 * 2. 面板里有「从文件管理器选择」入口，且列表用视频库缩略图渲染。
 *
 * 这些是编译器管不到的接线（漏一根线仍能编译通过、但功能失效），故用源码门兜住。
 */
class ReplaceSourcePickerWiringTest {

    private fun read(path: String) = File("src/main/java/com/guanlan/compare/$path").readText()

    private val mainActivity by lazy { stripComments(read("MainActivity.kt")) }
    private val sheet by lazy { stripComments(read("feature/compare/ReplaceSourceSheet.kt")) }
    private val settingsDialog by lazy {
        stripComments(File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText())
    }
    private val tierEnum by lazy {
        stripComments(File("src/main/java/com/guanlan/compare/settings/ReplaceSourceTier.kt").readText())
    }

    @Test
    fun replaceEntryOpensLibrarySheetInsteadOfSystemPickerDirectly() {
        assertTrue(
            "更换入口应先设置 replacePickerIndex 弹面板",
            mainActivity.contains("if (idx in selectedUris.indices) replacePickerIndex = idx"),
        )
        assertTrue(
            "MainActivity 应渲染 ReplaceSourceSheet",
            mainActivity.contains("ReplaceSourceSheet("),
        )
        assertTrue(
            "replacePickerIndex 需是 state，变更才能触发重组",
            mainActivity.contains("replacePickerIndex by mutableStateOf<Int?>(null)"),
        )
    }

    @Test
    fun sheetHasFileManagerEntryAndLibraryList() {
        assertTrue(sheet.contains("onOpenFileManager"))
        assertTrue(sheet.contains("从文件管理器选择"))
        assertTrue("列表用视频库缩略图", sheet.contains("LibraryVideoThumbnail("))
    }

    /**
     * 三档「更换视频面板」设置接线（用户 2026-11-22）：
     * 设置里用下拉选择、默认最基础档、宿主持久化并把档位传进面板、面板按档位长出对应功能。
     */
    @Test
    fun tierSettingDrivesPanelFeatures() {
        assertTrue(
            "设置页应有「更换视频面板」选择行，选项来自 ReplaceSourceTier.entries",
            settingsDialog.contains("更换视频面板") && settingsDialog.contains("ReplaceSourceTier.entries"),
        )
        assertTrue(
            "默认档必须是 BASIC（前三个）",
            tierEnum.contains("?: BASIC"),
        )
        assertTrue(
            "宿主应把档位持久化",
            mainActivity.contains("settingsPrefs.setReplaceSourceTier("),
        )
        assertTrue(
            "宿主应把档位传给面板",
            mainActivity.contains("tier = replaceSourceTierState"),
        )
        assertTrue("基础档：文件名清洗", sheet.contains("cleanDisplayName("))
        assertTrue("基础档：已占用标注", sheet.contains("已用于第"))
        assertTrue("中等档：分辨率", sheet.contains("resolutionLabel("))
        assertTrue("排序为下拉而非整行 chip", sheet.contains("AppDropdownMenu(") && sheet.contains("Icons.Default.Sort"))
        assertTrue("筛选 chip 横向可滚动，避免挤压排序", sheet.contains("horizontalScroll(rememberScrollState())"))
        assertTrue("更进一步档：行尾＋添加到空槽", sheet.contains("添加到空槽") && sheet.contains("onAddToEmptySlot"))
        assertTrue("宿主提供「加到空槽」并复用既有落槽逻辑", mainActivity.contains("fun addVideoToEmptySlot(uri: Uri)") && mainActivity.contains("onAddToEmptySlot = if ("))
    }

    /**
     * 方案 C（用户 2026-11-22 选定）：筛选只剩「全部/收藏」、排序带 A-Z 方向切换、
     * 行尾不再挂「＋」（占列表文字宽度），改为「点行选中 + 底部动作条」执行。
     */
    @Test
    fun schemeCUsesSelectionAndBottomActionBar() {
        assertTrue("筛选选项含「收藏」", sheet.contains("收藏"))
        assertTrue("收藏筛选按 favoriteKeyOf 判定", sheet.contains("favoriteKeyOf("))
        assertTrue("排序有方向切换", sheet.contains("directionLabel(") && sheet.contains("A→Z"))
        assertTrue(
            "点行只是选中（selected 状态 + onSelect）",
            sheet.contains("var selected by remember") && sheet.contains("onSelect = { selected = it }"),
        )
        assertTrue(
            "底部固定动作条：footer + 两个按钮",
            sheet.contains("footer = {") && sheet.contains("FilledTonalButton(") && sheet.contains("替换到第"),
        )
        assertTrue("行尾不再挂蓝色＋图标", !sheet.contains("Icons.Default.Add"))
        assertTrue(
            "宿主传路号与收藏键",
            mainActivity.contains("slotNumber = replaceIdx + 1") && mainActivity.contains("favoriteKeys = homeFavorites"),
        )
    }
}
