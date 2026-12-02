package com.paneplay.feature.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.paneplay.navigation.PredictivePageBackHostState
import com.paneplay.ui.glass.BottomBarStyle
import com.paneplay.ui.theme.PanePlayTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.paneplay.ui.glass.ToolbarGlassMode
import com.paneplay.feature.home.HomeShellInputs
import com.paneplay.feature.home.HomeTopBarGlass
import com.paneplay.feature.home.HomeNotices
import com.paneplay.feature.home.HomeSessionActions

/**
 * 底栏必须跟「盖住它的那一页」同进度显隐（用户 2026-11-11 拍板：二级页不显示 dock）。
 *
 * 判据量的都是真像素与真触摸：
 * - 页面盖在上面（进度 0）时，底栏所在的条带里**不能**有底栏的像素；
 * - 同一位置点一下**不能**命中底栏（否则那一条会变成死区：看着没底栏，点上去却有反应）。
 *
 * 为什么不按语义节点断言：底栏一直组合着（进度驱动的是 `graphicsLayer` 的 alpha，
 * 不重组、不销毁 —— 采样层与玻璃档重建的代价太高），节点始终存在，`assertIsNotDisplayed`
 * 判不出「画没画」；只有像素与触摸能分两态。
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class DockFollowsFullScreenPagesTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    /**
     * 「二级页开着」的布尔量：真机上由 `SettingsScreen` 上报。
     *
     * 它与进度分工不同 —— 进度管画（`graphicsLayer` 的 alpha），布尔量管命中（节点留不留）。
     */
    private var subPageOpen by mutableStateOf(false)

    /** 页面底色：底栏如果画出来，这一带就不会是纯绿。 */
    private val pageColor = Color(0xFF00FF00)

    @Test
    fun aFullScreenPageOnTopCoversTheDock() {
        val host = PredictivePageBackHostState()
        var opened = 0
        show(host, onOpenSettings = { opened++ })
        // 进度 1 = 没有页面盖着：底栏必须画出来
        assertTrue("页面不在场时底栏要可见", dockPixelsVisible())

        // 进度 0 + 子页开着 = 页面就位：底栏必须消失（节点离开组合）
        subPageOpen = true
        host.progress.floatValue = 0f
        composeRule.waitForIdle()
        assertFalse("页面盖住底栏时不能画底栏", dockPixelsVisible())

        // 半透明段（手势回退中）：既不是全显也不是全隐
        host.progress.floatValue = 0.5f
        composeRule.waitForIdle()
        val half = dockPixelCount()
        host.progress.floatValue = 1f
        composeRule.waitForIdle()
        val full = dockPixelCount()
        assertTrue("进度是连续驱动的不透明度（半程 ${half} 应介于全隐与全显 ${full} 之间）", half in 1 until full)
        assertTrue("这一路不该有人点过底栏", opened == 0)
    }

    @Test
    fun aFadedOutDockDoesNotSwallowTaps() {
        val host = PredictivePageBackHostState()
        var opened = 0
        // 设置页**关着**：这样点底栏「设置」走的是 onOpenSettings（开着时那一项是「关闭设置」）
        show(host, onOpenSettings = { opened++ }, settingsOpen = false)

        // 先把「设置」那一项的**真实坐标**量出来：坐标点击不走语义，才绕过命中测试的短路
        val item = composeRule.onNodeWithText("设置").getUnclippedBoundsInRoot()
        // `performTouchInput` 的坐标是**像素**，`getUnclippedBoundsInRoot` 给的是 dp —— 不换算会点到一半的位置
        val center = with(composeRule.density) {
            androidx.compose.ui.geometry.Offset(
                ((item.left + item.right) / 2f).toPx(),
                ((item.top + item.bottom) / 2f).toPx(),
            )
        }

        // ① 底栏在场：点得到（装置有效性的对照）
        composeRule.onRoot().performTouchInput { click(center) }
        composeRule.waitForIdle()
        assertEquals("底栏在时这个位置必须点得到（对照组）", 1, opened)

        // ② 页面盖到顶（进度 0 + 二级页开着）：节点离开组合，同一坐标点不到
        subPageOpen = true
        host.progress.floatValue = 0f
        composeRule.waitForIdle()
        composeRule.onRoot().performTouchInput { click(center) }
        composeRule.waitForIdle()
        assertEquals("底栏已经离场，这个位置不该还能点到底栏", 1, opened)
    }

    private fun show(
        host: PredictivePageBackHostState,
        onOpenSettings: () -> Unit,
        settingsOpen: Boolean = true,
    ) {
        composeRule.setContent {
            PanePlayTheme {
                Box(Modifier.fillMaxSize()) {
                    HomeScreen(

                        shell = HomeShellInputs(
                            onOpenSettings = onOpenSettings,
                            settingsOpen = settingsOpen,
                            settingsSubPageHost = host,
                            settingsSubPageOpen = subPageOpen,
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
                        // 一个盖满全屏的页面（真机上是设置二级页/全部会话/收藏夹内页）
                        settingsContent = {
                            Box(Modifier.fillMaxSize().background(pageColor))
                        },
                        predictiveBackEnabled = false,
                        library = LibraryUiState(),
                        libraryCallbacks = testLibraryCallbacks(),
                        favorites = emptyList(),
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

    /** 底栏条带里「不是页面绿」的像素个数。 */
    private fun dockPixelCount(): Int {
        val pixels = composeRule.onRoot().captureToImage().toPixelMap()
        val bottom = pixels.height - 40
        val top = (bottom - 150).coerceAtLeast(0)
        var count = 0
        for (y in top until bottom step 2) {
            for (x in 0 until pixels.width step 2) {
                val color = pixels[x, y]
                if (color != pageColor) count++
            }
        }
        return count
    }

    private fun dockPixelsVisible(): Boolean = dockPixelCount() > 200
}
