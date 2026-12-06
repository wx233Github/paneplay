package com.paneplay.feature.home

import com.paneplay.hasSnippet
import com.paneplay.stripComments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 收藏页改版（六项）的**接线门**（源码级）。
 *
 * 这六件事都不是"画得对"就完事的，全是跨文件接线；编译器只管参数传没传：
 * - 顶栏 ＋ 有没有真的接到对话框（接不上 = 点了没反应）；
 * - 搜索框的词有没有真的进到收藏页（没进 = 搜索态打开但列表不过滤）；
 * - 失联行的「重新定位…」有没有真的改掉收藏身份（只弹提示 = 用户以为好了）；
 * - 五个列表有没有真的共用一条 16dp 竖线（漏一个就切 tab 横跳）。
 *
 * 反向实验见各 message。
 */
class FavoritesWiringTest {
    private val home = stripComments(File("src/main/java/com/paneplay/feature/home/HomeScreen.kt").readText())
    private val favorites = stripComments(
        File("src/main/java/com/paneplay/feature/home/FavoritesTab.kt").readText(),
    )
    private val history = stripComments(
        File("src/main/java/com/paneplay/feature/home/HistoryVideoList.kt").readText(),
    )
    private val library = stripComments(
        File("src/main/java/com/paneplay/feature/home/VideoLibraryTab.kt").readText(),
    )
    private val lostBadge = stripComments(
        File("src/main/java/com/paneplay/feature/home/LostMediaBadge.kt").readText(),
    )
    private val store = stripComments(File("src/main/java/com/paneplay/session/FavoriteStore.kt").readText())
    private val main = stripComments(File("src/main/java/com/paneplay/MainActivity.kt").readText())

    /**
     * 圆角容器：**可点击的那一层自己就是圆角容器**，底色与涟漪必然同形。
     *
     * 为什么逐行判而不是数总数：数总数在删掉一行圆角时仍然 ≥ 阈值（第一版就是这么假绿的：
     * 删掉 `LibraryVideoRow` 的 `clip` 后九处还在、门照样绿）。必须对**每一行**判两件事：
     * ①它的函数体里有 `clip(MaterialTheme.shapes.medium)`；②这行 `clip` 出现在承载点击的那一层
     * （`combinedClickable(` / `clickable(`）**之前** —— 顺序反了涟漪仍是方的。
     *
     * 反向实验：删掉 `LibraryVideoRow` 的 `clip` → 「LibraryVideoRow 必须自己带圆角」变红。
     */
    @Test
    fun rowsPaintTheirOwnRoundedShape() {
        val rows = listOf(
            "VideoLibraryTab.kt" to library,
            "HistoryVideoList.kt" to history,
            "FavoritesTab.kt" to favorites,
            "HomeScreen.kt" to home,
            "FolderTreeList.kt" to stripComments(
                File("src/main/java/com/paneplay/feature/home/FolderTreeList.kt").readText(),
            ),
            "ReplaceSourceSheet.kt" to stripComments(
                File("src/main/java/com/paneplay/feature/compare/ReplaceSourceSheet.kt").readText(),
            ),
        )
        val names = listOf(
            "LibraryVideoRow", "LibraryVideoTile", "LibraryFolderRow", "LibraryFolderTile",
            "TreeFolderRow", "HistoryRow", "FavoriteRow", "MoveTargetRow", "ProjectRow",
            "ReplaceVideoRow",
        )
        var checked = 0
        rows.forEach { (file, code) ->
            names.forEach { name ->
                val sig = code.indexOf("fun $name(")
                if (sig < 0) return@forEach
                // 只取这一行的函数体：到下一个顶层函数/组合声明为止
                // （用固定长度窗口会把下一行的 clip 读进来，删掉本行的 clip 后仍然「找到」= 假绿）
                val rest = code.substring(sig + 1)
                val stop = listOf("\ninternal fun ", "\nprivate fun ", "\nfun ", "\n@Composable", "\n@Preview")
                    .map { rest.indexOf(it) }
                    .filter { it >= 0 }
                    .minOrNull() ?: rest.length
                val body = code.substring(sig, sig + 1 + stop)
                checked++
                val clipAt = body.indexOf("clip(MaterialTheme.shapes.medium)")
                assertTrue(
                    "$file 的 $name 必须自己带圆角（clip(MaterialTheme.shapes.medium)）：\n" +
                        "底色与涟漪都挂在这一层，缺了就是「选中态背景和长按涟漪是方的」",
                    clipAt >= 0,
                )
                val clickAt = listOf("combinedClickable(", "clickable(")
                    .map { body.indexOf(it) }
                    .filter { it >= 0 }
                    .minOrNull() ?: Int.MAX_VALUE
                assertTrue(
                    "$file 的 $name 里 clip 必须在承载点击的那一层之前（顺序反了涟漪不跟着圆角）",
                    clipAt < clickAt,
                )
                // 判据只看**这一行的函数体**：行自己的圆角不许用外层 clipToBounds 假装（那是把
                // 溢出切掉，切掉的正是涟漪突出的四角）。按整文件判会误伤页面级动画的裁边
                // ——「tab 整页横移」必须裁掉滑出内容区的那部分页面，那是另一件事。
                assertFalse(
                    "$file 的 $name 不许用外层 clipToBounds() 代替行自己的圆角" +
                        "（会切掉涟漪的四角、看起来像缺一角）",
                    body.hasSnippet("clipToBounds()"),
                )
            }
        }
        assertTrue("这九行都得被查到（名单与源码漂移会让门空转）", checked >= 9)
    }

