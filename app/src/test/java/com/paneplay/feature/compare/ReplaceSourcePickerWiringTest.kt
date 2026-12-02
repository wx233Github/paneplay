package com.paneplay.feature.compare

import com.paneplay.stripComments
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import com.paneplay.hasSnippet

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

    private fun read(path: String) = File("src/main/java/com/paneplay/$path").readText()

    private val mainActivity by lazy { stripComments(read("MainActivity.kt")) }
    private val sheet by lazy { stripComments(read("feature/compare/ReplaceSourceSheet.kt")) }
    private val settingsDialog by lazy {
        stripComments(File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText())
    }
    private val tierEnum by lazy {
        stripComments(File("src/main/java/com/paneplay/settings/ReplaceSourceTier.kt").readText())
    }
    private val bottomPanel by lazy {
        stripComments(File("src/main/java/com/paneplay/ui/glass/BottomPanel.kt").readText())
    }

    @Test
    fun replaceEntryOpensLibrarySheetInsteadOfSystemPickerDirectly() {
        assertTrue(
            "更换入口应先设置 replacePickerIndex 弹面板",
            mainActivity.hasSnippet("if (idx in selectedUris.indices) replacePickerIndex = idx"),
        )
        assertTrue(
            "MainActivity 应渲染 ReplaceSourceSheet",
            mainActivity.hasSnippet("ReplaceSourceSheet("),
        )
        assertTrue(
            "replacePickerIndex 需是 state，变更才能触发重组",
            mainActivity.hasSnippet("replacePickerIndex by mutableStateOf<Int?>(null)"),
        )
    }

    @Test
    fun sheetHasFileManagerEntryAndLibraryList() {
        assertTrue(sheet.hasSnippet("onOpenFileManager"))
        assertTrue(sheet.hasSnippet("从文件管理器选择"))
        assertTrue("列表用视频库缩略图", sheet.hasSnippet("LibraryVideoThumbnail("))
    }

    /**
     * 三档「更换视频面板」设置接线（用户 2026-11-22）：
     * 设置里用下拉选择、默认最基础档、宿主持久化并把档位传进面板、面板按档位长出对应功能。
     */
    @Test
    fun tierIsFixedToAdvancedWithoutSetting() {
        // 用户 2026-11-22：移除媒体库里的「更换视频面板」设置项，默认固定为「更进一步」。
        assertTrue("设置页不再出现「更换视频面板」选择行", !settingsDialog.hasSnippet("更换视频面板"))
        assertTrue("宿主固定为 ADVANCED", mainActivity.hasSnippet("mutableStateOf(ReplaceSourceTier.ADVANCED)"))
        assertTrue("档位枚举仍有 ADVANCED", tierEnum.hasSnippet("ADVANCED"))
        assertTrue("宿主把档位传给面板", mainActivity.hasSnippet("tier = replaceSourceTierState"))
        assertTrue("文件名清洗", sheet.hasSnippet("cleanDisplayName("))
        assertTrue("已占用标注", sheet.hasSnippet("已用于第"))
        assertTrue("分辨率（中等档起）", sheet.hasSnippet("resolutionLabel("))
        assertTrue("更进一步档：行尾＋加空槽", sheet.hasSnippet("onAddToEmptySlot"))
        assertTrue("排序为下拉而非整行 chip", sheet.hasSnippet("AppDropdownMenu(") && sheet.hasSnippet("Icons.Default.Sort"))
        assertTrue("筛选 chip 横向可滚动，避免挤压排序", sheet.hasSnippet("horizontalScroll(rememberScrollState())"))
        assertTrue("更进一步档：行尾＋添加到空槽", sheet.hasSnippet("添加到空槽") && sheet.hasSnippet("onAddToEmptySlot"))
        assertTrue("宿主提供「加到空槽」并复用既有落槽逻辑", mainActivity.hasSnippet("fun addVideoToEmptySlot(uri: Uri)") && mainActivity.hasSnippet("onAddToEmptySlot = if ("))
    }

    /**
     * 方案 C（用户 2026-11-22 选定）：筛选只剩「全部/收藏」、排序带 A-Z 方向切换、
     * 行尾不再挂「＋」（占列表文字宽度），改为「点行选中 + 底部动作条」执行。
     */
    @Test
    fun schemeCUsesSelectionAndBottomActionBar() {
        assertTrue("筛选选项含「收藏」", sheet.hasSnippet("收藏"))
        assertTrue("收藏筛选按 favoriteKeyOf 判定", sheet.hasSnippet("favoriteKeyOf("))
        assertTrue("排序有方向切换", sheet.hasSnippet("directionLabel(") && sheet.hasSnippet("A→Z"))
        assertTrue(
            "点行只是选中，且再点同一行可取消选中（selected 状态 + onSelect toggle）",
            sheet.hasSnippet("var selected by remember") &&
                sheet.hasSnippet("onSelect = { v -> selected = if (selected?.uri == v.uri) null else v }"),
        )
        assertTrue(
            "底部动作条只在选中时浮出（footer = footerAction）+ 两个按钮",
            sheet.hasSnippet("footer = footerAction") && sheet.hasSnippet("FilledTonalButton(") && sheet.hasSnippet("替换到第"),
        )
        assertTrue("行尾不再挂蓝色＋图标", !sheet.hasSnippet("Icons.Default.Add"))
        assertTrue(
            "宿主传路号与收藏键",
            mainActivity.hasSnippet("slotNumber = replaceIdx + 1") && mainActivity.hasSnippet("favoriteKeys = homeFavorites"),
        )
    }

    /**
     * 性能/滚动回归门（用户 2026-11-22 报「打开更换视频、切筛选/排序都很慢」）：
     * 列表必须虚拟化（LazyColumn），不能再 `forEach` 同步组合全部行；外壳须 `scrollable = false`
     * 让 LazyColumn 以 weight 占高（否则 footer 被顶出、行高受限）；搜索框须是列表第一项（随列表
     * 上滑滚出顶部＝收拢到顶栏）、筛选/排序须 stickyHeader 常驻。
     */
    @Test
    fun panelListIsVirtualizedAndSearchCollapsesIntoTopBar() {
        assertTrue("列表用 LazyColumn 虚拟化", sheet.hasSnippet("LazyColumn("))
        assertTrue("行用 items(...) 惰性生成", sheet.hasSnippet("items(visible"))
        assertTrue("不再同步组合全部行", !sheet.hasSnippet(".forEach { video ->"))
        assertTrue("搜索框在固定头部（不随列表滚走，点按不再先回顶部）", sheet.hasSnippet("header = {") && sheet.hasSnippet("TextField("))
        assertTrue(
            "搜索栏按滚动跟手收拢（FolkPatch 式：NestedScrollConnection + 比例裁剪，不是一滑就没）",
            sheet.hasSnippet("nestedScroll(searchScrollConnection)") &&
                sheet.hasSnippet("collapseWithSearchFraction(") &&
                sheet.hasSnippet("searchExpandedFraction") &&
                sheet.hasSnippet("PanelSearchScroll("),
        )
        assertTrue("筛选/排序同在固定头部", sheet.hasSnippet("FilterChip("))
        assertTrue("外壳不自带纵向滚动，交给 LazyColumn", sheet.hasSnippet("scrollable = false"))
        assertTrue("面板内容不再包 verticalScroll", !sheet.hasSnippet("verticalScroll("))
        assertTrue("BottomPanel 按 scrollable 分支决定是否套滚动容器", bottomPanel.hasSnippet("if (scrollable) {"))
    }
}
