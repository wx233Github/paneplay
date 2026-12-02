package com.paneplay.feature.home

import com.paneplay.stripComments
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.paneplay.hasSnippet

/**
 * 「删除 / 重命名 / 回顶 / 16dp 基线」这四件事的**接线门**（源码级）。
 *
 * 它们都跨了 2~3 个文件（界面 → 宿主 → ContentResolver），而编译器只能保证"参数传了"：
 * - 菜单里放的是不是真的 `onDeleteVideos`（还是又退化成只弹个提示）；
 * - 30+ 有没有真的走系统确认（去掉 `createDeleteRequest` 照样编译，只是变成静默删除）；
 * - 改名后有没有迁移收藏身份（少了它，收藏会变成一条点不开的僵尸记录）；
 * - 高亮之外有没有真的回顶（少了它，新增行在屏幕上方时用户什么都看不到）。
 *
 * 反向实验见各 message。
 */
class MediaActionsWiringTest {
    private val home = stripComments(File("src/main/java/com/paneplay/feature/home/HomeScreen.kt").readText())
    private val main = stripComments(File("src/main/java/com/paneplay/MainActivity.kt").readText())
    private val library = stripComments(File("src/main/java/com/paneplay/feature/home/VideoLibraryTab.kt").readText())
    private val tree = stripComments(File("src/main/java/com/paneplay/feature/home/FolderTreeList.kt").readText())
    private val dialog = File("src/main/java/com/paneplay/feature/home/RenameVideoDialog.kt").readText()
    private val favorite = stripComments(File("src/main/java/com/paneplay/session/FavoriteStore.kt").readText())
    private val sheet = stripComments(File("src/main/java/com/paneplay/feature/home/FolderScopeSheet.kt").readText())

    @Test
    fun selectionBarPutsTheExitOnTheLeftAndTheMediaActionsInTheMenu() {
        // 退出选择从动作区挪到**最左**（导航位），原位置换成 ⋮ 菜单
        assertTrue(
            "退出选择必须挂在顶栏 navigationIcon 上（用户 2026-10：把 ✕ 移到最左）",
            home.hasSnippet("navigationIcon = {"),
        )
        // 2026-11-15 起三种形态**共用同一台** `HomeTopBar`：✕ 在 `navigationIcon` 槽（天然最左），
        // ⋮ 在 `actions` 槽。判据从「同一分支里的先后」升级成「各自在哪个槽里」——
        // 槽位就是位置语义本身，比字符串先后更能钉住「最左 = 导航位」。
        val navSlot = home.indexOf("navigationIcon = {")
        assertTrue("顶栏必须有导航槽（✕ 排在这里 = 最左）", navSlot > 0)
        val titleSlot = home.indexOf("title = {", navSlot)
        val actionsSlot = home.indexOf("actions = {", titleSlot)
        assertTrue("顶栏必须有标题槽与动作槽", titleSlot > navSlot && actionsSlot > titleSlot)
        // 2026-11-16 起 ✕ 外面包了一层 `SelectionExitButton`（它自己展开/收起，时长与页头其余内容同源），
        // 所以导航槽里认的是这个调用点，`Icons.Default.Close` 只出现在它的实现里。
        val exitAt = home.indexOf("SelectionExitButton(", navSlot)
        val moreAt = home.indexOf("Icons.Default.MoreVert", actionsSlot)
        assertTrue("选择态里必须有 ✕ 与 ⋮ 两个入口", exitAt > navSlot && moreAt > actionsSlot)
        assertTrue(
            "✕ 必须挂在导航槽里（最左 = 导航位），不许退回动作区最右侧",
            exitAt < titleSlot,
        )
        assertTrue(
            "✕ 的画法收在帮助函数里（导航槽只调用它；另一处 Close 是搜索态动作区那个 ✕）",
            home.indexOf("Icons.Default.Close", home.indexOf("private fun SelectionExitButton(")) > 0,
        )
        assertTrue(
            "菜单里必须有「删除 N 个项目」（数量由选中数算，不写死）",
            home.hasSnippet("删除 \${selectedVideos.size} 个项目"),
        )
        assertTrue("菜单里必须有「重命名」", home.hasSnippet("\"重命名\""))
        assertTrue(
            "重命名只对单选开放（多选时「这条」指代不明）",
            home.hasSnippet("enabled = !partialAccess && selectedVideos.size == 1"),
        )
        assertTrue(
            "两个动作都受部分授权限制",
            home.hasSnippet("enabled = !partialAccess"),
        )
        assertTrue(
            "部分授权时必须给出去授权的出口（否则置灰后无路可走）",
            home.hasSnippet("当前只授权了部分视频，无法修改") &&
                home.hasSnippet("libraryCallbacks.onRequestPermission()"),
        )
        // 改名对话框由本页渲染，同目录兄弟名作为重名判据
        assertTrue("必须渲染改名对话框", home.hasSnippet("RenameVideoDialog("))
        assertTrue(
            "重名判据只在同一目录内比较",
            home.hasSnippet("it.folderPath == target.folderPath && it.uri != target.uri"),
        )
    }