    /**
     * 会话卡（历史页横条）：按下涟漪**只压缩略图**，不覆盖文字区。
     *
     * 用户 2026-10-31 报「圆角把『2 路』啃掉一块」：原来整张卡是一个 `Surface(onClick, shape=12dp)`，
     * 涟漪就是那块 12dp 圆角矩形，压在文字上。改成卡片自己不画 indication、涟漪只给缩略图上。
     */
    @Test
    fun sessionCardRippleOnlyCoversTheThumbnail() {
        val card = home.substringAfter("private fun SessionCard(", "").substringBefore("private fun SessionList(")
        assertTrue(
            "卡片本体必须关掉自带 indication（否则涟漪又压在文字上）",
            card.hasSnippet("indication = null"),
        )
        assertTrue(
            "涟漪挂在缩略图上，且缩略图自己带圆角",
            card.hasSnippet(".indication(pressInteraction, ripple())") &&
                card.hasSnippet("clip(MaterialTheme.shapes.medium)"),
        )
        assertFalse(
            "不许再用 Surface(onClick) 兜整张卡（那就是「圆角啃字」的原形态）",
            card.hasSnippet("Surface("),
        )
    }

    /** 顶栏两枚入口：搜索（与库页同位置）+ 新建收藏夹（原来是列表首行那张卡）。 */
    @Test
    fun favoritesTopBarOffersSearchAndCreate() {
        val branch = home.substringAfter("HomeTab.FAVORITES ->", "")
        assertTrue(
            "收藏页顶栏必须有搜索入口（用户报：收藏页没有搜索）",
            branch.hasSnippet("Icons.Default.Search") && branch.hasSnippet("\"搜索收藏\""),
        )
        assertTrue(
            "新建收藏夹必须挂顶栏 ＋（列表首行那张卡底色与页面只差 1.03:1，看不见边界）",
            branch.hasSnippet("Icons.Default.Add") && branch.hasSnippet("\"新建收藏夹\""),
        )
        assertTrue(
            "点 ＋ 必须真的打开对话框（状态由宿主持有，收藏页只是使用者）",
            home.hasSnippet("newFavoriteFolderOpen = true"),
        )
        assertTrue(
            "搜索态必须对收藏页也成立，否则顶栏搜索框永远打不开",
            home.hasSnippet("searchActive && (activeTab == HomeTab.VIDEOS || activeTab == HomeTab.FAVORITES)"),
        )
        assertTrue(
            "搜索词与对话框状态必须真的传进收藏页",
            home.hasSnippet("searchQuery = searchQuery") &&
                home.hasSnippet("newFolderDialogOpen = newFavoriteFolderOpen") &&
                home.hasSnippet("onNewFolderDialogOpenChange = { newFavoriteFolderOpen = it }"),
        )
        assertFalse(
            "「新建收藏夹」不许再作为列表行出现（会与顶栏 ＋ 重复，且那张卡看不见边界）",
            favorites.hasSnippet("NewFolderRow"),
        )
    }

