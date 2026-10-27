package com.guanlan.compare.feature.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.guanlan.compare.session.ComparisonSession
import com.guanlan.compare.session.FavoriteKind
import com.guanlan.compare.session.RecentVideo
import com.guanlan.compare.ui.glass.BottomBarStyle
import com.guanlan.compare.ui.theme.VideoCompareTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 首页外壳与新视频库的**离线出图**（给人看、无断言）。
 *
 * 为什么单独一个文件而不是塞进 `ui/PreviewRenderTest`：那一份的全部场景共用**一次** `setContent`
 * （切的是画面内的瞬时状态）。首页外壳与它是两套挂载物，共用一个 `setContent` 做不到，
 * 而 Compose 一个测试只允许调一次 `setContent`。跑法：
 * `./gradlew testDebugUnitTest --tests "*HomeRenderTest*" -Proborazzi.test.record=true`
 * 出图在 `app/build/roborazzi/`。
 *
 * ⚠ 缩略图在这一层必然是占位（Robolectric 没有系统媒体库，`loadThumbnail` 取不到）；
 * 这里要看的是**版式**：行高、名称截断、副标题、时长角标的位置、网格列数、底栏两档的容器差异、
 * 320dp 与 200% 字阶下的溢出。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class HomeRenderTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var library by mutableStateOf(LibraryUiState())
    private var settingsOpenState by mutableStateOf(false)
    private var style by mutableStateOf(BottomBarStyle.MD3)

    private val sessions = listOf(
        ComparisonSession(
            id = "one",
            name = "春日影像 对比",
            updatedAtMs = 1_715_000_000_000L,
            videoUris = emptyList(),
            referenceSource = "video-0",
            audioSource = "video-0",
            offsetsMs = emptyList(),
            stepMs = 500L,
            audioVolumePercent = 100L,
        ),
    )

    private val videos = listOf(
        testLibraryVideo(1L, "春日影像_最终版_4K60.mp4", 1_067_554_458L, ms(2024, 3, 16), 1_562_000L, "Movies/2024"),
        testLibraryVideo(2L, "夜幕下的城市延时摄影.mkv", 2_147_483_648L, ms(2024, 4, 2), 8_400_000L, "Movies/2024"),
        testLibraryVideo(3L, "海边夏日.mp4", 12_582_912L, ms(2023, 12, 31), 62_000L, "Download"),
        testLibraryVideo(4L, "Interstellar.2014.2160p.HDR.mkv", 42_000_000_000L, ms(2023, 8, 20), 10_200_000L, "Movies/电影"),
        // 竖屏视频：宽度小于高度（播放页按它决定进竖屏还是横屏）
        testLibraryVideo(5L, "竖屏短片.mp4", 5_242_880L, ms(2024, 1, 5), 0L, "Movies/手机", width = 1080, height = 1920),
        testLibraryVideo(6L, "会议记录_2.mp4", 524_288_000L, ms(2024, 7, 18), 3_600_000L, "Download"),
    )

    /** 最近播放：混了「有进度」与「没进度」两条，进度细条那条要与没有的一眼分开。 */
    private val recentVideos = listOf(
        RecentVideo("content://media/external/video/media/11", "上周看的片子.mp4", 1_715_000_000_000L, 1_562_000L, 640_000L),
        RecentVideo("content://media/external/video/media/12", "夜幕下的城市延时摄影.mkv", 1_714_000_000_000L, 8_400_000L, -1L),
        RecentVideo("content://media/external/video/media/13", "一部名字很长很长的纪录片_4K_最终版.mkv", 1_713_000_000_000L, 10_200_000L, 8_000_000L),
        RecentVideo("content://media/external/video/media/14", "海边夏日.mp4", 1_712_000_000_000L, 62_000L, -1L),
    )

    private fun ms(year: Int, month: Int, day: Int): Long {
        val calendar = java.util.Calendar.getInstance()
        calendar.clear()
        calendar.set(year, month - 1, day, 12, 0, 0)
        return calendar.timeInMillis
    }

    private fun show(
        fontScale: Float = 1f,
        recent: List<RecentVideo> = recentVideos,
        favorites: List<com.guanlan.compare.session.FavoriteItem> = emptyList(),
        settingsOpen: Boolean = false,
    ) {
        settingsOpenState = settingsOpen
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                VideoCompareTheme {
                    Box(Modifier.fillMaxSize()) {
                        HomeScreen(
                            sessions = sessions,
                            onRestoreRecentSession = {},
                            onRequestSessionDelete = {},
                            pendingSessionDeleteIds = emptySet(),
                            onUndoSessionDelete = {},
                            onRenameSession = { _, _ -> },
                            statusMessage = null,
                            onDismissStatus = {},
                            onOpenSettings = {},
                        predictiveBackEnabled = false,
                            library = library,
                            libraryCallbacks = testLibraryCallbacks(),
                            favorites = favorites,
                            favoriteCallbacks = testFavoriteCallbacks(),
                            onFavoriteVideos = {},
                            bottomBarStyle = style,
                            settingsOpen = settingsOpenState,
                            onCloseSettings = {},
                            settingsContent = { _ ->
                                androidx.compose.material3.Surface(
                                    Modifier.fillMaxSize(),
                                    color = androidx.compose.ui.graphics.Color(0xFFF7F2FA),
                                ) {
                                    androidx.compose.material3.Text(
                                        "设置页（占位）",
                                        modifier = Modifier.padding(24.dp),
                                    )
                                }
                            },
                            onStartComparison = {},
                            recentVideos = recent,
                            onRemoveRecentVideo = {},
                            onOpenRecentVideo = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }


    /**
     * 点底栏那一项：**按 `Role = Tab` 过滤**再点。
     *
     * 不能直接用 `onNodeWithText("历史")`：`hasText` 是**子串**匹配，切过去之后顶栏标题
     * 「历史播放」也会命中，于是「Expected exactly 1 node but found 2」。
     * 参数用底栏**短标签**（320dp×200% 下更长的会被截断，见 `HomeTab.bottomBarLabel`）。
     */
    private fun clickBottomBarTab(label: String) {
        composeRule.onAllNodes(
            hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab),
        )[0].performClick()
        composeRule.waitForIdle()
    }

    private fun shoot(name: String) {
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/$name.png")
    }

    /**
     * 设置页开着时底栏**仍画在页面之上**（底栏从 Scaffold 槽搬到根层后的回归图）：
     * 搬错了会变成被整窗页盖住 —— 观感是"进设置底栏就没了"。
     */
    @Test
    fun homeSettingsOpenKeepsTheDockedBarAboveThePage() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show(settingsOpen = true)
        shoot("home-settings-open-bar-390")
    }

    /**
     * 设置页滑入的**中段**一帧：页面此刻应仍向右偏着、且半透明 —— 证明进场是「滑 + 淡」而不是硬切。
     */
    @Test
    fun homeSettingsSlidesIn() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        composeRule.mainClock.autoAdvance = false
        show(settingsOpen = false)
        settingsOpenState = true
        composeRule.mainClock.advanceTimeBy(80L)
        composeRule.onRoot().captureRoboImage("build/roborazzi/home-settings-slide-80ms.png")
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/home-settings-slide-done.png")
    }

    /** 库页 ⋮ 菜单：共用件之后的观感（16dp 圆角 + 宽度随内容）。Popup 是独立窗口，单独拍。 */
    @Test
    fun libraryOverflowMenu() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show()
        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.waitForIdle()
        // Robolectric 的整屏截图**包含 Popup 窗口**，拍一张即可（菜单位置也在这张里）
        composeRule.onRoot().captureRoboImage("build/roborazzi/home-overflow-menu-390.png")
    }

    /** 「显示方式」面板：五组选项在 390dp 下的排布（选择器横滚 + 左右边缘渐隐）。 */
    @Test
    fun displayModeSheet() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show()
        composeRule.onNodeWithContentDescription("显示方式").performClick()
        shoot("home-display-sheet-390")
    }

    /** 刷新中：标题后面那枚转圈（用户要的「刷新有反馈」）。 */
    @Test
    fun homeRefreshing() {
        library = LibraryUiState(permissionGranted = true, videos = videos, refreshing = true)
        show()
        shoot("home-refreshing-390")
    }

    /** 最坏组合：320dp + 200% 字阶下转圈不得把标题挤断、也不得推走动作图标。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun homeRefreshingAtNarrowAndLargeFont() {
        library = LibraryUiState(permissionGranted = true, videos = videos, refreshing = true)
        show(fontScale = 2f)
        shoot("home-refreshing-320-font200")
    }

    /** 打开「帧率」显示项后的行（整档写 24fps、非整档写 23.98fps）。 */
    @Test
    fun homeListWithFrameRateField() {
        library = LibraryUiState(
            permissionGranted = true,
            videos = videos.mapIndexed { index, video ->
                video.copy(frameRate = if (index % 2 == 0) 24f else 23.976f)
            },
            displayFields = LibraryDisplayField.DEFAULT + LibraryDisplayField.FRAME_RATE,
        )
        show()
        shoot("home-list-framerate-390")
    }

    /** 最坏组合：320dp 窄屏 + 200% 字阶下的同一面板（选项标签是溢出的第一现场）。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun displayModeSheetAtNarrowAndLargeFont() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show(fontScale = 2f)
        composeRule.onNodeWithContentDescription("显示方式").performClick()
        shoot("home-display-sheet-320-font200")
    }

    /** 视频信息面板：长按进选择态后点顶栏「视频信息」（Robolectric 无真容器 → 出的是失败态）。 */
    @Test
    fun videoInfoSheet() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show()
        composeRule.onNodeWithText(videos.first().displayName).performTouchInput { longClick() }
        composeRule.onNodeWithContentDescription("视频信息").performClick()
        shoot("home-video-info-390")
    }

    /** 「管理文件夹」勾选面板：目录树 + 复选框在 390dp 下的排布。 */
    @Test
    fun folderScopeSheet() {
        // 34 之后入口在设置页（媒体库组），而设置页整屏属于另一个出图测试；这里只关心**面板本身**
        // 长什么样，所以直接渲染面板 —— 比"从设置页点两层进去"更能盯住这一屏的可读性。
        composeRule.setContent {
            VideoCompareTheme {
                FolderScopePage(
                    kind = FolderScopeKind.EXCLUDED,
                    predictiveBackEnabled = false,
                    videos = videos,
                    selected = emptySet(),
                    onSelectionChange = {},
                    onDismiss = {},
                )
            }
        }
        shoot("home-scope-excluded-390")
    }

    /** 树形目录：展开两级后的缩进与层级读数。 */
    @Test
    fun folderTreeExpanded() {
        library = LibraryUiState(
            permissionGranted = true,
            videos = videos,
            contentMode = LibraryContentMode.FOLDER_TREE,
        )
        show()
        // 展开第一层：树形模式的展开是**点文件夹行**（不是下钻），箭头带「展开」语义
        composeRule.onAllNodesWithContentDescription("展开").onFirst().performClick()
        shoot("home-folder-tree-390")
    }

    /** 320dp 窄屏 + MD3 底栏：最窄档下名称截断与时长角标是否还读得清。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun homeListNarrowMd3() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        style = BottomBarStyle.MD3
        show()
        shoot("home-list-320-md3")
    }

    /**
     * 390dp + **MD3** 底栏。
     *
     * ⚠ 两档**胶囊玻璃**底栏在本通道里出不了图，且这是平台限制而不是本页的缺陷：
     * `backdrop` 库的 AGSL 着色器在 Robolectric 下编译不过（实测报
     * `IllegalArgumentException: error: 4: 'color' is not a valid layout qualifier`），
     * 与 `docs/rules-ui.md`「离线出图看不到真折射」记的是同一条。
     * 故这两档的观感只能靠**真机确认**（同一节把它列在必须真机确认的清单里），
     * 离线这一侧由 `BottomBarGlassModeTest`（逐档参数）+ `HomeShellTest`（档位切换行为）兜住。
     */
    @Test
    fun homeListWideMd3() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        style = BottomBarStyle.MD3
        show()
        shoot("home-list-390-md3")
    }

    /** 网格档 → 文件夹列表 → 文件夹列表的网格形态：三张图比同一份数据的不同排布。 */
    @Test
    fun homeGridAndFolders() {
        library = LibraryUiState(
            permissionGranted = true,
            videos = videos,
            viewMode = LibraryViewMode.GRID,
        )
        show()
        shoot("home-grid-390")

        library = library.copy(contentMode = LibraryContentMode.FOLDER, viewMode = LibraryViewMode.LIST)
        shoot("home-folders-list-390")

        library = library.copy(viewMode = LibraryViewMode.GRID)
        shoot("home-folders-grid-390")
    }

    /** 未授权引导 → 空态：两个版式的文案都不得溢出。 */
    @Test
    fun homePermissionThenEmpty() {
        library = LibraryUiState(permissionGranted = false)
        show()
        shoot("home-permission-390")

        library = LibraryUiState(permissionGranted = true, videos = emptyList())
        shoot("home-empty-390")
    }

    /** 横屏（640dp 起算大屏档）：行宽是否被拉得难读、顶栏动作是否还排得下。 */
    @Test
    @Config(sdk = [34], qualifiers = "w640dp-h360dp-xhdpi")
    fun homeListLandscape() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show()
        shoot("home-list-640-landscape")
    }

    /** 320dp + 200% 字阶：底栏标签与行内读数在最坏组合下的溢出检查。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun homeListFont200Narrow() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show(fontScale = 2f)
        shoot("home-list-320-font200")
    }

    /**
     * 选择态（两路）：选择栏取代底栏、右边出「开始」、左边两枚可移除胶囊。
     *
     * 这一态只能靠**交互**进（选择态住在 `HomeScreen` 内部），所以这里真的长按 + 点一行。
     */
    @Test
    fun homeSelectionDockTwoRows() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show()
        composeRule.onNodeWithText("春日影像_最终版_4K60.mp4").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("夜幕下的城市延时摄影.mkv").performClick()
        composeRule.waitForIdle()
        shoot("home-selection-2-390")
    }

    /** 选择态（四路，到上限）：左半横滑条装满时的截断与间距。 */
    @Test
    fun homeSelectionDockFourRows() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show()
        composeRule.onNodeWithText("春日影像_最终版_4K60.mp4").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("夜幕下的城市延时摄影.mkv").performClick()
        composeRule.onNodeWithText("海边夏日.mp4").performClick()
        composeRule.onNodeWithText("会议记录_2.mp4").performClick()
        composeRule.waitForIdle()
        shoot("home-selection-4-390")
    }

    /** 搜索态：顶栏换成输入框、列表只剩命中项。 */
    @Test
    fun homeSearchActive() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show()
        composeRule.onNodeWithContentDescription("搜索视频").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("影")
        composeRule.waitForIdle()
        shoot("home-search-390")
    }

    /**
     * 「历史播放」页的**播放记录**栏（含一条带进度的、一条没有的）。
     *
     * 默认 tab 是「视频」，此时顶栏标题不是「历史播放」，故可以按文本直接点底栏那一项。
     */
    @Test
    fun homeHistoryTab() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show()
        clickBottomBarTab("历史")
        composeRule.waitForIdle()
        shoot("home-history-390")
    }

    /** 同一页的**对比会话**栏（点顶部胶囊切过去）。 */
    @Test
    fun homeHistorySessionsSection() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show()
        clickBottomBarTab("历史")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("对比会话").performClick()
        composeRule.waitForIdle()
        shoot("home-history-sessions-390")
    }

    /** 「历史播放」页在播放记录为空时：**画自己的空态**（改前是什么都不画）。 */
    @Test
    fun homeHistoryTabWithoutRecentVideos() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show(recent = emptyList())
        clickBottomBarTab("历史")
        composeRule.waitForIdle()
        shoot("home-history-empty-390")
    }

    /** 「收藏」页空态（新 tab）。 */
    @Test
    fun homeFavoritesEmpty() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show()
        composeRule.onNodeWithText("收藏").performClick()
        composeRule.waitForIdle()
        shoot("home-favorites-empty-390")
    }

    /**
     * 「收藏」页有内容：一个收藏夹 + 一条**找得到**的视频 + 一条**失联**的视频。
     *
     * 失联那条必须与其它两条一眼分开（它是「文件被删/移走」这一态的唯一样张）。
     */
    @Test
    fun homeFavoritesWithItems() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show(
            favorites = listOf(
                testFavoriteItem(id = 1, title = "动画", kind = FavoriteKind.FOLDER),
                testFavoriteItem(
                    id = 2,
                    title = videos.first().displayName,
                    targetKey = "content://media/external/video/media/${videos.first().id}",
                ),
                testFavoriteItem(id = 3, title = "已经删掉的片子.mp4", targetKey = "/gone/gone.mp4"),
            ),
        )
        composeRule.onNodeWithText("收藏").performClick()
        composeRule.waitForIdle()
        shoot("home-favorites-390")
    }

    /**
     * 本轮新增的三处 UI 在**最坏组合**（320dp 窄屏 + 200% 字阶）下的样子。
     *
     * 为什么单独出：790 那条只覆盖 390dp；这三处的溢出风险各不一样 ——
     * 视频信息面板是**两列字段**（「大小 / 时长」并排，大字阶最容易撞），
     * 收藏页有**缩进层级 + 失联红字 + 行尾 ⋮**，历史页有**进度条 + 「看到 mm:ss / mm:ss」长副标题**。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun videoInfoSheetAtNarrowAndLargeFont() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show(fontScale = 2f)
        composeRule.onNodeWithText(videos.first().displayName).performTouchInput { longClick() }
        composeRule.onNodeWithContentDescription("视频信息").performClick()
        shoot("home-video-info-320-font200")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun favoritesAtNarrowAndLargeFont() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show(
            fontScale = 2f,
            favorites = listOf(
                testFavoriteItem(id = 1, title = "动画", kind = FavoriteKind.FOLDER),
                testFavoriteItem(
                    id = 2,
                    title = videos.first().displayName,
                    targetKey = "content://media/external/video/media/${videos.first().id}",
                ),
                testFavoriteItem(id = 3, title = "已经删掉的片子.mp4", targetKey = "/gone/gone.mp4"),
            ),
        )
        composeRule.onNodeWithText("收藏").performClick()
        composeRule.waitForIdle()
        shoot("home-favorites-320-font200")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun historyAtNarrowAndLargeFont() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show(fontScale = 2f)
        clickBottomBarTab("历史")
        composeRule.waitForIdle()
        shoot("home-history-320-font200")
    }

    /**
     * 35：**进入文件夹之后**这一屏（内容层压住总览）。
     *
     * 这一屏是图三那个 bug 的正脸：内容层没有不透明底时，底下的总览文字会透过来与视频名叠在一起。
     * 出图比机器判据可靠 —— 遮挡关系语义树看不出来（见同名的结构门注释）。
     */
    @Test
    fun folderContentOverFolderOverview() {
        // 夹具本身没有 folderPath（平铺用），这里现造一份「都在 Movies 里」的
        library = LibraryUiState(
            permissionGranted = true,
            videos = videos.map { it.copy(folderPath = "Movies") },
            contentMode = LibraryContentMode.FOLDER,
        )
        show()
        composeRule.onNodeWithText("Movies").performClick()
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
        shoot("home-folder-content-390")
    }

    /** 同上的最坏组合：320dp + 200% 字阶（标题最容易与底下总览叠字）。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun folderContentOverFolderOverviewAtNarrowAndLargeFont() {
        library = LibraryUiState(
            permissionGranted = true,
            videos = videos.map { it.copy(folderPath = "Movies") },
            contentMode = LibraryContentMode.FOLDER,
        )
        show(fontScale = 2f)
        composeRule.onNodeWithText("Movies").performClick()
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
        shoot("home-folder-content-320-font200")
    }
}