    @Test
    fun deletingConfirmsInTheAppAndSkipsTheSystemPromptWhenAllowed() {
        // 用户 2026-10-30 拍板「乙」：先在应用内用 M3 确认框问一次；有「所有文件访问」时直接删，
        // 不再叠一次系统弹窗（那是权限不足时的回退，不是主路径）。
        assertTrue(
            "删除前必须先弹应用内 M3 确认框（改回直接删 = 用户要求被悄悄回退）",
            home.hasSnippet("DeleteVideosDialog(") && home.hasSnippet("onDeleteVideos(targets)"),
        )
        assertTrue(
            "确认框拿的是点菜单那一刻的选中集（渲染时重算会跟用户看到的不是同一批）",
            home.hasSnippet("deleteTargets = selectedVideos"),
        )
        assertTrue(
            "有『所有文件访问』或 API 29 时直接删，不再弹系统框（分档在 performVideoDeletion 里，入参是暂存批次）",
            main.hasSnippet("if (AllFilesAccess.isGranted(this) || Build.VERSION.SDK_INT < Build.VERSION_CODES.R)") &&
                main.hasSnippet("deleteVideosWithoutPrompt(staged)"),
        )
        assertTrue(
            "没有那个权限才回退系统确认（API 30+ 的 createDeleteRequest）",
            main.hasSnippet("MediaStore.createDeleteRequest(contentResolver, uris)"),
        )
        assertTrue(
            "确认回调要按 resultCode 判，用户取消时不能当成删成功",
            main.hasSnippet("result.resultCode == android.app.Activity.RESULT_OK"),
        )
        assertTrue(
            "直接删的落地点是 VideoFileEditor.delete，且失败要给出可执行的下一步",
            main.hasSnippet("VideoFileEditor.delete(contentResolver, uris)") &&
                main.hasSnippet("删除失败，请在系统相册里删除"),
        )
        assertTrue(
            "删成功后只做**静默对账**（refreshLibrary(showIndicator = false)）：" +
                "行在确认那一刻就被乐观移除了，这里再亮转圈会让「已删完」看起来还没完",
            main.hasSnippet("refreshLibrary(showIndicator = false)") &&
                run {
                    val from = main.indexOf("private fun deleteVideosWithoutPrompt(")
                    assertTrue("删除落地函数必须还在（本门锚点）", from > 0)
                    val directDelete = main.substring(from, main.indexOf("private val deleteVideosLauncher", from))
                    Regex("refreshLibrary\\(\\)").findAll(directDelete).count() == 0
                },
        )
        assertTrue(
            "删完的提示不再走 statusMessage：撤销窗口期间由 Snackbar「已删除 N 个视频 · 撤销」承担，" +
                "宿主只负责下发 videoDeleteNotice（提示文案在 HomeScreen 里拼）",
            main.hasSnippet("videoDeleteNotice = VideoDeleteNotice(") &&
                !main.hasSnippet("\"已删除 \$count 个视频\""),
        )
    }