    /** 失联行：同尺寸占位框 + 「重新定位…」（置灰条件 = 媒体库里没有同名视频）。 */
    @Test
    fun lostRowsShowABadgeAndOfferRelocation() {
        assertTrue("失联行必须用与缩略图等大的占位框（共用件）", favorites.hasSnippet("LostMediaBadge()"))
        assertTrue(
            "占位框尺寸必须取缩略图真源，不能写死",
            lostBadge.hasSnippet("rememberThumbnailSize()"),
        )
        assertTrue("失联行菜单必须有「重新定位…」", favorites.hasSnippet("\"重新定位…\""))
        assertTrue(
            "没有同名候选时重定位入口要置灰（点了也没得选）",
            favorites.hasSnippet("enabled = onRelocate != null"),
        )
        assertTrue(
            "失联副标题不再用 error 红（那颜色只留给要用户处理的错误）",
            !favorites.substringAfter("private fun FavoriteRow(").substringBefore("private fun folderSubtitle")
                .hasSnippet("colorScheme.error"),
        )
        assertTrue("落盘侧要有按 id 改身份的 API", store.hasSnippet("fun replaceTarget(id: Long, newKey: String, newTitle: String)"))
        assertTrue(
            "宿主必须真调它并刷新收藏界面",
            main.hasSnippet("favoriteStore.replaceTarget(id, newKey, newTitle)") &&
                main.hasSnippet("onRelocate = { id, key, title -> relocateFavorite(id, key, title) }"),
        )
    }

    /**
     * 失联占位**只有一份实现**（历史页 / 收藏页共用）。
     *
     * 2026-10-31 之前两页各写一套：收藏是 24dp 星形居中、历史把影片图标 `fillMaxSize()` 铺满整块
     * —— 同一件事两种观感，用户报「被删除的视频背景没有统一」。这条门钉三件事：只有一处实现、
     * 两页都真的调它、图标尺寸是被拍板的 44dp。
     */
    @Test
    fun folderBadgeIconIsAsBigAsTheLostMediaIcon() {
        // 用户 2026-11-04：「收藏夹的文件图标改成和影片大小一样」。同一列里两枚图标必须一样大，
        // 且尺寸只留一处定义（LostMediaIconSize）——各自写死数字迟早再分叉。
        val badgeStart = favorites.indexOf("private fun FolderBadge(")
        assertTrue("本门锚点失效：找不到 FolderBadge", badgeStart > 0)
        val badge = favorites.substring(badgeStart, favorites.indexOf("@Composable", badgeStart + 10))
        assertTrue(
            "文件夹图标必须与失联占位的影片图标同尺寸（Modifier.size(LostMediaIconSize)）：" +
                "各自写死数字会重现「文件夹那格比旁边小一圈」",
            badge.hasSnippet("Modifier.size(LostMediaIconSize)"),
        )
        assertFalse(
            "不许在 FolderBadge 里写死图标尺寸（28.dp / 24.dp 都是旧档）",
            Regex("size\\(\\d+\\.dp\\)").containsMatchIn(badge.replace("LostMediaIconSize", "")),
        )
        assertTrue(
            "共用尺寸常量必须还在 LostMediaBadge.kt 里定义一次",
            lostBadge.hasSnippet("internal val LostMediaIconSize = 44.dp"),
        )
    }

    @Test
    fun lostPlaceholderHasExactlyOneImplementation() {
        assertEquals(
            "失联占位只能有一份实现（多份就会再漂回两套观感）",
            1,
            Regex("internal fun LostMediaBadge\\(").findAll(lostBadge).count(),
        )
        assertTrue(
            "历史页必须调共用件（两处：文件不在了 / 这一次取不到帧）",
            Regex("LostMediaBadge\\(\\)").findAll(history).count() == 2,
        )
        assertTrue("收藏页也必须调共用件", favorites.hasSnippet("LostMediaBadge()"))
        assertTrue(
            "图标尺寸必须是被拍板的 44dp，且用「影片」图标",
            lostBadge.hasSnippet("internal val LostMediaIconSize = 44.dp") &&
                lostBadge.hasSnippet("Icons.Default.Movie"),
        )
        assertFalse("收藏页不许再自己画星形占位", favorites.hasSnippet("Icons.Default.Star"))
        assertFalse("历史页不许再自己画那枚铺满整块的图标", history.hasSnippet("Icons.Default.Movie"))
    }

