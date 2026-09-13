package com.example.videocompare.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.example.videocompare.playback.DecoderMode
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 设置弹窗离线出图：`ChoicePillGroup` 在这里落在**白色**对话框面上（面板里是落在
 * `surfaceContainer` 卡片上），未选中底片在这两种底色上都必须看得见——这是选择器
 * 换形态后最容易翻车的上下文差异，光看控制面板的图发现不了。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SettingsDialogLayoutTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsOnWhiteDialogSurface() {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    SettingsDialogContent(
                        gestureSettings = com.example.videocompare.playback.GestureSettings(),
                        onGestureSettingsChange = {},
                        decoderMode = DecoderMode.HARDWARE,
                        onDecoderModeChange = {},
                        resumeLastState = true,
                        onResumeLastStateChange = {},
                        predictiveBackEnabled = false,
                        onPredictiveBackEnabledChange = {},
                        themeMode = ThemeMode.SYSTEM,
                        onThemeModeChange = {},
                        palette = AppPalette.PURPLE,
                        onPaletteChange = {},
                        screenOrientation = 0,
                        onScreenOrientationChange = {},
                        crashReportAvailable = false,
                        onExportCrashReport = {},
                        onExportRuntimeLog = {},
                        exportFeedback = null,
                        onDismissExportFeedback = {},
                        onOpenLicenses = {},
                        onDismiss = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/roborazzi/settings-dialog.png")
    }

    @Test
    fun settingsOnWhiteDialogSurfaceDark() {
        composeRule.setContent {
            VideoCompareTheme(themeMode = ThemeMode.DARK) {
                Box(Modifier.fillMaxSize()) {
                    SettingsDialogContent(
                        gestureSettings = com.example.videocompare.playback.GestureSettings(),
                        onGestureSettingsChange = {},
                        decoderMode = DecoderMode.SOFTWARE,
                        onDecoderModeChange = {},
                        resumeLastState = true,
                        onResumeLastStateChange = {},
                        predictiveBackEnabled = true,
                        onPredictiveBackEnabledChange = {},
                        themeMode = ThemeMode.DARK,
                        onThemeModeChange = {},
                        palette = AppPalette.PURPLE,
                        onPaletteChange = {},
                        screenOrientation = 0,
                        onScreenOrientationChange = {},
                        crashReportAvailable = false,
                        onExportCrashReport = {},
                        onExportRuntimeLog = {},
                        exportFeedback = null,
                        onDismissExportFeedback = {},
                        onOpenLicenses = {},
                        onDismiss = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/roborazzi/settings-dialog-dark.png")
    }

    /**
     * 高屏变体：844dp 屏上弹窗被 88dvh 截断、底部（运行日志 / 关于 / 导出反馈）根本
     * 出不到图里——只靠上面两张会让「诊断段以下全都没渲染」这种回归蒙混过去
     * （本轮就踩过：删了「打点」行却看不出，因为图里根本看不到那一段）。
     */
    @Test
    fun settingsFullHeightScrolledToBottom() {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    SettingsDialogContent(
                        gestureSettings = com.example.videocompare.playback.GestureSettings(),
                        onGestureSettingsChange = {},
                        decoderMode = DecoderMode.HARDWARE,
                        onDecoderModeChange = {},
                        resumeLastState = true,
                        onResumeLastStateChange = {},
                        predictiveBackEnabled = true,
                        onPredictiveBackEnabledChange = {},
                        themeMode = ThemeMode.SYSTEM,
                        onThemeModeChange = {},
                        palette = AppPalette.ROSE,
                        onPaletteChange = {},
                        screenOrientation = 0,
                        onScreenOrientationChange = {},
                        crashReportAvailable = true,
                        onExportCrashReport = {},
                        onExportRuntimeLog = {},
                        exportFeedback = "运行日志已导出\n完整路径：/storage/emulated/0/Download/guanlan-runtime-log_0913-0008.txt",
                        onDismissExportFeedback = {},
                        onOpenLicenses = {},
                        onDismiss = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/roborazzi/settings-dialog-full.png")
    }

}

/**
 * 高屏变体：弹窗被 88dvh 截断时底部（运行日志 / 关于 / 导出反馈）根本没进图，
 * 只靠 844dp 那两张会让「诊断段以下全没渲染」这种回归蒙混过去。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h1400dp-xhdpi")
class SettingsDialogTallLayoutTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsFullHeight() {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    SettingsDialogContent(
                        gestureSettings = com.example.videocompare.playback.GestureSettings(),
                        onGestureSettingsChange = {},
                        decoderMode = DecoderMode.HARDWARE,
                        onDecoderModeChange = {},
                        resumeLastState = true,
                        onResumeLastStateChange = {},
                        predictiveBackEnabled = true,
                        onPredictiveBackEnabledChange = {},
                        themeMode = ThemeMode.SYSTEM,
                        onThemeModeChange = {},
                        palette = AppPalette.ROSE,
                        onPaletteChange = {},
                        screenOrientation = 0,
                        onScreenOrientationChange = {},
                        crashReportAvailable = true,
                        onExportCrashReport = {},
                        onExportRuntimeLog = {},
                        exportFeedback = "运行日志已导出\\n完整路径：/storage/emulated/0/Download/log.txt",
                        onDismissExportFeedback = {},
                        onOpenLicenses = {},
                        onDismiss = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/roborazzi/settings-dialog-full.png")
    }

    /**
     * 手势区展开态：折叠区默认收起，「展开后长什么样」不进图就没人看得见
     * （折叠功能改坏/内容错位都发现不了）。
     */
    @Test
    fun settingsWithGesturesExpanded() {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    SettingsDialogContent(
                        gestureSettings = com.example.videocompare.playback.GestureSettings(),
                        onGestureSettingsChange = {},
                        decoderMode = DecoderMode.HARDWARE,
                        onDecoderModeChange = {},
                        resumeLastState = true,
                        onResumeLastStateChange = {},
                        predictiveBackEnabled = false,
                        onPredictiveBackEnabledChange = {},
                        themeMode = ThemeMode.SYSTEM,
                        onThemeModeChange = {},
                        palette = AppPalette.PURPLE,
                        onPaletteChange = {},
                        screenOrientation = 0,
                        onScreenOrientationChange = {},
                        crashReportAvailable = false,
                        onExportCrashReport = {},
                        onExportRuntimeLog = {},
                        exportFeedback = null,
                        onDismissExportFeedback = {},
                        onOpenLicenses = {},
                        onDismiss = {},
                    )
                }
            }
        }
        composeRule.onNodeWithText("手势").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/settings-gestures-expanded.png")
    }
}