    @Test
    fun scopePageTogglesOnlyFromTheCheckboxAndKeepsTheClearingButtonVisible() {
        // 用户 2026-10-30：「只有打勾框是勾选，其他为展开/收起」+「清除按键不显眼」
        assertTrue(
            "整行点击必须只做展开/收起（改回 toggle = 用户明确否掉的交互）",
            sheet.hasSnippet("val expandToggle: () -> Unit = {") &&
                sheet.hasSnippet("onClick = expandToggle,") &&
                sheet.hasSnippet("onArrowClick = expandToggle,"),
        )
        assertTrue("勾选项必须是三态（才能表达「被上级包含」）", sheet.hasSnippet("TriStateCheckbox("))
        assertTrue(
            "祖先已勾的判定必须在页内可算（子集合只含根路径时父目录清不掉整棵子树）",
            sheet.hasSnippet("LibraryFolderTree.allPaths(tree)"),
        )
        assertTrue(
            "清除按钮要带底色（裸 IconButton 与标题同色同重，读起来像装饰）",
            sheet.hasSnippet("FilledTonalIconButton(") &&
                sheet.hasSnippet("清除勾选"),
        )
    }

    @Test
    fun renameChangesTheRealFileAndMigratesTheFavoriteKey() {
        assertTrue(
            "30+ 先要一次写权限（系统弹窗）",
            main.hasSnippet("MediaStore.createWriteRequest(contentResolver, listOf(video.uri))"),
        )
        assertTrue(
            "落地动作是改名本体",
            main.hasSnippet("VideoFileEditor.rename(contentResolver, video.uri, newDisplayName)"),
        )
        assertTrue(
            "扩展名由宿主拼回（对话框只回传基名）",
            main.hasSnippet("newBaseName + VideoNameRules.extensionOf(video.displayName)"),
        )
        assertTrue(
            "改名后必须迁移收藏身份（收藏按绝对路径存 key）",
            main.hasSnippet("favoriteKeyOf(video)") && main.hasSnippet("favoriteStore.retarget("),
        )
        assertTrue(
            "迁移成功后要刷新收藏界面（revision 驱动）",
            main.hasSnippet("favoritesRevision++"),
        )
        assertTrue("FavoriteStore 必须真的提供 retarget", favorite.hasSnippet("fun retarget("))
        assertTrue(
            "对话框里扩展名不可编辑（固定显示在输入框右侧）",
            dialog.hasSnippet("suffix = { Text(extension) }"),
        )
        assertTrue(
            "非法/空/重名必须阻止提交",
            dialog.hasSnippet("enabled = error == null"),
        )
    }

