package com.paneplay.feature.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.paneplay.session.FavoriteItem
import com.paneplay.session.FavoriteKind
import com.paneplay.session.ComparisonSession
import com.paneplay.ui.glass.BottomBarStyle
import com.paneplay.ui.theme.PanePlayTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.paneplay.ui.glass.ToolbarGlassMode
import com.paneplay.feature.home.HomeShellInputs
import com.paneplay.feature.home.HomeTopBarGlass
import com.paneplay.feature.home.HomeNotices
import com.paneplay.feature.home.HomeSessionActions

/**
 * 视频库页的**系统返回**行为门（真机报障：「在文件夹里用系统返回手势，直接回桌面了」）。
 *
 * 为什么必须行为判：这条链路的缺陷形态是「没人处理 → 事件掉给 Activity 的默认 `finish()`」，
 * 源码扫描只能证明「写了 BackHandler」，证明不了它在真实返回分发里**抢先**接管 —— 而
 * 首页同时还有搜索那枚 `BackHandler`，优先级写反同样是源码上看不出来的。
 *
 * 断言两条，缺一都不算过：
 *  ① 画面真的从「文件夹内容」回到「文件夹总览」；
 *  ② Activity **没有**被 finish（返回被吃掉了，没落到默认处理上）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class LibraryBackNavigationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val videos = listOf(
        testLibraryVideo(1L, "春日影像.mp4", folderPath = "Movies"),
        testLibraryVideo(2L, "海边夏日.mp4", folderPath = "Download"),
    )

    /**
     * **预测返回开启时**，同一发返回仍然只退到文件夹总览。
     *
     * 为什么单独一条：这条路走的是 `PredictiveBackHandler`（另一套注册），
     * 与普通 `BackHandler` 那条**必须互斥** —— 两条同时启用会让一发返回退两层、
     * 或者都不生效而直接退出 App。默认档那条已有门，这条补开关打开后的那一档。
     */
    @Test
    fun predictiveBackEnabledStillExitsTheFolder() {
        showHome(predictiveBackEnabled = true)

        composeRule.onNodeWithText("Movies").performClick()
        composeRule.onNodeWithText("春日影像.mp4").assertExists()

        pressSystemBack()

        // 回到总览：文件夹内容消失、总览的另一个目录还在；且**没有退到桌面**
        composeRule.onNodeWithText("春日影像.mp4").assertDoesNotExist()
        composeRule.onNodeWithText("Download").assertExists()
        assertFalse("返回文件夹不得退出 App", composeRule.activity.isFinishing)
    }

    private fun showHome(
        contentMode: LibraryContentMode = LibraryContentMode.FOLDER,
        predictiveBackEnabled: Boolean = false,
        favorites: List<FavoriteItem> = emptyList(),
    ) {
        composeRule.setContent {
            PanePlayTheme {
                Box(Modifier.fillMaxSize()) {
                    HomeScreen(

                        shell = HomeShellInputs(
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
                            sessionDeleteNotice = null,
                            onUndoSessionDeletes = {},
                        ),
                        sessionActions = HomeSessionActions(
                            onRestoreRecentSession = {},
                            onRequestSessionDelete = {},
                            onRenameSession = { _, _ -> },
                        ),
                        folderScope = null,
                        onDismissFolderScope = {},
                        sessions = listOf(
                            ComparisonSession(
                                id = "one",
                                name = "会话一",
                                updatedAtMs = 2L,
                                videoUris = emptyList(),
                                referenceSource = "video-0",
                                audioSource = "video-0",
                                offsetsMs = emptyList(),
                                stepMs = 500L,
                                audioVolumePercent = 100L,
                            ),
                        ),
                        predictiveBackEnabled = predictiveBackEnabled,
                        library = LibraryUiState(
                            permissionGranted = true,
                            videos = videos,
                            contentMode = contentMode,
                        ),
                        libraryCallbacks = testLibraryCallbacks(),
                        favorites = favorites,
                        favoriteCallbacks = testFavoriteCallbacks(),
                        onFavoriteVideos = {},
                        onDeleteVideos = {},
                        onRenameVideo = { _, _ -> },
                        bottomBarStyle = BottomBarStyle.MD3,
                        onStartComparison = {},
                        recentVideos = emptyList(),
                        onRemoveRecentVideo = {},
                        onOpenRecentVideo = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun visibleTextCount(text: String): Int =
        composeRule.onAllNodesWithText(text).fetchSemanticsNodes().size

    /**
     * 选择态**优先于**搜索态 —— 顶栏与返回两处都必须优先。
     *
     * 改前的实测形态：搜索框仍占着顶栏 → 「已选择 N」与退出 ✕ 被顶掉，选择态在界面上"隐形"、
     * 唯一出口只剩选择栏里逐个 ✕；而按返回只关搜索、选择原地不动（等于退不掉）。
     */
    @Test
    fun selectionStateWinsOverSearchInBothTopBarAndBack() {
        showHome(contentMode = LibraryContentMode.FLAT)

        // 两态共存的真实路径：先开搜索并打字，再长按进选择态
        composeRule.onNodeWithContentDescription("搜索视频").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction()).performTextInput("春日")
        composeRule.waitForIdle()
        assertEquals("前置：搜索框里应看得到刚输入的字", 1, visibleTextCount("春日"))

        composeRule.onNodeWithText("春日影像.mp4").performTouchInput { longClick() }
        composeRule.waitForIdle()

        assertEquals("顶栏必须切到选择态", 1, visibleTextCount("已选择 1"))
        assertEquals("选择态下搜索框不该还占着顶栏", 0, visibleTextCount("春日"))

        pressSystemBack()

        assertEquals("返回必须先退选择态", 0, visibleTextCount("已选择 1"))
        assertEquals("退掉选择后搜索框要回来（证明只退了选择、没退搜索）", 1, visibleTextCount("春日"))

        // 选择态已经退掉，再按一次才轮到退搜索
        pressSystemBack()
        assertEquals("第二次返回才退搜索", 0, visibleTextCount("春日"))
    }

    /**
     * 选择态下按返回必须**退出选择态**，不是退出 App —— 用户报障的原话形态
     * （「选择栏状态下返回应为退出选择栏，而不是返回到桌面」）。
     *
     * 改前首页只注册了「搜索态返回」一条：选择态（且搜索没开）时 `enabled = false`，
     * 事件掉给宿主的 `performBack` → `PROJECTS` 无匹配分支 → `finish()`。
     */
    @Test
    fun backExitsSelectionInsteadOfLeavingTheApp() {
        showHome(contentMode = LibraryContentMode.FLAT)

        composeRule.onNodeWithText("春日影像.mp4").performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertEquals("前置：已进入选择态", 1, visibleTextCount("已选择 1"))

        pressSystemBack()

        assertEquals("返回必须退出选择态", 0, visibleTextCount("已选择 1"))
        assertFalse(
            "不得落到 Activity 的默认处理上（真机症状就是直接回桌面）",
            composeRule.activity.isFinishing,
        )
    }

    private fun pressSystemBack() {
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
    }

    @Test
    fun systemBackInsideAFolderReturnsToTheFolderOverviewInsteadOfLeavingTheApp() {
        showHome()

        // 进文件夹：总览态看不见视频行，内容态才看得见
        composeRule.onNodeWithText("Movies").performClick()
        composeRule.waitForIdle()
        assertEquals("前置：进文件夹后必须看得到里面的视频", 1, visibleTextCount("春日影像.mp4"))
        assertEquals("前置：另一文件夹的视频不应出现在这里", 0, visibleTextCount("海边夏日.mp4"))

        pressSystemBack()

        assertEquals("返回必须回到文件夹总览（视频行消失）", 0, visibleTextCount("春日影像.mp4"))
        assertEquals("总览里两个文件夹都该在", 1, visibleTextCount("Movies"))
        assertEquals("总览里两个文件夹都该在", 1, visibleTextCount("Download"))
        assertFalse(
            "返回必须被吃掉，不得落到 Activity 的默认处理上（真机症状就是直接回桌面）",
            composeRule.activity.isFinishing,
        )
    }

    /** 对照组：总览态返回**不该**被这一页吞掉（它归宿主管），否则首页返回彻底失灵。 */
    @Test
    fun systemBackInTheFolderOverviewIsNotSwallowed() {
        showHome()

        assertEquals("前置：总览态展示文件夹行", 1, visibleTextCount("Movies"))

        pressSystemBack()

        assertEquals("总览态这一页不处理返回：文件夹行仍在（画面没被自己改掉）", 1, visibleTextCount("Movies"))
    }


    /**
     * 收藏夹进到夹里时**没有底栏**，按返回回到根级后底栏回来、列表不空白。
     *
     * 判据来源：①用户 2026-11-11 拍板「二级页不显示 dock」（夹内页属于四类二级页之一）；
     * ②真机 2026-10-31 报「子目录时切到底栏其他项再切回收藏变空白」—— 层级存了、那一层却
     * 画成透明，源码上看不出，只有真点一遍才暴露。底栏隐掉之后「切底栏再切回」这条通路不存在了，
     * 等价通路变成「按返回离场再回来」（同一份层级状态）。
     */
    @Test
    fun favoritesFolderHidesTheDockAndSurvivesTheWayBack() {
        showHome(
            favorites = listOf(
                testFavoriteItem(id = 1, title = "动画", kind = FavoriteKind.FOLDER),
                testFavoriteItem(
                    id = 2,
                    title = "夹内的片子.mp4",
                    parentId = 1,
                    targetKey = "/gone/夹内的片子.mp4",
                ),
            ),
        )
        composeRule.onNodeWithText("收藏").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("动画").performClick()
        composeRule.waitForIdle()
        assertEquals(
            "先进到夹里（前置条件）",
            1,
            composeRule.onAllNodesWithContentDescription("返回").fetchSemanticsNodes().size,
        )
        assertEquals(
            "夹内是二级页：底栏必须隐藏（否则它盖在内容上、还吃掉那一条的点击）",
            0,
            composeRule.onAllNodesWithText("历史").fetchSemanticsNodes().size,
        )

        pressSystemBack()
        composeRule.waitForIdle()

        assertEquals(
            "返回后回到收藏根级",
            0,
            composeRule.onAllNodesWithContentDescription("返回").fetchSemanticsNodes().size,
        )
        assertEquals("回到根级底栏要回来", 1, composeRule.onAllNodesWithText("历史").fetchSemanticsNodes().size)
        assertEquals(
            "根级必须真的画出列表 —— 不能是「有标题、内容一片空白」（真机 2026-10-31 报障）",
            1,
            composeRule.onAllNodesWithText("动画").fetchSemanticsNodes().size,
        )
    }

    /**
     * 收藏页的下钻：按系统返回必须回到**根级**（⑩-5）。
     *
     * 这条通路很容易坏 —— 下钻的返回被 `PredictiveBackHandler` 接管后，普通 `BackHandler` 只在
     * 「关掉返回预测」时才注册；两者都写错就会变成「按返回没反应」或「直接切走」。
     * 这里 `predictiveBackEnabled = false`，正是走普通 BackHandler 的那条路。
     */
    @Test
    fun backExitsAFavoritesFolderInsteadOfLeavingTheTab() {
        showHome(
            favorites = listOf(
                testFavoriteItem(id = 1, title = "动画", kind = FavoriteKind.FOLDER),
                testFavoriteItem(id = 2, title = "夹内的片子.mp4", parentId = 1, targetKey = "/gone/x.mp4"),
            ),
        )
        composeRule.onNodeWithText("收藏").performClick()
        composeRule.waitForIdle()
        assertEquals(
            "根级不该有顶栏返回（那只在夹内页出现）",
            0,
            composeRule.onAllNodesWithContentDescription("返回").fetchSemanticsNodes().size,
        )

        composeRule.onNodeWithText("动画").performClick()
        composeRule.waitForIdle()
        assertEquals(
            "进了收藏夹要出现页面顶栏的返回箭头",
            1,
            composeRule.onAllNodesWithContentDescription("返回").fetchSemanticsNodes().size,
        )

        pressSystemBack()
        assertEquals(
            "按返回要回到根级（不是切走 tab、更不是退出 App）",
            0,
            composeRule.onAllNodesWithContentDescription("返回").fetchSemanticsNodes().size,
        )
    }

}
