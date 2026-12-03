package com.paneplay.feature.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.paneplay.feature.home.HomeNotices
import com.paneplay.feature.home.HomeSessionActions
import com.paneplay.feature.home.HomeShellInputs
import com.paneplay.feature.home.HomeTopBarGlass
import com.paneplay.feature.home.lastPlayedUri
import com.paneplay.media.VideoTrackInfo
import com.paneplay.media.library.LibraryVideo
import com.paneplay.media.library.VideoSort
import com.paneplay.media.library.VideoSortField
import com.paneplay.session.ComparisonSession
import com.paneplay.session.FavoriteItem
import com.paneplay.session.FavoriteKind
import com.paneplay.session.RecentVideo
import com.paneplay.session.SessionDeleteNotice
import com.paneplay.ui.glass.BottomBarStyle
import com.paneplay.ui.glass.ToolbarGlassMode
import com.paneplay.ui.theme.PanePlayTheme
import com.paneplay.ui.videoinfo.VideoInfoSheetContent
import com.paneplay.ui.videoinfo.VideoInfoState
import com.paneplay.ui.videoinfo.averageBitrateText
import com.paneplay.ui.videoinfo.bitrateText
import com.paneplay.ui.videoinfo.channelLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.atomic.AtomicInteger

/**
 * 首页外壳的行为门：装真 `HomeScreen`，量用户能看到、能点的东西。
 *
 * 三条判据各自能区分两态：
 *  ① 默认 tab 必须是「视频」——旧首页的会话列表退到第二项（改回默认 RECENT → 红）；
 *  ② 底栏三档**都要能切 tab**（胶囊档若只画不接 onClick → 红）；
 *  ③ docked `NavigationBar` 只准在 MD3 档出现（胶囊档若两套底栏同时组合 → 红）：
 *     判据用 `SelectableGroup` 语义 —— M3 `NavigationBar` 会给容器挂上它，胶囊档的手写底栏不会。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class HomeShellTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val permissionRequests = AtomicInteger()
    private val imports = AtomicInteger()
    private val starts = AtomicInteger()
    private val openedRecents = AtomicInteger()

    /** 点最近播放条里那一支时拿到的记录（断言 URI 而不只是「回调被调了」）。 */
    private var openedRecent: RecentVideo? = null

    /** 「开始」拿到的究竟是哪几路（顺序也要对：REF 是第一条）。测试回调写、断言读，不需要可观察。 */
    private var startedWith: List<LibraryVideo> = emptyList()

    private fun session(id: String, name: String, updatedAtMs: Long) = ComparisonSession(
        id = id,
        name = name,
        updatedAtMs = updatedAtMs,
        videoUris = emptyList(),
        referenceSource = "video-0",
        audioSource = "video-0",
        offsetsMs = emptyList(),
        stepMs = 500L,
        audioVolumePercent = 100L,
    )

    /**
     * 「显示方式」面板：从顶栏打开、四组选项都在、**点了立刻生效**（没有「确定」）。
     *
     * 这条门守三件源码扫描守不到的事：顶栏那枚「显示方式」真的挂到了面板（不是只改了个图标）、
     * 三档浏览模式含**树形目录**（加了枚举却没得选是常见漏项）、以及回调真的带着用户点的值出去了。
     */
    @Test
    fun displayModeSheetOpensFromTheTopBarAndAppliesImmediately() {
        var pickedSort: VideoSort? = null
        var pickedFields: Set<LibraryDisplayField>? = null
        var pickedContent: LibraryContentMode? = null
        showHome(
            library = LibraryUiState(permissionGranted = true, videos = listOf(testLibraryVideo(1, "a.mp4"))),
            callbacks = testLibraryCallbacks(
                onSortChange = { pickedSort = it },
                onDisplayFieldsChange = { pickedFields = it },
                onContentModeChange = { pickedContent = it },
            ),
        )

        composeRule.onNodeWithContentDescription("显示方式").performClick()

        // 各节标题都在（「布局」已把视频/文件夹**合并成一条**）。 面板可纵向滚动，靠下的组必须先 `performScrollTo()` ——
        // 直接 `assertIsDisplayed()` 会因为「在屏幕外」而红，那是装置问题不是缺陷；
        // 而且先滚动再断言反而更强：它顺带证明了这些组**够得着**。
        // 靠下的组在屏外：面板比窗口高时 `assertIsDisplayed()` 会红（装置问题），
        // 而这些组**能否被渲染出来**才是这条门要守的，故用 `assertExists()`。
        composeRule.onNodeWithText("浏览模式").assertExists()
        composeRule.onNodeWithText("树形目录").assertExists()
        composeRule.onNodeWithText("布局").assertExists()
        composeRule.onNodeWithText("方向").assertExists()
        composeRule.onNodeWithText("显示内容").assertExists()
        // 新增的显示项必须有标签可点（加了枚举却没进面板是常见漏项）
        composeRule.onNodeWithText("帧率").assertExists()

        // 即时生效：点一下就当场上报，不需要「确定」
        composeRule.onNodeWithText("树形目录").performScrollTo().performClick()
        assertEquals(LibraryContentMode.FOLDER_TREE, pickedContent)

        // 排序字段 + 方向是两维，各自上报且**保留另一维**。
        // 方向标签跟着当前字段变（这里宿主状态没变，仍是「日期」档），所以找的是日期那一组标签；
        // 上报值里 field 仍是 DATE，正好证明「点方向不会把字段改掉」。
        composeRule.onNodeWithText("位置").performScrollTo().performClick()
        assertEquals(VideoSortField.FOLDER, pickedSort?.field)
        composeRule.onNodeWithText(VideoSortField.DATE.directionLabel(ascending = true))
            .performScrollTo()
            .performClick()
        assertEquals(true, pickedSort?.ascending)
        assertEquals("点方向不得改字段", VideoSortField.DATE, pickedSort?.field)

        // 显示项是多选：点一项是「加进去」，不是替换成只剩它
        composeRule.onNodeWithText("分辨率").performScrollTo().performClick()
        assertTrue(
            "勾一项必须是在原集合上加，不能把它当成唯一选项",
            pickedFields!!.contains(LibraryDisplayField.RESOLUTION) &&
                pickedFields!!.containsAll(LibraryDisplayField.DEFAULT),
        )
    }

    /**
     * 刷新反馈只走**下拉指示器**：顶栏不再画转圈（用户 2026-11-02 拍板「删转圈」）。
     *
     * 判两态：自动重查（进入页面/授权回来）与手势下拉都不得在顶栏出现「正在刷新」。
     * 顺带量「搜索」图标的左边缘 —— 顶栏动作区必须纹丝不动（项目里反复修的「UI 跳动」）。
     */
    @Test
    fun theTopBarNeverDrawsARefreshSpinner() {
        showHome(
            library = LibraryUiState(
                permissionGranted = true,
                videos = listOf(testLibraryVideo(1, "a.mp4")),
            ),
        )
        composeRule.onNodeWithContentDescription("正在刷新").assertDoesNotExist()
        val searchLeftBefore = composeRule.onNodeWithContentDescription("搜索视频")
            .getUnclippedBoundsInRoot().left

        libraryRefreshToggle!!.value = true
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("正在刷新").assertDoesNotExist()
        val searchLeftWhileRefreshing = composeRule.onNodeWithContentDescription("搜索视频")
            .getUnclippedBoundsInRoot().left
        assertEquals(
            "刷新态不得推走顶栏动作图标（UI 跳动）",
            searchLeftBefore.value.toDouble(),
            searchLeftWhileRefreshing.value.toDouble(),
            0.5,
        )

        libraryRefreshToggle!!.value = false
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("正在刷新").assertDoesNotExist()
    }

    /**
     * 「帧率」显示项真的把读数带到行里（宿主数据 → 行 → 副标题整条链路）。
     *
     * 纯函数的格式门在 `LibraryRowTextTest`；这条守的是**接线**：`displayFields` 里开了
     * 「帧率」、行里也确实显示出来了，而不是只多了一个面板标签。
     */
    @Test
    fun frameRateDisplayFieldReachesTheRowSubtitle() {
        showHome(
            library = LibraryUiState(
                permissionGranted = true,
                videos = listOf(testLibraryVideo(1, "a.mp4").copy(frameRate = 23.976f)),
                displayFields = setOf(LibraryDisplayField.FRAME_RATE),
            ),
        )

        // 23.976 保留两位写 23.98fps（判据在 `frameRateText`：不把非整档抹成整数）
        composeRule.onNodeWithText("23.98fps").assertExists()
    }

    /**
     * 目录排除**真的作用到列表上**，不只是把值存起来。
     *
     * 这条门守的是「过滤接在哪一层」：宿主侧过滤也行、界面侧过滤也行，但接错一层就会
     * 出现「设置生效了、列表没变」这类最难查的静默失效。
     */
    @Test
    fun excludedFolderDisappearsFromTheList() {
        showHome(
            library = LibraryUiState(
                permissionGranted = true,
                videos = listOf(
                    testLibraryVideo(1, "in-movies.mp4", folderPath = "Movies"),
                    testLibraryVideo(2, "in-download.mp4", folderPath = "Download"),
                ),
                scopeExcluded = setOf("Movies"),
            ),
        )

        composeRule.onNodeWithText("in-movies.mp4").assertDoesNotExist()
        composeRule.onNodeWithText("in-download.mp4").assertExists()
    }

    /**
     * 「管理文件夹」面板：从溢出菜单打开、勾一个目录就把那一份集合报上去。
     *
     * 判据点到「勾选直接上报」为止 —— 面板是即时生效的，没有「确定」可点，
     * 所以「点了没反应」与「压根没开面板」必须能被区分开。
     */

    /**
     * 选择态的「视频信息」：**恰好选中 1 个**时才可用。
     *
     * 判据取「可用/不可用」两态而不是「键在不在」：多选时那个键指代不明，
     * 隐藏它会让顶栏图标位置乱跳（行内控件不得随值出现/消失），所以必须是**置灰**。
     */
    @Test
    fun videoInfoEntryFollowsTheSingleSelectionRule() {
        val videos = listOf(testLibraryVideo(1, "a.mp4"), testLibraryVideo(2, "b.mp4"))
        showHome(library = LibraryUiState(permissionGranted = true, videos = videos))

        // 选 1 个 → 可用，点开面板（面板两种态都要有内容，不许空白）
        composeRule.onNodeWithText("a.mp4").performTouchInput { longClick() }
        composeRule.onNodeWithContentDescription("视频信息").assertIsEnabled().performClick()
        composeRule.onNodeWithText("文件").assertExists()
        composeRule.onNodeWithText("视频轨道").assertExists()
    }

    /**
     * 「已读到」那一态的**行内容**必须有门。
     *
     * 为什么此前没有：真实读轨道要真容器，Robolectric 造不出来，所以只出得了失败态 —— 结果是
     * 「已读到」分支（本轮把它从 [VideoInfoSheetContent] 搬进共用的 `InfoBody`）没有任何机器判据
     * 盯着。现在展示层是纯的（状态由调用方喂），这一态**不需要**真容器就能验。
     *
     * 顺带钉住一条容易退化的规则：**有声明码率时不许再出「平均码率」行**（两者同时出现会让人
     * 分不清哪个是实测的）。
     */
    @Test
    fun videoInfoSheetLoadedStateDrawsEveryTrackRow() {
        composeRule.setContent {
            com.paneplay.ui.theme.PanePlayTheme {
                VideoInfoSheetContent(
                    // 体积/时长必须给：否则平均码率算不出来、那一行本来就不画，下面的断言恒真
                    video = testLibraryVideo(
                        id = 1,
                        name = "a.mp4",
                        sizeBytes = 100_000_000L,
                        durationMs = 100_000L,
                    ),
                    state = VideoInfoState.Loaded(
                        VideoTrackInfo(
                            videoMime = "video/hevc",
                            width = 3840,
                            height = 2160,
                            frameRate = 59.94f,
                            // 声明码率刻意与「大小/时长」算出的平均值不同（6.0 vs 8.0 Mbps）：
                            // 两个值一样的话，哪一行画出来都难以区分
                            bitrateBps = 6_000_000L,
                            codecsString = "hev1.1.6.L93.B0",
                            audioMime = "audio/opus",
                            audioSampleRate = 44_100,
                            audioChannelCount = 2,
                            audioBitrateBps = 193_600L,
                        ),
                    ),
                    onDismiss = {},
                )
            }
        }
        composeRule.onNodeWithText("H.265 / HEVC").assertExists()
        composeRule.onNodeWithText("3840 × 2160").assertExists()
        composeRule.onNodeWithText("59.940 fps").assertExists()
        composeRule.onNodeWithText("6.0 Mbps").assertExists()
        composeRule.onNodeWithText("hev1.1.6.L93.B0").assertExists()
        // 音频轨单独一段（图六）：采样率/声道/码率都要出
        composeRule.onNodeWithText("音频轨道").assertExists()
        composeRule.onNodeWithText("44100 Hz").assertExists()
        composeRule.onNodeWithText("立体声").assertExists()
        // 「采样格式」（图六的 fltp）不做：MediaFormat 里没有对应键，编不出来就不编
        composeRule.onNodeWithText("采样格式").assertDoesNotExist()
        composeRule.onNodeWithText("H.264 / AVC").assertDoesNotExist()
        assertTrue(
            "有声明码率时不得再出「平均码率」行（估算值与实测值同时在场会让人分不清）",
            composeRule.onAllNodesWithText("平均码率").fetchSemanticsNodes().isEmpty(),
        )
    }

    /**
     * 失败态**不许空白**（Robolectric 里没有真容器可读，真机上也会有读不出的文件）。
     *
     * 这一条刻意**不**在整屏集成里等终态：读取跑在 `Dispatchers.IO`（真后台线程），而 `waitUntil`
     * 走墙钟 —— 全量跑时负载高会偶发超时（实测踩到两次）。判据与后台线程时序无关，所以直接喂状态。
     */
    @Test
    fun videoInfoSheetFailedStateSaysSoInsteadOfDrawsBlank() {
        composeRule.setContent {
            com.paneplay.ui.theme.PanePlayTheme {
                VideoInfoSheetContent(
                    video = testLibraryVideo(1, "a.mp4"),
                    state = VideoInfoState.Failed,
                    onDismiss = {},
                )
            }
        }
        composeRule.onNodeWithText("读不到轨道信息").assertExists()
    }

    @Test
    fun videoInfoEntryIsDisabledWhenMoreThanOneIsSelected() {
        val videos = listOf(testLibraryVideo(1, "a.mp4"), testLibraryVideo(2, "b.mp4"))
        showHome(library = LibraryUiState(permissionGranted = true, videos = videos))

        composeRule.onNodeWithText("a.mp4").performTouchInput { longClick() }
        composeRule.onNodeWithText("b.mp4").performTouchInput { longClick() }

        composeRule.onNodeWithContentDescription("视频信息").assertIsNotEnabled()
    }

    /**
     * 码率文案：轨道声明的值走「比特率」，估算值走「平均码率」且**带估算字样**。
     *
     * 两个标签必须不同：把估算值挂在「比特率」下会让人以为读到了容器里的实测值。
     */
    @Test
    fun bitrateTextsKeepDeclaredAndEstimatedValuesApart() {
        assertEquals("5.0 Mbps", bitrateText(5_000_000L))
        assertNull("没读到就整行不画", bitrateText(null))
        assertNull("0 与负数当没读到", bitrateText(0L))

        // 2 MB / 4 s = 4 Mbps
        val v = testLibraryVideo(1, "a.mp4", sizeBytes = 2_000_000L, durationMs = 4_000L)
        assertEquals("4.0 Mbps（按大小/时长估算）", averageBitrateText(v))
        assertNull("缺时长算不出平均码率", averageBitrateText(v.copy(durationMs = 0L)))
    }

    /**
     * 「正在刷新」开关：只 `setContent` 一次，测试里翻这个状态就能看刷新前后两态。
     *
     * 为什么不让测试自己再 `setContent` 一次：compose 测试规则不允许同一个测试里换一棵树，
     * 而「转圈出现时动作图标有没有被推走」这条判据必须在**同一棵树**上量前后两次。
     */
    private var libraryRefreshToggle: androidx.compose.runtime.MutableState<Boolean>? = null

    private fun showHome(
        settingsOpen: Boolean = false,
        style: BottomBarStyle = BottomBarStyle.MD3,
        library: LibraryUiState = LibraryUiState(),
        callbacks: LibraryCallbacks = testLibraryCallbacks(),
        recentVideos: List<RecentVideo> = emptyList(),
        onRemoveRecentVideo: (RecentVideo) -> Unit = {},
        sessions: List<ComparisonSession> = listOf(session("one", "会话一", 2L)),
        /** 会话列表改由状态驱动（删除/撤销要真的让行消失又回来）。 */
        sessionsProvider: (() -> List<ComparisonSession>)? = null,
        sessionDeleteNotice: SessionDeleteNotice? = null,
        /** 同样要能被状态驱动：提示出现/收起都要真的走组合。 */
        sessionDeleteNoticeProvider: (() -> SessionDeleteNotice?)? = null,
        onRequestSessionDelete: (ComparisonSession) -> Unit = {},
        onUndoSessionDeletes: () -> Unit = {},
        favorites: List<FavoriteItem> = emptyList(),
        favoriteCallbacks: FavoriteCallbacks = testFavoriteCallbacks(),
        onFavoriteVideos: (List<LibraryVideo>) -> Unit = {},
    ) {
        composeRule.setContent {
            val refreshing = androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(library.refreshing)
            }
            libraryRefreshToggle = refreshing
            PanePlayTheme {
                Box(Modifier.fillMaxSize()) {
                    HomeScreen(
                        shell = HomeShellInputs(
                            settingsOpen = settingsOpen,
                            onOpenSettings = {},
                            settingsSubPageHost = com.paneplay.navigation.rememberPredictivePageBackHostState(),
                            settingsSubPageOpen = false,
                        ),
                        glass = HomeTopBarGlass(
                            topBarGlassMode = com.paneplay.ui.glass.ToolbarGlassMode.DEFAULT,
                            topBarTuning = com.paneplay.ui.glass.TopBarGlassTuning.Default,
                            onTopBarTuningChange = {},
                        ),
                        notices = HomeNotices(
                            statusMessage = null,
                            onDismissStatus = {},
                            videoDeleteNotice = null,
                            onUndoVideoDelete = {},
                            sessionDeleteNotice = sessionDeleteNoticeProvider?.invoke() ?: sessionDeleteNotice,
                            onUndoSessionDeletes = onUndoSessionDeletes,
                        ),
                        sessionActions = HomeSessionActions(
                            onRestoreRecentSession = {},
                            onRequestSessionDelete = onRequestSessionDelete,
                            onRenameSession = { _, _ -> },
                        ),
                        folderScope = null,
                        onDismissFolderScope = {},
                        sessions = sessionsProvider?.invoke() ?: sessions,
                        predictiveBackEnabled = false,
                        library = library.copy(refreshing = refreshing.value),
                        libraryCallbacks = callbacks,
                        favorites = favorites,
                        favoriteCallbacks = favoriteCallbacks,
                        onFavoriteVideos = onFavoriteVideos,
                        onDeleteVideos = {},
                        onRenameVideo = { _, _ -> },
                        bottomBarStyle = style,
                        onStartComparison = { startedWith = it; starts.incrementAndGet() },
                        recentVideos = recentVideos,
                        onRemoveRecentVideo = onRemoveRecentVideo,
                        onOpenRecentVideo = { openedRecent = it; openedRecents.incrementAndGet() },
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun visibleTextCount(text: String): Int =
        composeRule.onAllNodesWithText(text).fetchSemanticsNodes().size

    /**
     * 胶囊档的预留必须走滚动容器的 `contentPadding`，不能走容器外层 padding。
     *
     * 判据是**滚动容器的下边缘**：走 contentPadding 时内容区一路伸到窗口底（内容从底栏底下穿过，
     * 玻璃才有下层可采样）；走外层 padding 时整块内容区在底栏上方就被截断，底栏底下只剩页面背景，
     * 玻璃看着就是一块不透明浅色板 —— 真机报障「胶囊底栏/选择栏透不出下层内容」。
     */
    @Test
    fun capsuleTierLetsTheContentRunUnderTheBar() {
        showHome(style = BottomBarStyle.FROSTED_CAPSULE, library = grantedLibrary)
        val contentBottom = composeRule.onAllNodes(hasScrollAction()).onFirst()
            .getUnclippedBoundsInRoot().bottom
        val rootBottom = composeRule.onRoot().getUnclippedBoundsInRoot().bottom
        assertEquals(
            "内容区必须一直伸到窗口底部（预留只能加进 contentPadding；加在容器外层 padding " +
                "会让它在底栏上方就被截断，底栏只采样到页面背景）",
            rootBottom.value,
            contentBottom.value,
            1f,
        )
    }

    /**
     * 列表行节点。
     *
     * 不能用 `onNodeWithText(name)`：进入选择态后，选择栏上的已选胶囊会印**同一个文件名**
     * （`InputChip` 带 `Role = Checkbox`），`onAllNodesWithText` 会撞到两个节点并直接抛
     * 「Expected exactly 1 node but found 2」（实测踩到）。判据取「没有 Role」的那一个 ——
     * 行本身（`combinedClickable`）不设 Role，胶囊是 `Role.Checkbox`。
     */
    private fun rowNode(name: String) = composeRule.onAllNodes(
        hasText(name) and SemanticsMatcher.keyNotDefined(SemanticsProperties.Role),
    )[0]

    /**
     * 进/出选择态与搜索态，列表首行的 y 必须一动不动。
     *
     * 真机 2026-11-03 逐帧实测过两种坏形态：①模态顶栏在 `Scaffold(topBar)` 槽里占位时，
     * 退出选择那一帧槽高还没更新、页面顶栏又冒出来 → 整页下移 64dp 再弹回（用户说的「闪一下」）；
     * ②把页面顶栏改成"三种形态都画"想钉住高度，槽照样占位 → 选择态多出一条顶栏、内容恒偏低 64dp。
     * 现在顶栏整体搬进内容层（槽是空的、页面顶栏无条件在场、模态那份只盖不占位），
     * 所以任何一个形态下这条 y 都不许变。
     */
    @Test
    fun enteringAndLeavingModalTopBarsNeverMovesTheList() {
        val videos = listOf(testLibraryVideo(1, "a.mp4"), testLibraryVideo(2, "b.mp4"))
        showHome(library = LibraryUiState(permissionGranted = true, videos = videos))
        val normalTop = rowNode("a.mp4").getUnclippedBoundsInRoot().top

        longPressRow("a.mp4")
        assertEquals(
            "进选择态不许把列表推下去（模态顶栏只该盖在页面顶栏上，不该占位）",
            normalTop.value,
            rowNode("a.mp4").getUnclippedBoundsInRoot().top.value,
            1f,
        )

        composeRule.onNodeWithContentDescription("退出选择").performClick()
        composeRule.waitForIdle()
        assertEquals(
            "退出选择态不许把列表推一下（这是用户报的「闪一下」）",
            normalTop.value,
            rowNode("a.mp4").getUnclippedBoundsInRoot().top.value,
            1f,
        )

        composeRule.onNodeWithContentDescription("搜索视频").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("退出搜索").performClick()
        composeRule.waitForIdle()
        assertEquals(
            "进出搜索态同样不许推动列表",
            normalTop.value,
            rowNode("a.mp4").getUnclippedBoundsInRoot().top.value,
            1f,
        )
    }

    /** 长按某一行进入选择态／在选择态里点它是同一个入口。 */
    private fun longPressRow(name: String) {
        rowNode(name).performTouchInput { longClick() }
        composeRule.waitForIdle()
    }

    private fun clickRow(name: String) {
        rowNode(name).performClick()
        composeRule.waitForIdle()
    }

    /**
     * 底栏项：只按 `Role = Tab` 取。
     *
     * 参数用**底栏短标签**（如「历史」而不是「历史播放」）：320dp×200% 下四项底栏里更长的标签
     * 会被截断，所以底栏读的是 `HomeTab.bottomBarLabel`（页标题仍用完整 label）。
     * 也**不能**用 `onNodeWithText("历史播放")`：顶栏标题会随当前 tab 变成同一个词，
     * 两个节点同名时 Compose 测试会直接抛「Expected exactly 1 node but found 2」——
     * 那不是被测行为坏了，而是选择器串到了标题上（反向验证时实测踩到过）。
     */
    private fun clickTab(label: String) {
        composeRule.onAllNodes(
            hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab),
        )[0].performClick()
        composeRule.waitForIdle()
    }

    private fun selectableGroupCount(): Int =
        composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
            .fetchSemanticsNodes().size

    private val grantedLibrary = LibraryUiState(
        permissionGranted = true,
        videos = listOf(
            testLibraryVideo(1L, "影片甲.mp4", sizeBytes = 12_582_912L, dateModifiedMs = 1_700_000_000_000L),
            testLibraryVideo(2L, "影片乙.mp4"),
        ),
    )

    /**
     * 第三态：**还没查完**时不得画空态。
     *
     * 列表初值是空表、查询跨帧返回，只看「空表」就会把「还没查」说成「设备上没有视频」
     * （真机报障「进 App 先闪一下空态」）。故 `loading` 必须真的参与分支。
     */
    @Test
    fun loadingLibraryShowsNeitherTheEmptyNoticeNorTheGrantGuide() {
        showHome(library = grantedLibrary.copy(videos = emptyList(), loading = true))

        assertEquals(
            "还没查完不得说「还没有找到视频」——那句话等于告诉用户设备上没有视频",
            0,
            visibleTextCount("还没有找到视频"),
        )
        assertEquals("已授权就不该出授权引导", 0, visibleTextCount("需要读取视频的权限"))
    }

    /**
     * 对照组：同一个装置、只把 `loading` 翻成 false —— 空态文案必须出现。
     * 没有它，上一条红/绿都分不清是「`loading` 分支写对了」还是「空态文案压根不在这条路径上」。
     */
    @Test
    fun finishedButEmptyLibraryStillShowsTheEmptyNotice() {
        showHome(library = grantedLibrary.copy(videos = emptyList(), loading = false))

        assertEquals(
            "查完确实没有，才出空态（对照组：证明上一条的差异来自 loading）",
            1,
            visibleTextCount("还没有找到视频"),
        )
    }

    /**
     * 从文件夹返回后，总览必须**停在原位**（真机报障：「从文件夹返回回到顶部」）。
     *
     * 成因：总览与文件夹内容是同一层的两个分支，分支一走整棵销毁，容器内部的
     * `rememberLazyListState`（= `rememberSaveable`）注册随之被摘掉 → 回来就是顶部。
     * 修法是把这个状态提到 `VideoLibraryTab` 持有。
     *
     * 两态判据（只判「锚点还在」不够 —— 从头渲染时锚点当然也在）：
     * ① 返回后锚点（文件夹20）仍在视野里；② 顶部那项（文件夹1）**不在**视野里。
     * 计数用 `visibleTextCount`：Lazy 列表里没进的项根本不组合，0 就是「不在视野里」。
     */
    @Test
    fun folderOverviewKeepsItsScrollPositionAfterVisitingAFolder() {
        showHome(
            library = LibraryUiState(
                permissionGranted = true,
                contentMode = LibraryContentMode.FOLDER,
                // 50 个而不是 20 个：20 行在这块屏上几乎铺得下，滚到底时顶部那项仍在视野里，
                // 前置断言就先红了（反向实验证实是装置问题）。条数必须让列表**真的**滚过一屏。
                videos = (1..50).map { index ->
                    testLibraryVideo(index.toLong(), "视频$index.mp4").copy(folderPath = "文件夹$index")
                },
            ),
        )

        composeRule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("文件夹50"))
        composeRule.waitForIdle()
        assertEquals("前置：锚点必须真的滚进来了", 1, visibleTextCount("文件夹50"))
        assertEquals("前置：滚到底之后顶部那项应当已离场", 0, visibleTextCount("文件夹1"))

        composeRule.onNodeWithText("文件夹50").performClick()
        composeRule.waitForIdle()
        assertEquals("前置：必须真的进了文件夹（看得到它里面的视频）", 1, visibleTextCount("视频50.mp4"))

        composeRule.onNodeWithContentDescription("返回文件夹列表").performClick()
        composeRule.waitForIdle()

        assertEquals("返回后总览必须停在原位（回到顶部即本条要防的缺陷）", 0, visibleTextCount("文件夹1"))
        assertEquals("锚点仍在视野里", 1, visibleTextCount("文件夹50"))
    }

    @Test
    fun defaultTabIsTheVideoLibraryNotTheSessionList() {
        showHome(library = grantedLibrary)

        assertEquals("默认 tab 必须是视频库：列表里看得到视频名", 1, visibleTextCount("影片甲.mp4"))
        assertEquals("默认 tab 下不该看到会话列表（旧首页退到第二项）", 0, visibleTextCount("会话一"))
    }

    @Test
    fun bottomBarSwitchesBetweenTabs() {
        showHome(library = grantedLibrary)

        clickTab("历史")
        assertEquals("切到历史播放后，视频库的内容不能跟过来", 0, visibleTextCount("影片甲.mp4"))
        assertEquals("历史播放页默认落在「播放记录」那一栏", 1, visibleTextCount("播放记录"))

        clickTab("视频")
        assertEquals("点底栏「视频」必须切回视频库", 1, visibleTextCount("影片甲.mp4"))
        assertEquals("切回后历史播放页不留在画面里", 0, visibleTextCount("播放记录"))
    }

    @Test
    fun capsuleTierAlsoSwitchesTabsAndDropsTheDockedBar() {
        showHome(style = BottomBarStyle.FROSTED_CAPSULE, library = grantedLibrary)

        assertEquals(
            "胶囊档不得同时组合 M3 docked NavigationBar（两套底栏叠在一起）",
            0,
            selectableGroupCount(),
        )
        // 胶囊档的项是手写可点条，切换必须真的生效（只画不接 onClick 时这条会红）
        clickTab("历史")
        assertEquals("胶囊档点「历史播放」必须切到历史页", 1, visibleTextCount("播放记录"))
    }

    @Test
    fun md3TierKeepsTheDockedNavigationBar() {
        showHome(style = BottomBarStyle.MD3, library = grantedLibrary)

        assertEquals(
            "MD3 档必须走 M3 docked NavigationBar（它给容器挂 SelectableGroup）",
            1,
            selectableGroupCount(),
        )
    }

    @Test
    fun missingPermissionShowsGrantGuideInsteadOfEmptyLibrary() {
        showHome(
            library = LibraryUiState(permissionGranted = false, videos = emptyList()),
            callbacks = testLibraryCallbacks(onRequestPermission = { permissionRequests.incrementAndGet() }),
        )

        assertEquals("未授权必须出授权引导，而不是「没有视频」空态", 1, visibleTextCount("需要读取视频的权限"))
        assertEquals("未授权时不得出「还没有找到视频」空态（两态会互相冒充）", 0, visibleTextCount("还没有找到视频"))

        composeRule.onNodeWithText("授予权限").performClick()
        composeRule.waitForIdle()
        assertEquals("授权引导的主按钮必须回调宿主", 1, permissionRequests.get())
    }

    @Test
    fun emptyLibraryOffersTheImportEntry() {
        showHome(
            library = LibraryUiState(permissionGranted = true, videos = emptyList()),
            callbacks = testLibraryCallbacks(onImport = { imports.incrementAndGet() }),
        )

        assertEquals("已授权但没有视频时必须出空态", 1, visibleTextCount("还没有找到视频"))
        assertEquals("已授权时不得再出授权引导", 0, visibleTextCount("需要读取视频的权限"))

        composeRule.onNodeWithText("导入视频…").performClick()
        composeRule.waitForIdle()
        assertEquals("空态的导入入口必须接到 SAF 多选（旧能力不丢）", 1, imports.get())
    }

    // ── 阶段 4：长按选择 + 悬浮选择栏 ────────────────────────────────────────────

    /** 5 条视频：用来量「上限 4」这条（第 5 条必须加不进去）。 */
    private val fiveVideos = LibraryUiState(
        permissionGranted = true,
        videos = (1..5).map { testLibraryVideo(it.toLong(), "影片$it.mp4") },
    )

    @Test
    fun longPressEntersSelectionAndDockReplacesTheBottomBar() {
        showHome(library = grantedLibrary)

        assertEquals("前置：非选择态底栏是 tab 栏（M3 给它挂 SelectableGroup）", 1, selectableGroupCount())

        longPressRow("影片甲.mp4")

        assertEquals("长按后顶栏必须报出已选条数", 1, visibleTextCount("已选择 1"))
        assertEquals(
            "选择态底栏必须被选择栏**取代**（两个底栏叠在一起就会同时出现 tab 项与选择栏）",
            0,
            selectableGroupCount(),
        )
        assertEquals("只选了一路时不出「开始」，给「再选一个」的读数", 1, visibleTextCount("再选一个"))
        assertEquals("不足两路不得出现开始键", 0, visibleTextCount("开始"))
    }

    @Test
    fun selectionModeTogglesAndRemovalDropsTheStartButton() {
        showHome(library = grantedLibrary)

        longPressRow("影片甲.mp4")
        clickRow("影片乙.mp4")
        assertEquals("选择态里再点一行必须切换成选中（不是打开播放）", 1, visibleTextCount("已选择 2"))
        assertEquals("两路必须出开始键", 1, visibleTextCount("开始"))

        // 选择栏上的胶囊可移除：点它（此时行点击也算切换，这里直接点行更稳）
        clickRow("影片乙.mp4")
        assertEquals("取消一个后必须只剩一路", 1, visibleTextCount("已选择 1"))
        assertEquals("掉回一路后开始键必须自己消失", 0, visibleTextCount("开始"))
        assertEquals("此时应退回「再选一个」读数", 1, visibleTextCount("再选一个"))
    }

    @Test
    fun startPassesExactlyTheSelectedVideos() {
        showHome(library = grantedLibrary)

        longPressRow("影片甲.mp4")
        clickRow("影片乙.mp4")
        composeRule.onNodeWithText("开始").performClick()
        composeRule.waitForIdle()

        assertEquals("「开始」必须回调宿主一次", 1, starts.get())
        assertEquals(
            "交给宿主的必须是所选那两路（顺序 = 选择顺序，宿主按第一条定 REF）",
            listOf("影片甲.mp4", "影片乙.mp4"),
            startedWith.map { it.displayName },
        )
    }

    @Test
    fun selectionIsCappedAtTheSharedComparisonLimit() {
        showHome(library = fiveVideos)

        longPressRow("影片1.mp4")
        for (index in 2..5) clickRow("影片$index.mp4")

        assertEquals("上限之外的第 5 路必须加不进去", 1, visibleTextCount("已选择 4"))
        assertEquals(
            "被上限挡住时必须有读数（静默不响应会让用户以为点漏了）：走**顶层提示**（用户拍板方案二 c）",
            1,
            visibleTextCount("最多同时对比 4 路视频"),
        )
        assertEquals(
            "内联提示那套已整套删除（塞在读数格里被挤成一撮小字，真机图二）—— 不许再出现",
            0,
            visibleTextCount("最多 4 路"),
        )
        // 方案二 c 的要点：选择态下提示要**整体抬到选择栏之上**。只断言"文案出现"是不够的 ——
        // 它出现了但压在栏上，正是真机图一那个毛病，所以必须**量几何**。
        val tipBottom = composeRule.onNodeWithText("最多同时对比 4 路视频")
            .getUnclippedBoundsInRoot().bottom
        val startTop = composeRule.onNodeWithText("开始").getUnclippedBoundsInRoot().top
        assertTrue(
            "提示不得压在选择栏上（底边必须高于「开始」键的顶边）：提示底=$tipBottom 开始顶=$startTop",
            tipBottom.value <= startTop.value,
        )
    }

    // ── 阶段 4：搜索 ────────────────────────────────────────────────────────────

    @Test
    fun searchFiltersRowsAndNoMatchStateHasNoActionButton() {
        showHome(library = grantedLibrary)

        composeRule.onNodeWithContentDescription("搜索视频").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction()).performTextInput("乙")
        composeRule.waitForIdle()

        assertEquals("搜索必须按子串过滤掉不命中项", 0, visibleTextCount("影片甲.mp4"))
        assertEquals("命中项必须留着", 1, visibleTextCount("影片乙.mp4"))

        composeRule.onNode(hasSetTextAction()).performTextInput("不存在的东西")
        composeRule.waitForIdle()
        assertEquals("无命中必须是独立提示，不能与「库里没有视频」空态共用一个版式", 1, visibleTextCount("没有匹配的视频"))
        assertEquals("无命中时不得出「还没有找到视频」空态", 0, visibleTextCount("还没有找到视频"))
        assertEquals("出口在搜索栏的 ✕ 上，页内不再重复一个按钮", 0, visibleTextCount("导入视频…"))
    }

    @Test
    fun closingSearchRestoresTheWholeList() {
        showHome(library = grantedLibrary)

        composeRule.onNodeWithContentDescription("搜索视频").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction()).performTextInput("乙")
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("退出搜索").performClick()
        composeRule.waitForIdle()

        assertEquals("退出搜索后关键词必须一并清掉（不只是收起输入框）", 1, visibleTextCount("影片甲.mp4"))
        assertEquals("命中项也还在", 1, visibleTextCount("影片乙.mp4"))
    }

    /**
     * 平铺列表里**不得**按文件夹名命中。
     *
     * 判据两态可分：`VideoLibraryQuery.search` 的 `matchFolderName` 写回 true → 红
     * （出图实测踩到：搜「影」把 `Movies/电影/Interstellar…` 搜了出来，而列表里根本看不到文件夹名）。
     */
    @Test
    fun flatListNeverMatchesByFolderName() {
        showHome(
            library = LibraryUiState(
                permissionGranted = true,
                videos = listOf(
                    testLibraryVideo(1L, "Interstellar.mkv", folderPath = "Movies/电影"),
                    testLibraryVideo(2L, "春日影像.mp4", folderPath = "Download"),
                ),
            ),
        )
        composeRule.onNodeWithContentDescription("搜索视频").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction()).performTextInput("影")
        composeRule.waitForIdle()

        assertEquals(
            "平铺列表看不到文件夹名，故不得因「文件夹名含关键词」把无关文件搜出来",
            0,
            visibleTextCount("Interstellar.mkv"),
        )
        assertEquals("文件名命中项必须留着", 1, visibleTextCount("春日影像.mp4"))
    }

    /** 文件夹总览那一层反过来：必须能按文件夹名命中（否则「找某个文件夹」只能靠翻）。 */
    @Test
    fun folderOverviewMatchesByFolderName() {
        showHome(
            library = LibraryUiState(
                permissionGranted = true,
                contentMode = LibraryContentMode.FOLDER,
                videos = listOf(
                    testLibraryVideo(1L, "Interstellar.mkv", folderPath = "Movies/电影"),
                    testLibraryVideo(2L, "xyz.mp4", folderPath = "Download"),
                ),
            ),
        )
        composeRule.onNodeWithContentDescription("搜索视频").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction()).performTextInput("影")
        composeRule.waitForIdle()

        assertEquals("文件夹总览必须能按文件夹名命中（「电影」含「影」）", 1, visibleTextCount("电影"))
        assertEquals("不命中的文件夹必须被筛掉", 0, visibleTextCount("Download"))
    }

    // ── 搜索态与选择态共存：优先级 ────────────────────────────────────────────

    // ── 历史播放页：两个子列表 + 胶囊切换 ─────────────────────────────────────

    private val recentVideos = listOf(
        RecentVideo("content://media/external/video/media/11", "上周看的片子.mp4", 1_715_000_000_000L, 1_562_000L, 640_000L),
        RecentVideo("content://media/external/video/media/12", "前天看的片子.mp4", 1_714_000_000_000L, 62_000L),
    )

    /**
     * 两个子列表**并列**、用顶部胶囊切换（改前是「上半区横滚卡片 + 下半区会话列表」同屏共存）。
     *
     * 判据用「另一栏的内容不可见」而不是只断言当前栏可见：改回共存时前者才会红。
     */

    /**
     * 空表时**必须自己画空态**。
     *
     * 旧横滚条是「空表什么都不画」，那时它只是会话列表上方的一截；两栏并列之后，什么都不画
     * 就是一片空白页 —— 所以这条门的判据从「节点数为 2」改成了「空态文案可见」。
     */
    @Test
    fun emptyPlaybackHistoryDrawsItsOwnHint() {
        showHome(recentVideos = emptyList())

        clickTab("历史")

        assertEquals("空表必须画空态", 1, visibleTextCount("还没有播放记录"))
        assertEquals("空态不得把切换器一起顶掉", 1, visibleTextCount("播放记录"))
    }

    /** 会话栏为空时同样要有自己的空态（不能只有播放记录那一栏有）。 */
    @Test
    fun emptySessionSectionDrawsItsOwnHint() {
        showHome(sessions = emptyList())

        clickTab("历史")
        composeRule.onNodeWithText("全部").performClick()
        composeRule.waitForIdle()

        // 2 处：历史页「对比会话」横条下的紧凑空态 + 这一页自己的空态（覆盖页开着时底页仍在组合里）。
        // 旧断言是 1：那时横条空表什么都不画，只有这一页有空态。
        assertEquals("会话栏空表也要有空态（横条与全部会话页各一处）", 2, visibleTextCount("还没有对比会话"))
    }

    /**
     * 「全部会话」页的空态必须落在页头之下（真机 2026-12-03：删掉最后一个会话后，
     * 「还没有对比会话」与「← 全部会话」叠在一起）。
     *
     * 判据是几何而不是源码：顶栏是叠在内容之上的（玻璃条要采样），页头高度只能靠容器的
     * 顶部内边距让出来；空态裸着放就会贴到屏幕顶。两个文本节点都要满足——横条那处在滚动列里
     * 本来就满足，这一页那处目前不满足，故本门两态可分。
     */
    @Test
    fun emptySessionPageHintStartsBelowTheTopBar() {
        showHome(sessions = emptyList())

        clickTab("历史")
        composeRule.onNodeWithText("全部").performClick()
        composeRule.waitForIdle()

        val minTopPx = with(composeRule.density) { com.paneplay.feature.compare.TopBarGlassHeight.roundToPx() }
        val tops = composeRule.onAllNodesWithText("还没有对比会话").fetchSemanticsNodes()
            .map { it.boundsInRoot.top }
        assertTrue("必须能取到两处空态标题，实测 ${tops.size} 处", tops.size == 2)
        tops.forEach { top ->
            assertTrue(
                "空态标题顶部 $top px 不得进入页头（${minTopPx}px）之内",
                top >= minTopPx,
            )
        }
    }

    /**
     * 同一处空态在**宽屏**（480dp，用户那台 1440px 实机）上也必须落在页头之下。
     *
     * 为什么单列一条：390dp 下过不代表宽屏下过——这一页的页头高度是常量，但空态的容器
     * 是 `fillMaxWidth` 的懒加载列表，宽度变了会改变文案折行数（副标题在 390dp 折两行、
     * 480dp 折一行），高度随之变。判据仍是「标题顶部不进入页头」，与窄屏那条同源。
     */
    @Test
    fun emptySessionPageHintStaysBelowTheTopBarOnWideScreens() {
        org.robolectric.RuntimeEnvironment.setQualifiers("+w480dp-h1000dp-xhdpi")
        showHome(sessions = emptyList())

        clickTab("历史")
        composeRule.onNodeWithText("全部").performClick()
        composeRule.waitForIdle()

        // 前提：这一条必须真的跑在 480dp 上，否则它与窄屏那条重复（`setQualifiers` 失败是静默的）
        val widthDp = with(composeRule.density) {
            composeRule.onRoot().fetchSemanticsNode().size.width / density
        }
        assertTrue("本门必须在 480dp 宽度下跑，实测 ${widthDp.toInt()}dp", widthDp >= 470f)

        val minTopPx = with(composeRule.density) { com.paneplay.feature.compare.TopBarGlassHeight.roundToPx() }
        val tops = composeRule.onAllNodesWithText("还没有对比会话").fetchSemanticsNodes()
            .map { it.boundsInRoot.top }
        assertTrue("必须能取到两处空态标题，实测 ${tops.size} 处", tops.size == 2)
        tops.forEach { top ->
            assertTrue("宽屏下空态标题顶部 $top px 不得进入页头（${minTopPx}px）之内", top >= minTopPx)
        }
    }

    /**
     * 会话删除 = 乐观移除 + 底部撤销（用户 2026-12-01 选「方向二」，与视频删除同一套）。
     *
     * 判据两态可分（旧实现＝行原地塌成矮条、行数不变、没有底部提示）：
     * 删除后同一文本节点必须为 0、提示必须出现；点「撤销」后行按原样回来。
     */
    @Test
    fun deletingASessionRemovesTheRowAndTheBottomNoticeUndoesIt() {
        val only = session("one", "会话一", 2L)
        var list by mutableStateOf(listOf(only))
        var notice by mutableStateOf<SessionDeleteNotice?>(null)
        showHome(
            sessionsProvider = { list },
            sessionDeleteNoticeProvider = { notice },
            onRequestSessionDelete = { target ->
                list = list.filterNot { it.id == target.id }
                notice = SessionDeleteNotice(count = 1, token = 1L)
            },
            onUndoSessionDeletes = {
                list = listOf(only)
                notice = null
            },
        )

        clickTab("历史")
        composeRule.onNodeWithText("全部").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("更多操作").performClick()
        composeRule.onNodeWithText("删除").performClick()
        composeRule.waitForIdle()

        assertEquals("行必须在这一拍就从列表消失", 0, visibleTextCount("会话一"))
        assertEquals("底部必须挂「已删除 1 个会话」提示", 1, visibleTextCount("已删除 1 个会话"))

        composeRule.onNodeWithText("撤销").performClick()
        composeRule.waitForIdle()

        // 2 处：历史页横条上的会话卡 + 全部会话页的行（覆盖页开着时底页仍在组合里）
        assertEquals("撤销后行按原样回来（横条与全部会话页各一处）", 2, visibleTextCount("会话一"))
        assertEquals("提示要收起", 0, visibleTextCount("已删除 1 个会话"))
    }

    @Test
    fun tappingAHistoryRowAsksTheHostToOpenIt() {
        showHome(recentVideos = recentVideos)
        clickTab("历史")

        composeRule.onNodeWithText("前天看的片子.mp4").performClick()
        composeRule.waitForIdle()

        assertEquals("点历史行必须回调宿主开播放页", 1, openedRecents.get())
        assertEquals(
            "交出去的必须是**被点的那一支**（不是列表第一条）",
            "content://media/external/video/media/12",
            openedRecent?.uri,
        )
    }

    // ── 「隐藏文件/目录」开关与「所有文件访问」出口 ─────────────────────────────

    private fun libraryWithAllFilesAccess(granted: Boolean) = LibraryUiState(
        permissionGranted = true,
        videos = listOf(testLibraryVideo(1L, "春日影像.mp4")),
        allFilesAccess = granted,
    )

    /**
     * 未授予「所有文件访问」时，顶栏溢出菜单里必须有出口。
     *
     * 2026-11-17 用户要求删掉那条常驻的「查到 N 个隐藏视频」提示条；但隐藏目录里的视频没有这条
     * 权限就物理上不可见，出口不能一起丢 —— 它迁到了溢出菜单。这条门锁的是「出口还在」。
     */
    @Test
    fun allFilesAccessIsOfferedFromTheOverflowMenuWhenMissing() {
        val requests = AtomicInteger()
        showHome(
            library = libraryWithAllFilesAccess(granted = false),
            callbacks = testLibraryCallbacks(onRequestAllFilesAccess = { requests.incrementAndGet() }),
        )

        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("授予「所有文件访问」…").performClick()
        composeRule.waitForIdle()
        assertEquals("菜单项必须真的回调宿主去开系统设置页", 1, requests.get())
    }

    /** 对照组：已授权时不得出现该项（否则是个点了没反应的菜单项）。 */
    @Test
    fun allFilesAccessEntryIsAbsentOnceGranted() {
        showHome(library = libraryWithAllFilesAccess(granted = true))

        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.waitForIdle()
        assertEquals(
            "已授权时不得再给授权入口",
            0,
            composeRule.onAllNodesWithText("授予「所有文件访问」…").fetchSemanticsNodes().size,
        )
    }

    /**
     * 树形模式下、**已经在选择态**时点第二个视频：必须是「选中」而不是「播放」（真机回归 32）。
     *
     * 判据两条一起看：① 宿主**没有**收到 `onOpenVideo`；② 顶栏计数从 1 变 2。
     * 只判 ① 不够（点击被吞掉也不播），只判 ② 也不够（播了又选中会同时成立）。
     */
    @Test
    fun tappingASecondVideoWhileSelectingTogglesInsteadOfPlayingEvenInTreeMode() {
        val opened = mutableListOf<String>()
        // 树形下视频在文件夹里，必须先展开那一层才看得到（与 folderTreeExpanded 出图同一条路径）
        val videos = listOf(
            testLibraryVideo(1, "a.mp4", folderPath = "Movies"),
            testLibraryVideo(2, "b.mp4", folderPath = "Movies"),
        )
        showHome(
            library = LibraryUiState(
                permissionGranted = true,
                videos = videos,
                contentMode = LibraryContentMode.FOLDER_TREE,
            ),
            callbacks = testLibraryCallbacks(onOpenVideo = { video, _ -> opened += video.displayName }),
        )
        composeRule.onAllNodesWithContentDescription("展开").onFirst().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("a.mp4").performTouchInput { longClick() }
        composeRule.onNodeWithText("已选择 1").assertExists()

        composeRule.onNodeWithText("b.mp4").performTouchInput { click() }

        assertEquals("选择态里点第二个视频不得触发播放（树形曾漏掉这条判断）", emptyList<String>(), opened)
        composeRule.onNodeWithText("已选择 2").assertExists()
    }

    /** 声道数的说法（图六那行）：只有 1/2 有固定叫法，其余给「N 声道」，读不出来整格不画。 */
    @Test
    fun channelCountGetsAReadableName() {
        assertEquals("单声道", channelLabel(1))
        assertEquals("立体声", channelLabel(2))
        assertEquals("6 声道", channelLabel(6))
        assertNull("读不出来时整格不画", channelLabel(null))
        assertNull("0 / 负数当读不出来，不许画「0 声道」", channelLabel(0))
    }

    // ── 30：收藏的四个界面契约 ─────────────────────────────────────────────────

    /**反映「已收藏」，再点 = **取消收藏**，且动作结束必须退出选择态（用户拍板：收藏完收起控件）。 */
    @Test
    fun theStarShowsFavoritedStateAndTappingItCancels() {
        val deleted = mutableListOf<Set<Long>>()
        showHome(
            library = LibraryUiState(permissionGranted = true, videos = listOf(testLibraryVideo(1, "a.mp4"))),
            favorites = listOf(
                testFavoriteItem(
                    id = 7,
                    title = "a.mp4",
                    targetKey = "content://media/external/video/media/1",
                ),
            ),
            favoriteCallbacks = testFavoriteCallbacks(onDelete = { deleted += it }),
        )

        composeRule.onNodeWithText("a.mp4").performTouchInput { longClick() }
        composeRule.onNodeWithContentDescription("取消收藏").assertExists()
        composeRule.onNodeWithContentDescription("取消收藏").performClick()

        assertEquals("取消收藏必须把对应的收藏项 id 传出去", listOf(setOf(7L)), deleted)
        assertEquals(
            "收藏动作结束后必须退出选择态（真机反馈：收藏完控件还开着）",
            0,
            visibleTextCount("已选择 1"),
        )
    }

    /** 未收藏时仍是「加入收藏」动作。 */
    @Test
    fun theStarStaysAnAddActionWhenNothingIsFavoritedYet() {
        var added = 0
        showHome(
            library = LibraryUiState(permissionGranted = true, videos = listOf(testLibraryVideo(1, "a.mp4"))),
            onFavoriteVideos = { added += it.size },
        )
        composeRule.onNodeWithText("a.mp4").performTouchInput { longClick() }
        composeRule.onNodeWithContentDescription("收藏").performClick()

        assertEquals("未收藏时点应是加入收藏", 1, added)
        assertEquals(0, visibleTextCount("已选择 1"))
    }

    /** 收藏页：根级**不画**面包屑（那行等于一条没信息的副标题），进夹子后要保留它做导航。 */
    @Test
    fun theFavoritesFolderGetsItsOwnTopBarInsteadOfAnInPageBreadcrumb() {
        showHome(
            library = LibraryUiState(
                permissionGranted = true,
                videos = listOf(testLibraryVideo(1, "影片甲.mp4")),
            ),
            favorites = listOf(
                testFavoriteItem(id = 1, title = "动画", kind = FavoriteKind.FOLDER),
                testFavoriteItem(
                    id = 2,
                    title = "影片甲.mp4",
                    parentId = 1,
                    targetKey = "content://media/external/video/media/1",
                ),
            ),
        )
        composeRule.onNodeWithText("收藏").performClick()
        composeRule.waitForIdle()
        assertEquals(
            "根级不该有夹内顶栏的返回箭头",
            0,
            composeRule.onAllNodesWithContentDescription("返回").fetchSemanticsNodes().size,
        )

        composeRule.onNodeWithText("动画").performClick()
        composeRule.waitForIdle()
        assertEquals(
            "进了收藏夹：夹内页自带顶栏「← + 夹名」",
            1,
            composeRule.onAllNodesWithContentDescription("返回").fetchSemanticsNodes().size,
        )
        assertEquals(
            "而且只此一处 —— 页内再画一行面包屑就是同一页两个返回入口（2026-10-31 出图发现）",
            0,
            composeRule.onAllNodesWithContentDescription("返回上一级").fetchSemanticsNodes().size,
        )
    }

    // ── 31：显示方式面板（树形强制列表 / 禁用网格 / 图标联动） ──────────────

    /** 生效布局：树形下**一律列表**，且**不改**落盘偏好（切回去他的网格选择还在）。 */
    @Test
    fun treeModeAlwaysResolvesToTheListView() {
        assertEquals(
            "树形下即使存的是网格，生效值也必须是列表（树形行有缩进与展开箭头，网格铺不下）",
            LibraryViewMode.LIST,
            resolvedViewMode(LibraryContentMode.FOLDER_TREE, LibraryViewMode.GRID),
        )
        assertEquals(
            "平铺/文件夹要尊重用户存的选择",
            LibraryViewMode.GRID,
            resolvedViewMode(LibraryContentMode.FLAT, LibraryViewMode.GRID),
        )
        assertEquals(
            LibraryViewMode.GRID,
            resolvedViewMode(LibraryContentMode.FOLDER, LibraryViewMode.GRID),
        )
    }

    /** 设置开着时，首页那条顶栏必须**让位**（真机图 28091：它压在「设置」标题上方）。 */
    @Test
    fun settingsTakesOverTheTopBar() {
        showHome(settingsOpen = true)
        composeRule.waitForIdle()
        // 顶栏独有的两个入口（搜索、视图切换）都不该在画面上
        composeRule.onNodeWithContentDescription("搜索").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("切换视图").assertDoesNotExist()
        composeRule.onNodeWithText("设置").assertExists()
    }

    /** 「布局」合并成一条：点一次，**视频与文件夹一起变**（照 only_player，用户要求）。 */
    @Test
    fun layoutRowAppliesToBothVideoAndFolderModes() {
        val videoChanges = mutableListOf<LibraryViewMode>()
        val folderChanges = mutableListOf<LibraryViewMode>()
        showHome(
            library = LibraryUiState(
                permissionGranted = true,
                videos = listOf(testLibraryVideo(1, "a.mp4")),
                contentMode = LibraryContentMode.FLAT,
                viewMode = LibraryViewMode.LIST,
                folderViewMode = LibraryViewMode.LIST,
            ),
            callbacks = testLibraryCallbacks(
                onViewModeChange = { videoChanges += it },
                onFolderViewModeChange = { folderChanges += it },
            ),
        )
        composeRule.onNodeWithContentDescription("显示方式").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("网格").onFirst().performClick()
        composeRule.waitForIdle()
        assertEquals("视频布局要变", listOf(LibraryViewMode.GRID), videoChanges)
        assertEquals(
            "文件夹布局必须**同一次**一起变（合并成一条的意义就在这里）",
            listOf(LibraryViewMode.GRID),
            folderChanges,
        )
    }

    /** 树形下「网格」选项必须**不可用**（点了不改布局）。 */
    @Test
    fun gridOptionIsDisabledInTreeMode() {
        val changes = mutableListOf<LibraryViewMode>()
        showHome(
            library = LibraryUiState(
                permissionGranted = true,
                videos = listOf(testLibraryVideo(1, "a.mp4")),
                contentMode = LibraryContentMode.FOLDER_TREE,
                viewMode = LibraryViewMode.LIST,
            ),
            callbacks = testLibraryCallbacks(onViewModeChange = { changes += it }),
        )
        composeRule.onNodeWithContentDescription("显示方式").performClick()
        composeRule.waitForIdle()
        // 布局合并成一条后「网格」只剩一处（原先视频/文件夹各一份）；仍用 onFirst 以防将来再加
        composeRule.onAllNodesWithText("网格").onFirst().performClick()
        composeRule.waitForIdle()
        assertEquals("树形下网格必须禁用（点了不该改布局）", emptyList<LibraryViewMode>(), changes)
    }

    /**
     * 对照组：同一个「网格」选项在平铺下**必须可用**。
     *
     * 没有这条，禁用那枚门在「装置根本没接到回调」时也会绿（区分装置坏了与分支坏了）。
     */
    @Test
    fun gridOptionStaysAliveInFlatMode() {
        val changes = mutableListOf<LibraryViewMode>()
        showHome(
            library = LibraryUiState(
                permissionGranted = true,
                videos = listOf(testLibraryVideo(1, "a.mp4")),
                contentMode = LibraryContentMode.FLAT,
                viewMode = LibraryViewMode.LIST,
            ),
            callbacks = testLibraryCallbacks(onViewModeChange = { changes += it }),
        )
        composeRule.onNodeWithContentDescription("显示方式").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("网格").onFirst().performClick()
        composeRule.waitForIdle()
        assertEquals("平铺下网格必须可用", listOf(LibraryViewMode.GRID), changes)
    }

    /** 历史行的 ⋮ → 「从历史中移除」必须把**那一条**交给宿主（不能误删别的）。 */
    @Test
    fun theHistoryRowMenuAsksTheHostToRemoveExactlyThatEntry() {
        val removed = mutableListOf<String>()
        showHome(
            recentVideos = listOf(
                RecentVideo(uri = "content://media/external/video/media/1", displayName = "甲.mp4", lastPlayedAtMs = 1L),
                RecentVideo(uri = "content://media/external/video/media/2", displayName = "乙.mp4", lastPlayedAtMs = 2L),
            ),
            onRemoveRecentVideo = { removed += it.uri },
        )
        clickTab("历史")
        composeRule.waitForIdle()

        // 两行各有一个「更多操作」，取第二个 = 「乙.mp4」那一行
        composeRule.onAllNodesWithContentDescription("更多操作")[1].performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("从历史中移除").performClick()
        composeRule.waitForIdle()

        assertEquals(
            "移除的必须是点开那一行（按位置取第二个，判据是 uri 而不是位置）",
            listOf("content://media/external/video/media/2"),
            removed,
        )
    }

    // ── ⑦ 历史播放（第二半）：段切换器 ──────────────────────────────────────

    /** 段切换器必须**居中**（真机要求：原来是左对齐裸排胶囊）。量几何，不看代码。 */
    /** 列表向下滚时切换器收起（滑出视野）；这是"滑动时会收起"的机器判据。 */

    /**
     * 「上次播放的那一条」必须是**时间戳最大的**，不是列表第一行。
     *
     * 夹具刻意把最新的放在**最后一位**：写成 `videos.first()` 的实现会在这里失败，
     * 而这在界面上只表现为「强调色标在了另一支上」——真机上很难发现。
     */
    @Test
    fun theHighlightedHistoryRowIsTheMostRecentlyPlayedNotTheFirst() {
        fun play(id: Int, at: Long) = RecentVideo(
            uri = "content://media/external/video/media/$id",
            displayName = "v$id.mp4",
            lastPlayedAtMs = at,
        )
        val older = play(1, 1_000L)
        val newest = play(2, 9_000L)
        val middle = play(3, 5_000L)
        assertEquals(
            "要取时间戳最大的那条（不是首行）",
            newest.uri,
            lastPlayedUri(listOf(newest, older, middle)),
        )
        assertEquals("顺序不影响结果", newest.uri, lastPlayedUri(listOf(older, middle, newest)))
        assertNull("没有记录时不给高亮", lastPlayedUri(emptyList()))
    }
}