    @Test
    fun newRowsAreHighlightedAndOnlyAutoLocatedWhenAlreadyAtTop() {
        val effect = library
            .substringAfter("LaunchedEffect(addedUris)")
            .substringBefore("LibraryContentFrame")
        // 新增行的下标必须从**真正画出来的那份列表**（`visible`：过范围白/黑名单 + 搜索之后）算。
        assertTrue(
            "第一条新增要按渲染列表的下标算",
            effect.hasSnippet("val firstNew = visible.indexOfFirst { it.uri.toString() in addedUris }"),
        )
        // 2026-11-19 用户定：后台自动新增**只在本来就在顶部**时对齐；停在中段不抢滚动位置，
        // 改为顶部「N 个新视频」胶囊，点了才跳。
        assertTrue(
            "自动滚动只在「本来在顶部」时发生",
            effect.hasSnippet("if (wasAtTop) {"),
        )
        assertFalse(
            "不得再按「新增行不在屏上」抢位置（那会把中段浏览的列表拽走）",
            effect.hasSnippet("firstNew !in visibleIndexes()") || effect.hasSnippet("fun visibleIndexes("),
        )
        // 必须按**落位之后**的布局滚：拿换数据之前那一帧去滚会滚偏。
        assertTrue(
            "滚之前必须等新布局落位（withFrameNanos）",
            effect.hasSnippet("repeat(2) { withFrameNanos { } }") &&
                effect.indexOf("repeat(2) { withFrameNanos { } }") <
                effect.indexOf("if (wasAtTop) {"),
        )
        // 「本来在顶部」不能现读 `layoutInfo`（落位后被 key 锚定会读成"不在顶部"），只能记手势滚动读数。
        assertTrue(
            "「本来在顶部」必须取自手势滚动留下的记录，不许现读布局",
            effect.hasSnippet("val wasAtTop = if (gridShowing) gridAtTop else listAtTop"),
        )
        assertTrue(
            "两档列表都要记录用户自己滚到的位置（且只在手势滚动时更新）",
            library.hasSnippet("overviewListState.firstVisibleItemScrollOffset") &&
                library.hasSnippet("overviewGridState.firstVisibleItemScrollOffset") &&
                library.hasSnippet("listAtTop = index == 0 && offset == 0") &&
                library.hasSnippet("gridAtTop = index == 0 && offset == 0"),
        )
        assertTrue(
            "要滚到**第一条新增**的首行、不是永远滚到 0（列表档）",
            effect.hasSnippet("overviewListState.animateScrollToItem(firstNew, scrollOffset = 0)"),
        )
        assertTrue(
            "网格档也要定位",
            effect.hasSnippet("overviewGridState.animateScrollToItem(firstNew, scrollOffset = 0)"),
        )
        // 中段新增：顶部「N 个新视频」胶囊，点了才跳（与 3 秒行高亮解耦，不点不消失）
        assertTrue(
            "中段新增必须有可点的「N 个新视频」胶囊（独立于 3 秒高亮）",
            library.hasSnippet("var pendingNewUris by remember") &&
                library.hasSnippet("个新视频 · 点此查看") &&
                library.hasSnippet("if (pendingNewUris.isNotEmpty() && !newChipAtTop &&") &&
                library.hasSnippet("state.contentMode == LibraryContentMode.FLAT"),
        )
        assertTrue(
            "点胶囊要滚到第一条新增，并保持高亮（本地 jumpedNewUris，不再消费宿主高亮）",
            library.hasSnippet("val firstNew = visible.indexOfFirst { it.uri.toString() in target }") &&
                library.hasSnippet("pendingNewUris = emptySet()") &&
                library.hasSnippet("jumpedNewUris = target") &&
                library.hasSnippet("val effectiveNewUris = if (jumpedNewUris.isEmpty()) addedUris else addedUris + jumpedNewUris") &&
                library.hasSnippet("newUris = effectiveNewUris"),
        )
        val chipClick = library.substringAfter("val target = pendingNewUris").substringBefore("val firstNew")
        assertFalse(
            "胶囊点击不得再消费宿主高亮（否则一按就灭）",
            chipClick.hasSnippet("onNewRowsShown"),
        )
        assertTrue(
            "我们自己发起的定位滚动不算「用户滚动」（否则刚滚完就被当成用户动手、当场把着色消费掉）",
            effect.hasSnippet("autoScrolling = true") &&
                library.hasSnippet("if (!scrolling || autoScrolling) return@collect"),
        )
    }

    @Test
    fun listsShareOneHorizontalBaseline() {
        assertTrue(
            "四个列表页共用一条 16dp 竖线",
            library.hasSnippet("internal val LibraryContentHorizontalPadding = 16.dp"),
        )
        // 只看列表内边距那一处：全文件里 12.dp 还有别的合法用处（面包屑的箭头内距等），
        // 一刀切禁掉会把它们一起判红。
        // 截到函数体结束（下一个空行），不能截到第一个 ")" —— 那是形参表里的 `Dp)`
        val paddingFun = library.substringAfter("internal fun libraryContentPadding").substringBefore("\n\n")
        assertTrue(
            "列表内边距必须读那个常量（写死 12.dp 就等于没统一）",
            paddingFun.hasSnippet("start = LibraryContentHorizontalPadding") &&
                paddingFun.hasSnippet("end = LibraryContentHorizontalPadding") &&
                !paddingFun.hasSnippet("12.dp"),
        )
        assertTrue(
            "列表上方两条提示条也要落在同一条竖线上",
            library.hasSnippet("padding(horizontal = LibraryContentHorizontalPadding, vertical = 6.dp)"),
        )
        assertFalse(
            "树行不能再自带 4dp 起点（16 + 4 会变成 20dp，与头部差 4dp）",
            tree.hasSnippet("padding(start = 4.dp + TreeIndentStep * node.depth"),
        )
        assertTrue(
            "树行起点只剩缩进本身",
            tree.hasSnippet("padding(start = TreeIndentStep * node.depth"),
        )
    }
}
