package com.paneplay.ui.theme

import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.paneplay.playback.DecoderMode
import com.paneplay.playback.GestureSettings
import com.paneplay.ui.glass.GlassLevel
import com.paneplay.ui.glass.PanelGlassMode
import com.paneplay.ui.glass.SliderGlassMode
import com.paneplay.ui.glass.ToolbarGlassMode
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 主题揭示的**宿主级端到端门**：把 `MainActivity` 设置覆盖层的**真实结构**原样拼起来，
 * 真实点击深浅色胶囊，断言动画中途屏幕上**同时**存在旧主题与新主题的底色。
 *
 * ## 为什么装置必须逐字复刻 `MainActivity`（本门踩过两次， 不要简化）
 * 第一版装置只写了「主题状态 + 揭示状态 + 修饰符 + provider」，测试**全绿**，
 * 但真机报「没有揭示动画」。原因：简化掉的三个元素恰恰是宿主真实环境的一部分——
 * `AnimatedVisibility`（内部带 fadeOut 的 alpha 图层）、`settingsFlip`
 * （`graphicsLayer { shape; clip = true }`）、`Surface(color = background)`。
 * 凡是「在真机某个特定容器里才失效」的缺陷，简化装置一定放过。
 *
 * ## 判据（能区分两态）
 * 揭示生效时圆外是**冻结的旧底色**、圆内是**新底色**，两色必然共存；
 * 未生效时全屏只剩一种底色。故断言「两种底色的像素数都 > 0」。
 *
 * 色值取自本项目实测：浅色档紫种子 `#FDF7FF`、深色档 `#141218`。
 *
 * 跑法：`./gradlew testDebugUnitTest --tests "*ThemeRevealHostE2ETest*"`
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class ThemeRevealHostE2ETest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    /**
     * 一个**远离圆心**的采样点（左下角）。屏幕 780×1688、圆心在右上 (620,300)，
     * 揭示半径按「到最远角」算，200ms 时只覆盖圆心附近，故左下角必然在**圆外**。
     */
    private fun cornerPixel(): Int {
        val bmp = composeRule.onRoot().captureToImage().asAndroidBitmap()
        return bmp.getPixel(bmp.width / 20, bmp.height - bmp.height / 20)
    }

    /** 圆心附近的采样点（揭示圆内，应显示新主题）。 */
    private fun nearCenterPixel(): Int {
        val bmp = composeRule.onRoot().captureToImage().asAndroidBitmap()
        return bmp.getPixel(620, 300)
    }

    /**
     * `MainActivity` 设置覆盖层的**逐字复刻**。
     *
     * 与 `MainActivity.kt` 对应关系（行号为查阅用，改动那里后请同步这里）：
     * - `AnimatedVisibility(visible = settingsOpen, enter = None, exit = fadeOut)` → `:2034`
     * - `settingsFlip = Modifier.graphicsLayer { shape; clip = true }` → `:2065`
     * - `Surface(Modifier.fillMaxSize().then(settingsFlip).then(themeRevealEffect(...)), color = background)` → `:2092`
     * - `CompositionLocalProvider(LocalThemeRevealTrigger provides ...)` 在 **Surface 内容里** → `:2112`
     */
    @Composable
    private fun MainActivityLikeOverlay() {
        var themeMode by remember { mutableStateOf(ThemeMode.LIGHT) }
        var themeReveal by remember { mutableStateOf<ThemeRevealRequest?>(null) }

        PanePlayTheme(themeMode = themeMode, toneSeed = ToneSeed.PURPLE) {
            Box(Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = true,
                    enter = EnterTransition.None,
                    exit = fadeOut(),
                ) {
                    val revealNow = themeReveal
                    val onRevealFinished: () -> Unit = { themeReveal = null }
                    // 与 MainActivity 的 settingsFlip 同形（真实值在入场结束后为 scale=1/translationX=0，
                    // 但 shape 与 clip 常驻——这正是上一版简化装置漏掉的部分）
                    val settingsFlip = Modifier.graphicsLayer {
                        alpha = 1f
                        shape = RoundedCornerShape(24.dp)
                        clip = true
                    }
                    Surface(
                        Modifier
                            .fillMaxSize()
                            .then(settingsFlip)
                            .then(
                                Modifier.themeRevealEffect(
                                    reveal = revealNow,
                                    onFinished = onRevealFinished,
                                ),
                            ),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        CompositionLocalProvider(
                            LocalThemeRevealTrigger provides { origin ->
                                themeReveal = ThemeRevealRequest(origin)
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
                                    gestureSettings = GestureSettings(),
                                    onGestureSettingsChange = {},
                                ),
                                appearance = SettingsAppearanceArgs(
                                    themeMode = themeMode,
                                    onThemeModeChange = { themeMode = it },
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
        }
    }

    @Test
    fun realMainActivityOverlayRevealsOldAndNewThemeCoexistingMidAnimation() {
        composeRule.setContent { MainActivityLikeOverlay() }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("外观").performClick()
        composeRule.waitForIdle()

        // ① 揭示**之前**记下两个点的颜色——这就是「旧主题」的基准。
        val cornerBefore = cornerPixel()
        val centerBefore = nearCenterPixel()

        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithText("深色").performClick()
        composeRule.waitForIdle()

        // ② 闪现帧（t=0，一毫秒都不推进）：`toImageBitmap()` 是 suspend，要到下一拍才抓到，
        // 这一帧必须**直接画图层里残留的旧主题**。 若此处 `record` 了当前内容，录进去的
        //    就是**新主题**（`themeMode` 早已变），全屏铺开 = 真机症状「先闪一下新底色再出动画」。
        //    真机报的就是这个，故必须在此处设卡，只在 200ms 后采样会**漏掉它**。
        val cornerAtFlashFrame = cornerPixel()
        assertTrue(
            "闪现帧（t=0）圆外必须仍是旧主题。旧主题=#%08X 实测=#%08X —— " +
                "不同即说明揭示期间又 record 了新主题（真机表现为「先闪一下再出动画」）".format(
                    cornerBefore, cornerAtFlashFrame,
                ),
            cornerAtFlashFrame == cornerBefore,
        )

        composeRule.mainClock.advanceTimeBy(200L)
        composeRule.waitForIdle()

        val cornerAfter = cornerPixel()
        val centerAfter = nearCenterPixel()

        // ③ 强判据（弱判据踩过， 不要再退回「全屏数浅色像素」）：
        //    圆外那一点必须与揭示前**逐位相同**（= 旧帧真的被冻结住了），
        //    圆心那一点必须已经变成新主题。
        //    为什么不能用「浅色像素数 > 0」：`SettingsScreen` 自身就有浅色元素，
        //    缺陷态（旧帧没冻结、圆外露新主题）下照样能数到浅色像素 → 门形同虚设，
        //    反向注入时**不会变红**（实测踩过）。
        assertTrue(
            "圆外采样点必须保持旧主题不变（冻结帧生效）。" +
                "揭示前=#%08X 揭示中=#%08X —— 不同即说明旧帧没被冻结住".format(
                    cornerBefore, cornerAfter,
                ),
            cornerBefore == cornerAfter,
        )
        assertTrue(
            "圆心采样点必须已切到新主题。揭示前=#%08X 揭示中=#%08X —— 相同即说明档位没切或圆没长出来".format(
                centerBefore, centerAfter,
            ),
            centerBefore != centerAfter,
        )
    }
}
