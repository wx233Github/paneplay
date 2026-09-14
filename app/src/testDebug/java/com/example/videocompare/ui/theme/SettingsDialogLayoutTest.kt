package com.example.videocompare.ui.theme

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
 * 设置弹窗的离线出图（给人看）+ 导航门（给机器判）。
 *
 * 出图部分：首页一张 + 5 个二级页各一张，明暗两条路径都要出——**卡片底 `surfaceContainerHigh`
 * 与选项底 `surfaceContainerLowest` 在浅色主题下只差一点亮度**，明暗两套主题的对比关系不同，
 * 只看一张会漏掉「选项在卡片上看不见」这类问题。
 *
 * 导航门部分：二级页的返回语义是本次改造新引入的（原先弹窗只有一层），它由普通
 * `BackHandler` 驱动；这里断言「点开卡片 → 二级页出现」「点返回行 → 首页回来」，
 * 而不是只靠出图里有没有那条返回行（出图证明不了点击真的换了页）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SettingsDialogLayoutTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun setSettings(
        dark: Boolean = false,
        palette: AppPalette = AppPalette.PURPLE,
        gestureSettings: com.example.videocompare.playback.GestureSettings =
            com.example.videocompare.playback.GestureSettings(),
        exportFeedback: String? = null,
        crashReportAvailable: Boolean = false,
    ) {
        composeRule.setContent {
            VideoCompareTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, palette = palette) {
                Box(Modifier.fillMaxSize()) {
                    SettingsDialogContent(
                        gestureSettings = gestureSettings,
                        onGestureSettingsChange = {},
                        decoderMode = DecoderMode.HARDWARE,
                        onDecoderModeChange = {},
                        resumeLastState = true,
                        onResumeLastStateChange = {},
                        predictiveBackEnabled = false,
                        onPredictiveBackEnabledChange = {},
                        themeMode = ThemeMode.SYSTEM,
                        onThemeModeChange = {},
                        palette = palette,
                        onPaletteChange = {},
                        screenOrientation = 0,
                        onScreenOrientationChange = {},
                        crashReportAvailable = crashReportAvailable,
                        onExportCrashReport = {},
                        onExportRuntimeLog = {},
                        exportFeedback = exportFeedback,
                        onDismissExportFeedback = {},
                        onOpenLicenses = {},
                        onDismiss = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    /** 首页 + 逐页点开、逐页出图（一个测试只能 `setContent` 一次，所以靠点击切换）。 */
    private fun shootAllPages(prefix: String) {
        composeRule.onRoot().captureRoboImage("build/roborazzi/$prefix-home.png")
        SettingsGroup.entries.forEach { group ->
            composeRule.onNodeWithText(group.title).performClick()
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage("build/roborazzi/$prefix-${group.name.lowercase()}.png")
            composeRule.onNodeWithContentDescription("返回设置").performClick()
            composeRule.waitForIdle()
        }
    }

    @Test
    fun allPagesLight() {
        setSettings()
        shootAllPages("settings-light")
    }

    @Test
    fun allPagesDark() {
        setSettings(dark = true)
        shootAllPages("settings-dark")
    }

    /** 诊断页两态：有记录 + 导出反馈（反馈行在二级页里，位置必须跟着这一页走）。 */
    @Test
    fun diagnosticsWithFeedback() {
        setSettings(
            crashReportAvailable = true,
            exportFeedback = "运行日志已导出\n完整路径：/storage/emulated/0/Download/guanlan-runtime-log.txt",
        )
        composeRule.onNodeWithText("诊断").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/settings-diagnostics-feedback.png")
    }

    /**
     * 导航门：首页 → 二级页 → 返回首页。
     *
     * 断言用二级页**独有的文案**（「解码方式」只在播放页、「开源许可」只在关于页），
     * 不用卡片标题（标题在首页也出现，分不出换没换页）。
     */
    @Test
    fun subPageNavAndBack() {
        setSettings()
        composeRule.onNodeWithText("解码方式").assertDoesNotExist()
        composeRule.onNodeWithText("播放").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("解码方式").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("返回设置").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("解码方式").assertDoesNotExist()
        composeRule.onNodeWithText("开源许可").assertDoesNotExist()
    }

    /** 5 个二级页都要有自己那组内容（防止「卡片点了没反应」或内容错挂到别组）。 */
    @Test
    fun everyGroupOpensItsOwnContent() {
        setSettings()
        val probe = mapOf(
            SettingsGroup.PLAYBACK to "回到上次播放状态",
            SettingsGroup.APPEARANCE to "屏幕方向",
            SettingsGroup.GESTURES to "轻按两下的时间延迟",
            SettingsGroup.DIAGNOSTICS to "崩溃报告",
            SettingsGroup.ABOUT to "开源许可",
        )
        // 逐页开关：每次先回首页再进下一组，确认「这一组的内容」出现且「上一组的内容」不在
        var previous: String? = null
        SettingsGroup.entries.forEach { group ->
            composeRule.onNodeWithText(group.title).performClick()
            composeRule.waitForIdle()
            val text = probe.getValue(group)
            composeRule.onNodeWithText(text).assertIsDisplayed()
            previous?.let { composeRule.onNodeWithText(it).assertDoesNotExist() }
            previous = text
            composeRule.onNodeWithContentDescription("返回设置").performClick()
            composeRule.waitForIdle()
        }
    }
}

/**
 * 窄屏 + 字阶变体：本仓库验收门要求 320dp 与 125/150/200% 字阶。
 *
 * 字阶只能用 `LocalDensity` 覆盖（见 `ControlPanelLayoutTest.renderAtFontScale`），
 * 覆盖 `LocalConfiguration` 改 fontScale 无效。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h1200dp-xhdpi")
class SettingsDialogNarrowLayoutTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun render(fontScale: Float, capturePath: String) {
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(1f, fontScale),
            ) {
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
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(capturePath)
    }

    @Test
    fun narrowHome() = render(1f, "build/roborazzi/settings-narrow-home.png")

    /** 最坏组合：320dp 宽 + 200% 字阶。 */
    @Test
    fun narrowHomeLargeFont() = render(2f, "build/roborazzi/settings-narrow-font200-home.png")
}
