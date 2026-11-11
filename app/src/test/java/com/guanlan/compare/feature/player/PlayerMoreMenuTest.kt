package com.guanlan.compare.feature.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.guanlan.compare.media.VideoMetadata
import com.guanlan.compare.playback.GestureSettings
import com.guanlan.compare.ui.theme.VideoCompareTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 播放页「更多」菜单 → 「视频信息」这条交互链的**行为门**。
 *
 * 参考实现（only_player）把视频信息放在顶栏那枚「菜单」键里（`ControlsTopModernView` 的
 * `btn_menu`），我们照这个结构做。这条链有两个容易悄悄坏掉的地方，所以必须行为门：
 * ① 菜单关了才开面板（两层 `ModalBottomSheet` 叠在一起会互相抢返回键）；
 * ② 轨道来源的**兜底顺序** —— 播放器还没报轨道时要退回开播前读到的元数据，
 *    手上有数据却画「读不到轨道信息」是骗用户。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PlayerMoreMenuTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun show(metadata: VideoMetadata?) {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    PlayerScreen(
                        title = "sample-hevc.mkv",
                        metadata = metadata,
                        player = null,
                        gestures = GestureSettings(brightnessEnabled = true),
                        brightness = 0.5f,
                        onBrightnessChange = {},
                        holdSpeed = 2f,
                        filterSettings = VideoFilterSettings.DEFAULT,
                        onFilterSettingsChange = {},
                        seekTargets = PlayerSeekTargets(onPreview = {}, onCommit = {}, onCancel = {}),
                        preview = null,
                        skipTargets = PlayerSkipTargets(
                            hasPrevious = false,
                            hasNext = false,
                            onPrevious = {},
                            onNext = {},
                        ),
                        playlist = PlayerPlaylist(items = emptyList(), onSelect = {}, onRemove = {}, onMove = { _, _ -> }),
                        onRotate = {},
                        pipTargets = null,
                        onBack = {},
                        // 续播提示由宿主定文案、界面显示一次就清空；本用例不涉及续播
                        resumeNotice = null,
                        onResumeNoticeShown = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        // 控件**进入即隐藏**（沉浸），要先点一下叫出来；单击要等双击窗口过去才回调
        composeRule.onRoot().performTouchInput { click() }
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
    }

    @Test
    fun moreMenuOpensTheVideoInfoPanelAndDoesNotStackWithIt() {
        show(metadata = null)

        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("视频信息").assertIsDisplayed()

        composeRule.onNodeWithText("视频信息").performClick()
        composeRule.waitForIdle()
        // 面板出来了（两段标题都在），文件段用的是播放入参里的片名
        composeRule.onNodeWithText("文件").assertIsDisplayed()
        composeRule.onNodeWithText("视频轨道").assertIsDisplayed()
        // 片名同屏出现三处（播放页顶栏 / 面板标题 / 「文件名」行），所以断言**唯一的标签行**
        // 而不是片名本身 —— 后者会撞上「找到 3 个节点」
        composeRule.onNodeWithText("文件名").assertIsDisplayed()
        // 菜单必须已经关掉：两层弹层叠着会互相抢返回键
        // 面板**不再显示**「视频信息」标题（用户要求：下面那行片名本身就是标题）→
        // 这五个字现在**只**出现在菜单项上，所以「恰好 0 处」= 菜单确实已经关掉（叠加会出现 1 处）。
        assertEquals(
            0,
            composeRule.onAllNodesWithText("视频信息").fetchSemanticsNodes().size,
        )
        // 播放器为 null 且没有元数据 → 落到失败态文案，而不是画一片空白
        composeRule.onNodeWithText("读不到轨道信息").assertIsDisplayed()
    }

    /**
     * 滤镜从顶栏挪进了菜单（参考实现把 VIDEO_FILTERS 归 MENU 槽）：磁贴点击后
     * 菜单必须让位给滤镜弹层，两层不叠。
     */
    @Test
    fun moreMenuOpensTheFilterSheetFromItsTile() {
        show(metadata = null)

        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("滤镜").performClick()
        composeRule.waitForIdle()

        // 滤镜弹层出来了（标题 + 重置键 + 那条说明）
        composeRule.onNodeWithText("重置").assertIsDisplayed()
        composeRule.onNodeWithText("只影响这一路的画面观感，不改原始文件。锐化与 Gamma 暂无官方效果，未纳入。")
            .assertIsDisplayed()
        // 菜单已关：磁贴上的「视频信息」不该还挂着
        assertEquals(
            0,
            composeRule.onAllNodesWithText("视频信息").fetchSemanticsNodes().size,
        )
    }

    @Test
    fun playerInfoPanelFallsBackToMetadataBeforeThePlayerReportsTracks() {
        show(
            metadata = VideoMetadata(
                width = 3840,
                height = 2160,
                mimeType = "video/hevc",
                codecString = "hev1.1.6.L93.B0",
                frameRate = 59.94f,
                bitrateBps = 5_000_000L,
            ),
        )

        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("视频信息").performClick()
        composeRule.waitForIdle()

        // 播放器还没给轨道（player = null），但元数据里有值 → 必须画真值
        composeRule.onNodeWithText("H.265 / HEVC").assertIsDisplayed()
        composeRule.onNodeWithText("3840 × 2160").assertIsDisplayed()
        composeRule.onNodeWithText("59.940 fps").assertIsDisplayed()
        composeRule.onNodeWithText("5.0 Mbps").assertIsDisplayed()
        composeRule.onNodeWithText("读不到轨道信息").assertDoesNotExist()
    }
}