    /** 五个列表共用 16dp 竖线：行内不许再叠横向内边距。 */
    @Test
    fun allVideoListsShareTheSixteenDpBaseline() {
        assertTrue(
            "共享常量必须来自一处（否则又是各写各的）",
            library.hasSnippet("internal val LibraryContentHorizontalPadding = 16.dp") &&
                library.hasSnippet("start = LibraryContentHorizontalPadding"),
        )
        assertFalse(
            "收藏行不能再叠横向 12dp（16+12=28 会比顶栏标题多缩 12）",
            favorites.hasSnippet("horizontal = 12.dp"),
        )
        assertFalse(
            "历史行不能再叠横向 12dp",
            history.hasSnippet("horizontal = 12.dp"),
        )
        assertFalse(
            "全部会话行不能再叠横向 12dp",
            home.hasSnippet("padding(horizontal = 12.dp, vertical = 10.dp)"),
        )
        assertTrue(
            "会话横条与列表同一份 16dp",
            home.hasSnippet("contentPadding = PaddingValues(horizontal = LibraryContentHorizontalPadding)"),
        )
    }

    /** 空态要能区分「搜不到」与「还没收藏」。 */
    @Test
    fun searchEmptyStateIsDistinctFromTheNoFavoritesState() {
        assertTrue(favorites.hasSnippet("没有匹配的收藏"))
        assertTrue(favorites.hasSnippet("还没有收藏"))
        assertTrue(
            "搜索只过滤当前这一层的行（跨层搜会落到别的层，难解释）",
            favorites.hasSnippet("allRows.filter { it.title.contains(query, ignoreCase = true) }"),
        )
    }

    /**
     * **新建收藏夹后要「在列表附近定位」**（2026-11-02 用户报：建完不知道建到哪去了）。
     *
     * 排序是「夹子在前、同级按加入时间倒序」，所以新夹永远落在当前层第一条 ——
     * 不需要 id 通路，计一个 token 即可：滚到 0 并让第一行闪一下（复用刷新新增行那套高亮）。
     */
    @Test
    fun newFolderScrollsIntoViewAndFlashes() {
        assertTrue(
            "列表必须用外部持有的滚动状态（否则拿不到滚动句柄，无处可滚）",
            favorites.hasSnippet("val listState = rememberLazyListState()") &&
                favorites.hasSnippet("state = listState"),
        )
        assertTrue(
            "新建接口必须回传新夹 id（假定「新夹永远在第一条」的话，一旦该层还有更新的夹子就滚错行）",
            favorites.hasSnippet("val onAddFolder: (title: String, parentId: Long?) -> Long") &&
                favorites.hasSnippet("createdFolderId = callbacks.onAddFolder(title, levelId)"),
        )
        assertTrue(
            "按 id 找它在当前层的**真实下标**，滚到那一条（与视频库同一套定位口径）",
            favorites.hasSnippet("val targetId = createdFolderId ?: return@LaunchedEffect") &&
                favorites.hasSnippet("val index = rows.indexOfFirst { it.id == targetId }") &&
                favorites.hasSnippet("listState.animateScrollToItem(index, scrollOffset = 0)"),
        )
        assertTrue(
            "「刚建好」的高亮复用新增行那套（同一份静态着色口径），不另造一个动画",
            favorites.hasSnippet("Modifier.newRowFlash(MaterialTheme.colorScheme.primary, flash)") &&
                favorites.hasSnippet("{ NewRowFlashHoldProgress }") &&
                !favorites.hasSnippet("newFolderFlash.animateTo("),
        )
        assertTrue(
            "只给新建的那一行着色：整列都亮等于没定位",
            favorites.hasSnippet("flash = if (item.id == highlightedId)"),
        )
        assertTrue(
            "着色要留到用户自己滚动列表才消失（一次性闪光在真机上三次读成「没有反馈」）",
            favorites.hasSnippet("snapshotFlow { listState.isScrollInProgress }") &&
                favorites.hasSnippet("if (scrolling && !autoScrolling) highlightedId = null"),
        )
        assertTrue(
            "只有「刚建好」才闪：删掉第一条时首行 id 也会变，必须用已消费的 token 去重" +
                "（否则一次删除也会闪一下 —— 用户 2026-11-02 报障）",
            favorites.hasSnippet("if (createdToken == 0 || createdToken == flashedToken) return@LaunchedEffect") &&
                favorites.hasSnippet("flashedToken = createdToken"),
        )
    }
}
