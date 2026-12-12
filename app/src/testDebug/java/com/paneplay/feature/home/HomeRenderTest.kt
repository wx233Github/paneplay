package com.paneplay.feature.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.paneplay.feature.home.HomeNotices
import com.paneplay.feature.home.HomeSessionActions
import com.paneplay.feature.home.HomeShellInputs
import com.paneplay.feature.home.HomeTopBarGlass
import com.paneplay.session.ComparisonSession
import com.paneplay.session.FavoriteKind
import com.paneplay.session.RecentVideo
import com.paneplay.ui.glass.BottomBarStyle
import com.paneplay.ui.glass.ToolbarGlassMode
import com.paneplay.ui.theme.PanePlayTheme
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
 * 缩略图在这一层必然是占位（Robolectric 没有系统媒体库，`loadThumbnail` 取不到）；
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
            name = "春日影像对比",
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

    /**
     * 挂载首页。
     *
     * [clockHoldMs] 非空时把 Compose 时钟停住、只推这么多毫秒再拍：动画类场景（例如新增行高亮）
     * 用 `waitForIdle` 会一路跑到动画结束，拍到的永远是「已经退干净」的那一帧。
     */
    private fun show(
        fontScale: Float = 1f,
        recent: List<RecentVideo> = recentVideos,
        favorites: List<com.paneplay.session.FavoriteItem> = emptyList(),
        settingsOpen: Boolean = false,
        folderScope: FolderScopeRequest? = null,
        clockHoldMs: Long? = null,
        videoDeleteNotice: com.paneplay.media.library.VideoDeleteNotice? = null,
    ) {
        settingsOpenState = settingsOpen
        if (clockHoldMs != null) composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                PanePlayTheme {
                    Box(Modifier.fillMaxSize()) {
                        HomeScreen(
                            shell = HomeShellInputs(
                                settingsOpen = settingsOpenState,
                                onOpenSettings = {},
                                onCloseSettings = {},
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
                                videoDeleteNotice = videoDeleteNotice,
                                onUndoVideoDelete = {},
                                sessionDeleteNotice = null,
                                onUndoSessionDeletes = {},
                            ),
                            sessionActions = HomeSessionActions(
                                onRestoreRecentSession = {},
                                onRequestSessionDelete = {},
                                onRenameSession = { _, _ -> },
                            ),
                            folderScope = folderScope,
                            onDismissFolderScope = {},
                            sessions = sessions,
                            predictiveBackEnabled = false,
                            library = library,
                            libraryCallbacks = testLibraryCallbacks(),
                            favorites = favorites,
                            favoriteCallbacks = testFavoriteCallbacks(),
                            onFavoriteVideos = {},
                            onDeleteVideos = {},
                            onRenameVideo = { _, _ -> },
                            bottomBarStyle = style,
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
        if (clockHoldMs != null) {
            composeRule.mainClock.advanceTimeBy(clockHoldMs)
        } else {
            composeRule.waitForIdle()
        }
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
     * 设置页是**内容区目的地**（`HomeDestination.SETTINGS`）：开着时铺满窗口，顶栏与底栏都在外壳里。
     *
     * 这里拍不到「滑入中段」：位移由 `ValueAnimator` 驱动进度，Robolectric 的 compose 时钟
     * （`mainClock.advanceTimeBy`）推不动它 —— 拍到的永远是"已到位"。层级页的动效两态由
     * `PredictivePageBackHostRenderTest.backdropIsDimmedAndShiftedAtMidGesture` 直接摆进度来量；
     * 设置与 tab 之间那段整屏横移没有像素门，只能真机核（判据：转场中底页与前景始终相邻、
     * 中缝不露窗口白底），不再靠截图。
     */
    @Test
    fun homeSettingsPageCoversTheWholeWindow() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show(settingsOpen = true)
        shoot("home-settings-open-390")
    }

    /**
     * 最坏组合：320dp + 200% 字阶下的设置页。
     *
     * 核「设置并入内容区目的地」后三件事没坏：页内标题不被截成半行、分组行不横向溢出、
     * 底栏仍是外壳的一部分（不盖住内容、也不被内容盖住）。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun homeSettingsOpenAtNarrowAndLargeFont() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show(settingsOpen = true, fontScale = 2f)
        shoot("home-settings-open-320-font200")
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

    /**
     * 播放进度画成缩略图里的进度条（三档位置：1/3、接近看完、没看过）。
     *
     * 没看过那一行是**对照组**：它不该有任何进度条（否则每格都挂一条空轨道）。
     */
    @Test
    fun homeListWithWatchProgressBars() {
        library = LibraryUiState(
            permissionGranted = true,
            videos = videos,
            // 进度条受「播放进度」显示项控制（与旧文字项同一个开关），默认集里没有它
            displayFields = LibraryDisplayField.DEFAULT + LibraryDisplayField.PROGRESS,
            recentPositions = mapOf(
                videos[0].uri.toString() to (videos[0].durationMs / 3),
                videos[1].uri.toString() to (videos[1].durationMs - 5_000L),
            ),
        )
        show()
        shoot("home-thumb-progress-390")
    }

    /** 最坏组合：320dp + 200% 字阶下进度条不得盖住时长角标、也不得把行撑高。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun homeListWithWatchProgressBarsAtNarrowAndLargeFont() {
        library = LibraryUiState(
            permissionGranted = true,
            videos = videos,
            displayFields = LibraryDisplayField.DEFAULT + LibraryDisplayField.PROGRESS,
            recentPositions = mapOf(videos[0].uri.toString() to (videos[0].durationMs / 3)),
        )
        show(fontScale = 2f)
        shoot("home-thumb-progress-320-font200")
    }

    /** 新增行高亮：拍在「停住」段（亮起 120ms 之后），用来核「一眼能不能看见」。 */
    @Test
    fun homeListWithNewRowsFlash() {
        library = LibraryUiState(
            permissionGranted = true,
            videos = videos,
            contentRevision = 1,
            addedUris = setOf(videos[0].uri.toString(), videos[1].uri.toString()),
        )
        show(clockHoldMs = 300L)
        shoot("home-new-rows-flash-390")
    }

    /** 最坏组合：320dp + 200% 字阶下同一个高亮不得盖住片名与时长角标。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun homeListWithNewRowsFlashAtNarrowAndLargeFont() {
        library = LibraryUiState(
            permissionGranted = true,
            videos = videos,
            contentRevision = 1,
            addedUris = setOf(videos[0].uri.toString(), videos[1].uri.toString()),
        )
        show(fontScale = 2f, clockHoldMs = 300L)
        shoot("home-new-rows-flash-320-font200")
    }

    /** 删除确认后的那一屏：行已经消失，底部挂着「已删除 N 个视频 · 撤销」。 */
    @Test
    fun homeListAfterDeletingVideos() {
        library = LibraryUiState(
            permissionGranted = true,
            // 两行已经在确认那一刻被乐观移除了（列表上只剩三条）
            videos = videos.drop(2),
        )
        show(
            videoDeleteNotice = com.paneplay.media.library.VideoDeleteNotice(count = 2, token = 1),
        )
        shoot("home-delete-undo-390")
    }

    /** 最坏组合：320dp + 200% 字阶 + 两位数条数，「撤销」不许被挤掉或换行顶高提示条。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun homeDeleteUndoAtNarrowAndLargeFont() {
        library = LibraryUiState(permissionGranted = true, videos = videos.drop(2))
        show(
            fontScale = 2f,
            videoDeleteNotice = com.paneplay.media.library.VideoDeleteNotice(count = 12, token = 1),
        )
        shoot("home-delete-undo-320-font200")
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

    /** 视频库行的标题默认不带扩展名（用户在「显示内容」里开了「扩展名」才有），定位节点要照此取。 */
    private fun rowTitle(fileName: String): String = fileName.substringBeforeLast('.')

    /** 视频信息面板：长按进选择态后点顶栏「视频信息」（Robolectric 无真容器 → 出的是失败态）。 */
    @Test
    fun videoInfoSheet() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show()
        composeRule.onNodeWithText(rowTitle(videos.first().displayName)).performTouchInput { longClick() }
        composeRule.onNodeWithContentDescription("视频信息").performClick()
        shoot("home-video-info-390")
    }

    /** 「管理文件夹」勾选面板：目录树 + 复选框在 390dp 下的排布。 */
    @Test
    fun folderScopeSheet() {
        // 34 之后入口在设置页（媒体库组），而设置页整屏属于另一个出图测试；这里只关心**面板本身**
        // 长什么样，所以直接渲染面板 —— 比"从设置页点两层进去"更能盯住这一屏的可读性。
        composeRule.setContent {
            PanePlayTheme {
                FolderScopePage(
                    kind = FolderScopeKind.EXCLUDED,
                    videos = videos,
                    selected = emptySet(),
                    onSelectionChange = {},
                    onHint = {},
                    onCloseAnimated = {},
                )
            }
        }
        shoot("home-scope-excluded-390")
    }

    /** 范围页**新头部**（S4 条带 + 顶栏 ✕）在有勾选时的排布：状态文字与折叠键同占一行。 */
    @Test
    fun folderScopeHeaderWithSelection() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        style = BottomBarStyle.MD3
        show(
            folderScope = FolderScopeRequest(
                kind = FolderScopeKind.INCLUDED,
                videos = videos,
                selected = setOf("Download"),
                onSelectionChange = {},
            ),
        )
        shoot("home-scope-header-390")
    }

    /** 同一屏的最坏文字组合：320dp + 200% 字阶（状态文字、折叠键、✕ 都不得溢出或换行）。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun folderScopeHeaderAtNarrowAndLargeFont() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        style = BottomBarStyle.MD3
        show(
            fontScale = 2f,
            folderScope = FolderScopeRequest(
                kind = FolderScopeKind.INCLUDED,
                videos = videos,
                selected = setOf("Download"),
                onSelectionChange = {},
            ),
        )
        shoot("home-scope-header-320-font200")
    }

    /**
     * **真实层栈**：设置页开着、范围页叠在它之上（用户 2026-10-28 报障的那一幕）。
     *
     * 要看的三件事：①范围页铺满整窗（底边到窗口底、不再是一块停在底栏上方的卡片）；
     * ②底栏仍画在最上层且可见；③范围页里显示的是 scope 自己的目录树（不是被盖住的 tab 内容）。
     *
     * 只能用默认档底栏：玻璃档要编译 AGSL 着色器，Robolectric 的 NATIVE 图形不支持
     * （实测 `'color' is not a valid layout qualifier` / `cannot swizzle value of type 'shader'`）。
     * 玻璃"采样到哪一层"因此只能真机核 —— 代码侧由 `PredictiveBackCoverageTest` 判
     * 「采样层包住所有页面层、底栏在采样层之外」。
     */
    @Test
    fun settingsWithFolderScopeOnTop() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        style = BottomBarStyle.MD3
        show(
            settingsOpen = true,
            folderScope = FolderScopeRequest(
                kind = FolderScopeKind.EXCLUDED,
                videos = videos,
                selected = emptySet(),
                onSelectionChange = {},
            ),
        )
        shoot("home-scope-over-settings-390")
    }

    /** 同一层栈的最坏文字组合：320dp + 200% 字阶（标题/tagline/行文本都不得溢出或错行）。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun settingsWithFolderScopeAtNarrowAndLargeFont() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        style = BottomBarStyle.MD3
        show(
            fontScale = 2f,
            settingsOpen = true,
            folderScope = FolderScopeRequest(
                kind = FolderScopeKind.EXCLUDED,
                videos = videos,
                selected = setOf("Download"),
                onSelectionChange = {},
            ),
        )
        shoot("home-scope-over-settings-320-font200")
    }

    /** 同一层栈的另一种勾选状态（「已选 N 个目录 + 清除可用」的行排版）。 */
    @Test
    fun settingsWithFolderScopeOnTopIncluded() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        style = BottomBarStyle.MD3
        show(
            settingsOpen = true,
            folderScope = FolderScopeRequest(
                kind = FolderScopeKind.INCLUDED,
                videos = videos,
                selected = setOf("Download"),
                onSelectionChange = {},
            ),
        )
        shoot("home-scope-over-settings-included-390")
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
     * 两档**胶囊玻璃**底栏在本通道里出不了图，且这是平台限制而不是本页的缺陷：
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
        composeRule.onNodeWithText("春日影像_最终版_4K60").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("夜幕下的城市延时摄影").performClick()
        composeRule.waitForIdle()
        shoot("home-selection-2-390")
    }

    /** 选择态（四路，到上限）：左半横滑条装满时的截断与间距。 */
    @Test
    fun homeSelectionDockFourRows() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show()
        composeRule.onNodeWithText("春日影像_最终版_4K60").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("夜幕下的城市延时摄影").performClick()
        composeRule.onNodeWithText("海边夏日").performClick()
        composeRule.onNodeWithText("会议记录_2").performClick()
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

    /**
     * 历史页里「文件已经不在了」那条：占位与收藏页同一套（44dp 影片图标居中），副标题直接说原因。
     *
     * 同时放一条**还在**的记录做对照 —— 两行除了占位与副标题，其余（行高、⋮、时间）该一模一样。
     * 改前这一页的占位是「场记板 `fillMaxSize()` 铺满整块」，与收藏页的 24dp 星形差一圈，用户报「没统一」。
     */
    @Test
    fun homeHistoryRowWhoseFileIsGone() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show(
            recent = listOf(
                RecentVideo(
                    "content://media/external/video/media/1",
                    "春日影像_最终版_4K60.mp4",
                    1_715_000_000_000L,
                    1_562_000L,
                    640_000L,
                ),
                RecentVideo(
                    "content://media/external/video/media/9999",
                    "已经删掉的片子.mp4",
                    1_714_000_000_000L,
                    0L,
                    -1L,
                ),
            ),
        )
        clickBottomBarTab("历史")
        shoot("home-history-lost-390")
    }

    /** 同上，最坏组合（320dp + 200%）：占位块不被文字挤变形、副标题「找不到该文件 · …」不断在奇怪处。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun homeHistoryRowWhoseFileIsGoneAtNarrowAndLargeFont() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show(
            fontScale = 2f,
            recent = listOf(
                RecentVideo(
                    "content://media/external/video/media/1",
                    "春日影像_最终版_4K60.mp4",
                    1_715_000_000_000L,
                    1_562_000L,
                    640_000L,
                ),
                RecentVideo(
                    "content://media/external/video/media/9999",
                    "已经删掉的片子.mp4",
                    1_714_000_000_000L,
                    0L,
                    -1L,
                ),
            ),
        )
        clickBottomBarTab("历史")
        shoot("home-history-lost-320-font200")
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

    /**
     * 收藏页的**最坏文字组合**：320dp + 200% 字阶，行里同时有收藏夹、找得到的视频、失联视频。
     *
     * 看三件事：失联行与其它行的文字在同一条竖线、副标题「N 个视频」不被截成省略号、
     * 顶栏搜索/＋ 两枚图标不挤掉标题。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun homeFavoritesAtNarrowAndLargeFont() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        style = BottomBarStyle.MD3
        show(fontScale = 2f, favorites = favoritesSample())
        composeRule.onNodeWithText("收藏").performClick()
        composeRule.waitForIdle()
        shoot("home-favorites-320-font200")
    }

    /** 收藏页的搜索态：图标在顶栏右侧，输入后只留下命中的那一行。 */
    @Test
    fun homeFavoritesSearchFiltersRows() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        style = BottomBarStyle.MD3
        show(favorites = favoritesSample())
        composeRule.onNodeWithText("收藏").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("搜索收藏").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("搜索视频名或文件夹").performTextInput("删掉")
        composeRule.waitForIdle()
        shoot("home-favorites-search-390")
    }

    /** 收藏页的三态样张：收藏夹 / 找得到的视频 / 失联视频。 */
    private fun favoritesSample() = listOf(
        testFavoriteItem(id = 1, title = "动画", kind = FavoriteKind.FOLDER),
        testFavoriteItem(
            id = 2,
            title = videos.first().displayName,
            targetKey = "content://media/external/video/media/${videos.first().id}",
        ),
        testFavoriteItem(id = 3, title = "已经删掉的片子.mp4", targetKey = "/gone/gone.mp4"),
    )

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
     * 收藏夹页（页面级目的地）：自带顶栏「← + 夹名」、标题随层一起滑 = 乙方案的样子。
     *
     * 为什么要出图：这一页的顶栏是**新加的**（原来夹内没有自己的标题栏，靠页内面包屑），
     * 320dp + 200% 下夹名会不会把返回箭头挤掉，只能看图。
     */
    @Test
    fun homeFavoritesFolderPage() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show(
            favorites = listOf(
                testFavoriteItem(id = 1, title = "动画", kind = FavoriteKind.FOLDER),
                testFavoriteItem(
                    id = 2,
                    title = videos.first().displayName,
                    parentId = 1,
                    targetKey = "content://media/external/video/media/${videos.first().id}",
                ),
            ),
        )
        composeRule.onNodeWithText("收藏").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("动画").performClick()
        composeRule.waitForIdle()
        shoot("home-favorites-folder-390")
    }

    /** 收藏夹页在最坏组合（320dp + 200%）：夹名与返回箭头必须还在一行里。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun homeFavoritesFolderPageAtNarrowAndLargeFont() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show(
            fontScale = 2f,
            favorites = listOf(
                testFavoriteItem(id = 1, title = "动画剧集合集", kind = FavoriteKind.FOLDER),
                testFavoriteItem(
                    id = 2,
                    title = videos.first().displayName,
                    parentId = 1,
                    targetKey = "content://media/external/video/media/${videos.first().id}",
                ),
            ),
        )
        composeRule.onNodeWithText("收藏").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("动画剧集合集").performClick()
        composeRule.waitForIdle()
        shoot("home-favorites-folder-320-font200")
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
        composeRule.onNodeWithText(rowTitle(videos.first().displayName)).performTouchInput { longClick() }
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

    /** 选择态 ⋮ 菜单：删除 / 重命名两个入口（用户 2026-10-30 要求加进菜单）。 */
    @Test
    fun homeSelectionMenu() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show()
        composeRule.onNodeWithText("春日影像_最终版_4K60").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("更多操作").performClick()
        composeRule.waitForIdle()
        shoot("home-selection-menu-390")
    }

    /** 320dp + 200% 字阶：菜单项「删除 1 个项目」在最坏组合下不能截成两行。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun homeSelectionMenuFont200Narrow() {
        library = LibraryUiState(permissionGranted = true, videos = videos)
        show(fontScale = 2f)
        composeRule.onNodeWithText("春日影像_最终版_4K60").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("更多操作").performClick()
        composeRule.waitForIdle()
        shoot("home-selection-menu-320-font200")
    }

    /** 删除确认框（M3）：数量进标题、正文写明不可恢复、确认按钮红字。 */
    @Test
    fun deleteVideosDialog() {
        composeRule.setContent {
            PanePlayTheme {
                Box(Modifier.fillMaxSize()) {
                    DeleteVideosDialog(
                        videos = videos.take(2),
                        onDismiss = {},
                        onConfirm = {},
                    )
                }
            }
        }
        shoot("home-delete-dialog-390")
    }
}
