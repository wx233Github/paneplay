package com.guanlan.compare.feature.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.guanlan.compare.ui.theme.VideoCompareTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 播放页的**离线出图**（给人看、无断言）。
 *
 * 只能出「准备期」这一态：真实视频面要 ExoPlayer + 解码器 + 表面，Robolectric 下拿不到。
 * 这一态仍值得看：顶栏片名与底部控件条在**横屏**与 **200% 字阶**下会不会溢出/顶破。
 * 视频面的实际渲染（SDR→TextureView / 非 SDR→SurfaceView、按比例自适应转屏、沉浸全屏）
 * 在必须真机确认的清单里。
 *
 * 跑法：`./gradlew testDebugUnitTest --tests "*PlayerRenderTest*" -Proborazzi.test.record=true`
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PlayerRenderTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val longTitle = "一部名字很长很长很长的纪录片_4K60_HDR_最终版.mkv"

    private fun show(
        path: String,
        fontScale: Float = 1f,
        revealControls: Boolean = true,
        openFilter: Boolean = false,
        openMore: Boolean = false,
        openVideoInfo: Boolean = false,
        metadata: com.guanlan.compare.media.VideoMetadata? = null,
    ) {
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                VideoCompareTheme {
                    Box(Modifier.fillMaxSize()) {
                        PlayerScreen(
                            title = longTitle,
                            metadata = metadata,
                            player = null,
                            // 亮度开关**默认是关的**（用户拍板：亮度是全局显示设置，误触代价高），
                            // 出图要看到竖滑读数就必须显式打开
                            gestures = com.guanlan.compare.playback.GestureSettings(brightnessEnabled = true),
                            brightness = 0.5f,
                            onBrightnessChange = {},
                            holdSpeed = 2f,
                        filterSettings = com.guanlan.compare.feature.player.VideoFilterSettings.DEFAULT,
                        onFilterSettingsChange = {},
                            seekTargets = PlayerSeekTargets(onPreview = {}, onCommit = {}, onCancel = {}),
                            preview = null,
                            // 画上 PiP 按钮：顶栏此时是「返回 + 片名 + PiP」三个元素，
                            // 200% 字阶与 320dp 窄屏下是否还排得下，出图看一眼
                            pipTargets = PlayerPipTargets(onEnterPip = {}, onVideoBoundsChange = {}),
                            onBack = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        if (revealControls) {
            // 控件**进入即隐藏**（沉浸，与参考实现 mpvEx 同形），所以要看顶栏/底栏排布就必须先点一下叫出来。
            // ⚠ 单击要等双击窗口过去才回调，只 waitForIdle 不会推进那段 withTimeout。
            composeRule.onRoot().performTouchInput { click() }
            composeRule.mainClock.advanceTimeBy(1_000L)
            composeRule.waitForIdle()
        }
        if (openMore) {
            composeRule.onNodeWithContentDescription("更多").performClick()
            composeRule.mainClock.advanceTimeBy(1_000L)
            composeRule.waitForIdle()
        }
        if (openVideoInfo) {
            composeRule.onNodeWithText("视频信息").performClick()
            composeRule.mainClock.advanceTimeBy(1_000L)
            composeRule.waitForIdle()
        }
        if (openFilter) {
            composeRule.onNodeWithContentDescription("滤镜").performClick()
            // 弹层进场要推进时钟（只 waitForIdle 不会把补间跑完）
            composeRule.mainClock.advanceTimeBy(1_000L)
            composeRule.waitForIdle()
        }
        composeRule.onRoot().captureRoboImage(path)
    }

    /** 进入态：控件全隐藏，只剩准备期的进度圈（这一态是本次改动的验收对象）。 */
    @Test
    fun playerEntryControlsHidden() {
        show("build/roborazzi/player-entry-hidden-390.png", revealControls = false)
    }

    @Test
    fun playerPreparingPortrait() {
        show("build/roborazzi/player-preparing-390.png")
    }

    /** 横屏：横屏视频的目标形态，顶栏/底栏在 390dp 高度下是否还排得下。 */
    @Test
    @Config(sdk = [34], qualifiers = "w844dp-h390dp-xhdpi")
    fun playerPreparingLandscape() {
        show("build/roborazzi/player-preparing-844-landscape.png")
    }

    /** 320dp + 200% 字阶：最坏组合下片名与按钮是否溢出。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun playerPreparingFont200Narrow() {
        show("build/roborazzi/player-preparing-320-font200.png", fontScale = 2f)
    }

    /**
     * 竖滑手势的读数胶囊。
     *
     * 手势层与播放器无关（`player == null` 时也组合），所以这一态能在离线通道出图 ——
     * 要看的是胶囊的位置与对比度（它铺在画面上，深色画面下会不会看不见）。
     */
    @Test
    fun playerFlashChipAfterVerticalSwipe() {
        show("build/roborazzi/player-preparing-390.png")
        composeRule.onRoot().performTouchInput {
            val x = width * 0.25f
            swipe(start = Offset(x, height * 0.8f), end = Offset(x, height * 0.3f), durationMillis = 300L)
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/player-flash-brightness-390.png")
    }

    /**
     * 滤镜弹层（本轮新增 UI）：4 条滑杆 + 重置，要看「值 + 标题 + 滑杆」一行排不排得下。
     *
     * 弹层是 `ModalBottomSheet`，与库页的「显示方式」弹层同形，离线出图能出（不需要真播放器）。
     */
    @Test
    fun playerFilterSheet() {
        show("build/roborazzi/player-filter-sheet-390.png", openFilter = true)
    }

    /**
     * 「更多」菜单（参考实现 only_player 的「菜单」键同位置：顶栏最右端）。
     *
     * 要看的是：顶栏在**五枚元素**（返回 + 片名 + 滤镜 + 画中画 + 更多）下，200% 字阶时片名还剩多少。
     */
    @Test
    fun playerMoreSheet() {
        show("build/roborazzi/player-more-sheet-390.png", openMore = true)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun playerMoreSheetFont200Narrow() {
        show("build/roborazzi/player-more-sheet-320-font200.png", fontScale = 2f, openMore = true)
    }

    /** 播放页的视频信息面板：数据来自 live 播放器，这里用开播前读到的元数据兜底那一态出图。 */
    @Test
    fun playerVideoInfoSheet() {
        show(
            "build/roborazzi/player-video-info-390.png",
            openMore = true,
            openVideoInfo = true,
            metadata = com.guanlan.compare.media.VideoMetadata(
                width = 1440,
                height = 3168,
                mimeType = "video/hevc",
                codecString = "hev1.1.6.L93.B0",
                frameRate = 54.809f,
                bitrateBps = 5_000_000L,
            ),
        )
    }

    /** 最坏组合：320dp + 200% 字阶下滤镜弹层是否溢出。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun playerFilterSheetFont200Narrow() {
        show("build/roborazzi/player-filter-sheet-320-font200.png", fontScale = 2f, openFilter = true)
    }
}
