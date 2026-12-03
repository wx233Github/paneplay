package com.paneplay.ui.theme

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.paneplay.playback.DecoderMode
import com.paneplay.ui.glass.GlassLevel
import com.paneplay.ui.glass.PanelGlassMode
import com.paneplay.ui.glass.SliderGlassMode
import com.paneplay.ui.glass.ToolbarGlassMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 主题揭示动画的**端到端门**：真实点击「深浅色模式」胶囊，断言揭示触发被调到、
 * 且上报的坐标落在**该行之内**（不是 (0,0)）。
 *
 * 为什么必须有（项目纪律：源码字符串扫描只能证明「参数传了」，证不了「点击真的会调到它」）：
 * `ColorWiringTest.theRevealIsWiredIntoTheSettingsOverlay` 只能证明
 * `LocalThemeRevealTrigger.current` 在源码里出现过，证明不了**点击真的触发它**、
 * 更证明不了**上报的是点击位置而非 (0,0)**。后者一旦错，圆会从屏幕左上角长出来
 * ——界面照样能跑、所有颜色门照样全绿。
 *
 * 装置要点：先点「外观」进二级页（胶囊在那里），测试根用 `fillMaxSize()`
 * 让整页可达，否则列表行落在可视区外、`performClick` 点不到。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class ThemeRevealE2ETest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    /** 捕获到的揭示圆心（null = 从未触发）。 */
    private var captured: Offset? = null
    private var triggerCount = 0

    private fun setUp(dark: Boolean) {
        composeRule.setContent {
            PanePlayTheme(
                themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT,
                toneSeed = ToneSeed.PURPLE,
            ) {
                Box(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(
                        LocalThemeRevealTrigger provides { origin ->
                            captured = origin
                            triggerCount++
                        },
                    ) {
                        SettingsScreen(
                            host = SettingsHostArgs(
                                overlayVisible = true,
                                subPageHost = com.paneplay.navigation.rememberPredictivePageBackHostState(),
                                onSubPageOpenChange = {},
                                snackbarHostState = remember { SnackbarHostState() },
                                predictiveBackEnabled = false,
                                onPredictiveBackEnabledChange = {},
                            ),
                            motion = SettingsMotionArgs(),
                            playback = SettingsPlaybackArgs(
                                decoderMode = DecoderMode.HARDWARE,
                                onDecoderModeChange = {},
                                resumeLastState = true,
                                onResumeLastStateChange = {},
                                screenOrientation = 0,
                                onScreenOrientationChange = {},
                                notificationsGranted = true,
                                onOpenNotificationSettings = {},
                                gestureSettings = com.paneplay.playback.GestureSettings(),
                                onGestureSettingsChange = {},
                            ),
                            appearance = SettingsAppearanceArgs(
                                themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT,
                                onThemeModeChange = {},
                                toneSeed = ToneSeed.PURPLE,
                                onToneSeedChange = {},
                                customSeed = null,
                                onCustomSeedChange = {},
                                tonePalette = emptyList(),
                                onTonePaletteChange = {},
                                dynamicColor = false,
                                onDynamicColorChange = {},
                                colorStyle = ColorStyle.DEFAULT,
                                onColorStyleChange = {},
                                colorSpecVersion = ColorSpecVersion.DEFAULT,
                                onColorSpecVersionChange = {},
                                toolbarGlassMode = com.paneplay.ui.glass.ToolbarGlassMode.LIQUID,
                                onToolbarGlassModeChange = {},
                                panelGlassMode = com.paneplay.ui.glass.PanelGlassMode.OFF,
                                onPanelGlassModeChange = {},
                                sliderGlassMode = com.paneplay.ui.glass.SliderGlassMode.DEFAULT,
                                onSliderGlassModeChange = {},
                                bottomBarStyle = com.paneplay.ui.glass.BottomBarStyle.MD3,
                                onBottomBarStyleChange = {},
                                glassLevel = com.paneplay.ui.glass.GlassLevel.DEFAULT,
                                onGlassLevelChange = {},
                                glassOverrideEnabled = false,
                                onGlassOverrideEnabledChange = {},
                                topBarBlur = false,
                                onTopBarBlurChange = {},
                            ),
                            library = SettingsLibraryArgs(
                                onOpenToolbarEditor = {},
                                onOpenScope = {},
                                onManageFolders = {},
                            ),
                            diagnostics = SettingsDiagnosticsArgs(
                                crashReportAvailable = false,
                                onExportCrashReport = {},
                                onExportRuntimeLog = {},
                                onExportThumbnailDiagnostic = {},
                                exportInFlight = false,
                                crashReportTargetPath = "/tmp/x.txt",
                                exportFeedback = null,
                                onDismissExportFeedback = {},
                            ),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        // 进「外观」二级页——深浅色胶囊在这一页
        composeRule.onNodeWithText("外观").performClick()
        composeRule.waitForIdle()
    }

    /**
     * 点「深色」胶囊 → 揭示必须被触发，且圆心坐标必须**落在该行范围内**（不是 (0,0)）。
     *
     * 判据取自需求（「从按键那里开始扩散」）：圆心必须离胶囊很近，而不是屏幕原点。
     */
    @Test
    fun clickingThemeChipTriggersRevealFromChipPosition() {
        setUp(dark = false)
        composeRule.onNodeWithText("深色").performClick()
        composeRule.waitForIdle()

        assertNotNull(
            "点击深浅色胶囊必须触发主题揭示（trigger 从未被调到 = 接线断了）",
            captured,
        )
        assertEquals("揭示只应触发一次", 1, triggerCount)

        // 强判据：圆心必须**落在被点击的那个胶囊的范围内**。
        // 取胶囊在组合根里的真实 bounds（语义节点给的就是根坐标），再断言圆心在框内。
        // 不要退回「x > 0」「y > 0」这类弱判据：局部坐标同样满足它们——
        //   实测反向注入「漏掉 positionInRoot 换算」时，弱判据**全绿**（放过了一个真缺陷）。
        val chip = composeRule.onNodeWithText("深色").fetchSemanticsNode().boundsInRoot
        val o = captured!!
        assertTrue(
            "揭示圆心 $o 必须落在被点击胶囊的范围内 $chip——" +
                "偏离即说明圆心算错（漏 positionInRoot 换算会让它偏到行内局部坐标，通常偏上）",
            o.x >= chip.left && o.x <= chip.right && o.y >= chip.top && o.y <= chip.bottom,
        )
    }

    /** 点「浅色」同样必须触发——防「只有某个分支接了线」。 */
    @Test
    fun clickingLightChipAlsoTriggersReveal() {
        setUp(dark = true)
        composeRule.onNodeWithText("浅色").performClick()
        composeRule.waitForIdle()
        assertNotNull("点浅色胶囊也必须触发揭示", captured)
        val chip = composeRule.onNodeWithText("浅色").fetchSemanticsNode().boundsInRoot
        val o = captured!!
        assertTrue(
            "圆心 $o 必须落在被点击的「浅色」胶囊范围内 $chip",
            o.x >= chip.left && o.x <= chip.right && o.y >= chip.top && o.y <= chip.bottom,
        )
    }
}
