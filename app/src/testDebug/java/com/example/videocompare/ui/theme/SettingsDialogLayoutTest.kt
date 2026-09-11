package com.example.videocompare.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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
                        onMarkLog = {},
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
                        onMarkLog = {},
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
}
