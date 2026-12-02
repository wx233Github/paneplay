package com.paneplay.feature.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.paneplay.ui.theme.PanePlayTheme
import org.junit.Assert.assertTrue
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
 * 项目库设置入口门（真点击，不是源码扫描）。
 *
 * 真机报障「设置页无法从项目页进入、播放页可以」——两个入口走的是同一个
 * [com.paneplay.ui.theme.SettingsScreen] 覆盖层与同一个 `openSettings()`，
 * 差别只在宿主页面。本门用真实 `HomeScreen` 点顶栏设置键，断言回调真的被调到。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class HomeSettingsEntryTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun bottomBarSettingsItemOpensSettings() {
        var opened = false
        composeRule.setContent {
            PanePlayTheme {
                Box(Modifier.fillMaxSize()) {
                    HomeScreen(

                        shell = HomeShellInputs(
                            onOpenSettings = { opened = true },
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
                        sessions = emptyList(),
                        predictiveBackEnabled = false,
                        // 设置入口在**底栏第 4 项**（用户要求：把设置页移到底栏），顶栏齿轮已撤
                        library = LibraryUiState(),
                        libraryCallbacks = testLibraryCallbacks(),
                        favorites = emptyList(),
                        favoriteCallbacks = testFavoriteCallbacks(),
                        onFavoriteVideos = {},
                        onDeleteVideos = {},
                        onRenameVideo = { _, _ -> },
                        bottomBarStyle = com.paneplay.ui.glass.BottomBarStyle.MD3,
                        onStartComparison = {},
                        recentVideos = emptyList(),
                        onRemoveRecentVideo = {},
                        onOpenRecentVideo = {},
                    )
                }
            }
        }
        // 按**文案**点，而不是 contentDescription：`NavigationBarItem` 的图标不该再给
        // contentDescription（会与 label 重复朗读），可点节点是带「设置」文案的那一项。
        composeRule.onNodeWithText("设置").performClick()
        composeRule.waitForIdle()
        assertTrue("底栏第 4 项「设置」必须真的触发打开设置", opened)
    }
}
