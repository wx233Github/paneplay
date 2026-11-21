package com.guanlan.compare.feature.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.guanlan.compare.ui.theme.VideoCompareTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.guanlan.compare.ui.glass.ToolbarGlassMode

/**
 * 项目库设置入口门（真点击，不是源码扫描）。
 *
 * 真机报障「设置页无法从项目页进入、播放页可以」——两个入口走的是同一个
 * [com.guanlan.compare.ui.theme.SettingsScreen] 覆盖层与同一个 `openSettings()`，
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
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    HomeScreen(
                        topBarGlassMode = com.guanlan.compare.ui.glass.ToolbarGlassMode.DEFAULT,
                        topBarTuning = com.guanlan.compare.ui.glass.TopBarGlassTuning.Default,
                        onTopBarTuningChange = {},
                        settingsSubPageHost = com.guanlan.compare.navigation.rememberPredictivePageBackHostState(),
                        settingsSubPageOpen = false,
                        folderScope = null,
                        onDismissFolderScope = {},
                        sessions = emptyList(),
                        onRestoreRecentSession = {},
                        onRequestSessionDelete = {},
                        pendingSessionDeleteIds = emptySet(),
                        onUndoSessionDelete = {},
                        onRenameSession = { _, _ -> },
                        statusMessage = null,
                        onDismissStatus = {},
                        onOpenSettings = { opened = true },
                        predictiveBackEnabled = false,
                        // 设置入口在**底栏第 4 项**（用户要求：把设置页移到底栏），顶栏齿轮已撤
                        library = LibraryUiState(),
                        libraryCallbacks = testLibraryCallbacks(),
                        favorites = emptyList(),
                                            favoriteCallbacks = testFavoriteCallbacks(),
                                            onFavoriteVideos = {},
                                            onDeleteVideos = {},
                                            videoDeleteNotice = null,
                                            onUndoVideoDelete = {},
                                            onRenameVideo = { _, _ -> },
                                            
                        bottomBarStyle = com.guanlan.compare.ui.glass.BottomBarStyle.MD3,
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
