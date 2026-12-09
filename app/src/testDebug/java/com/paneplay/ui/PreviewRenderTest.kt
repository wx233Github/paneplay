package com.paneplay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.paneplay.feature.compare.ComparisonDisplayMode
import com.paneplay.feature.compare.HoldSpeedBadge
import com.paneplay.feature.compare.LoopRecordingPhase
import com.paneplay.feature.compare.ToolbarConfig
import com.paneplay.feature.compare.WorkspaceToolbar
import com.paneplay.feature.compare.testControls
import com.paneplay.ui.theme.PanePlayTheme
import com.paneplay.ui.theme.ToneEditor
import com.paneplay.ui.theme.ToneSeed
import com.paneplay.ui.theme.customSeedColor
import com.paneplay.ui.theme.primaryColor
import com.paneplay.ui.theme.rememberToneEditorState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * **人类看的**离线出图（本机无设备时的视觉通道）。这里没有断言，也不该有。
 *
 * 两条纪律：
 *  · 出图是给眼睛看的，机器判不了的约束不要伪装成测试 —— 能机器判的做成带断言的：
 *    量真实像素（`VideoBadgeLayoutTest.leftEdgesAlign`）、同行判定（`DetachedBadgeRowTest`）、
 *    几何（`ChoicePillGeometryTest`）。
 *  · **每个测试只调一次 `setContent`**（Compose 限制，第二次调用直接抛
 *    `IllegalStateException: Cannot call setContent twice per test`）。所以同一测试里出多张图
 *    必须靠**切换被渲染的场景状态**，而不是反复 setContent —— 这也正是"每个形态一个 @Test"
 *    这个反模式的由来，代价是每个方法都重复一遍 Robolectric 启动与渲染。
 *
 * 跑法：`./gradlew testDebugUnitTest --tests "*PreviewRenderTest*" -Proborazzi.test.record=true`
 * 出图：`app/build/roborazzi/` 下的 png（注意：KDoc 里不能写 `roborazzi/` 紧跟星号的路径 ——
 * Kotlin 块注释可嵌套，那个斜杠加星号会开一个嵌套注释，整个文件报「Unclosed comment」）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PreviewRenderTest {
    @get:Rule
    val composeRule = createComposeRule()

    /** 当前场景（由测试切换，见上面「每个测试只 setContent 一次」的说明）。 */
    private var scene by mutableStateOf(Scene.VOLUME_FLASH)

    private enum class Scene { VOLUME_FLASH, SEEK_FLASH_LIGHT, FLASH_WITH_BADGE, HOLD_FWD_DARK, HOLD_FWD_LIGHT }

    private fun shoot(vararg scenes: Scene) {
        scenes.forEach { target ->
            scene = target
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage("build/roborazzi/${target.fileName}.png")
        }
    }

    private val Scene.fileName: String
        get() = when (this) {
            Scene.VOLUME_FLASH -> "gesture-flash-volume"
            Scene.SEEK_FLASH_LIGHT -> "gesture-flash-seek-light"
            Scene.FLASH_WITH_BADGE -> "gesture-flash-with-badge"
            Scene.HOLD_FWD_DARK -> "step-hold-forward-dark"
            Scene.HOLD_FWD_LIGHT -> "step-hold-forward-light"
        }

    /**
     * 手势瞬时提示与长按徽章的离线核对：两类反馈都铺在画面上，底色深浅不定，
     * 深色胶囊在浅色画面（雪景/白墙）上是否够对比、两者是否撞在一起，纯逻辑测不出。
     */
    @Test
    fun videoOverlays() {
        composeRule.setContent {
            PanePlayTheme {
                val backdrop = when (scene) {
                    Scene.SEEK_FLASH_LIGHT, Scene.HOLD_FWD_LIGHT -> Color(0xFFE8E8E8)
                    Scene.FLASH_WITH_BADGE -> Color(0xFF1E1E1E)
                    else -> Color(0xFF141414)
                }
                Box(Modifier.fillMaxSize().background(backdrop)) {
                    val badge = when (scene) {
                        Scene.FLASH_WITH_BADGE, Scene.HOLD_FWD_DARK, Scene.HOLD_FWD_LIGHT -> 4f
                        else -> null
                    }
                    if (badge != null) {
                        Box(Modifier.align(Alignment.TopCenter).padding(top = 12.dp)) {
                            HoldSpeedBadge(speed = badge)
                        }
                    }
                    val flash = when (scene) {
                        Scene.VOLUME_FLASH -> "音量 62%"
                        Scene.SEEK_FLASH_LIGHT -> "+12s"
                        Scene.FLASH_WITH_BADGE -> "亮度 45%"
                        else -> null
                    }
                    if (flash != null) FlashPill(Modifier.align(Alignment.Center), flash)
                }
            }
        }
        shoot(
            Scene.VOLUME_FLASH,
            Scene.SEEK_FLASH_LIGHT,
            Scene.FLASH_WITH_BADGE,
            Scene.HOLD_FWD_DARK,
            Scene.HOLD_FWD_LIGHT,
        )
    }

    /** 工具条在 320dp 窄屏的溢出。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun toolbarNarrow() {
        composeRule.setContent {
            MaterialTheme { Column { Toolbar(vertical = false) } }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/toolbar-narrow.png")
    }

    /**
     * 「色调」编辑器的三个形态：网格页（空色板）/ 网格页（有色板）/ 滑块页。
     *
     * 为什么要单独出图：滑杆轨道颜色由**当前色相**生成（`ToneSlider` 的渐变）、矩阵准星压在
     * 60 格色面上、页脚两键同高同宽、色值框与预览块对齐——这些挤在一屏里的关系纯逻辑测不出。
     * 切换靠 `palette` 状态与页签点击，不重复 `setContent`（Compose 限制）。
     */
    @Test
    fun toneSection() {
        var palette by mutableStateOf(emptyList<Int>())
        composeRule.setContent {
            val fixedTone = ToneSeed.PURPLE.primaryColor(dark = false)
            val state = rememberToneEditorState(
                entryCustomSeed = null,
                entryColor = customSeedColor(null),
                fixedToneColor = fixedTone,
                onPreview = {},
                onCommit = {},
                onDismiss = {},
            )
            PanePlayTheme(toneSeed = ToneSeed.PURPLE) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(28.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ToneEditor(
                            state = state,
                            tonePalette = palette,
                            onTonePaletteChange = { palette = it },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/tone-grid-empty.png")
        palette = listOf(0x2E7D32, 0xC2185B, 0x0277BD)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/tone-grid-with-palette.png")
        // 第二页：三条 HSV 滑杆（页签是 ToneSection 内部状态，外部改不了）
        composeRule.onNodeWithText("滑块取色").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/tone-sliders.png")
    }

    @Test
    fun toolbarWide() {
        composeRule.setContent {
            MaterialTheme { Column { Toolbar(vertical = false) } }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/toolbar.png")
    }

    /**
     * 左固定键的「重播全部」形态：全播完（Replay + 重播全部）/ 部分播完（仍是 PlayArrow +
     * 播放全部）/ 在播（Pause + 暂停全部）三档。
     *
     * 为什么要出图：换图标后文案变长（「重播全部」比「播放全部」同宽，但「暂停全部」不是），
     * 窄屏 + 放大字阶下这枚键会不会把右侧的档位胶囊挤出去，纯逻辑测不出。
     */
    @Test
    fun toolbarReplayStates() {
        var allEnded by mutableStateOf(true)
        var anyPlaying by mutableStateOf(false)
        composeRule.setContent {
            MaterialTheme {
                Column { Toolbar(vertical = false, allEnded = allEnded, anySourcePlaying = anyPlaying) }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/toolbar-replay-all-ended.png")
        allEnded = false
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/toolbar-replay-partial-ended.png")
        anyPlaying = true
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/toolbar-replay-playing.png")
    }

    /**
     * 字阶档：**每档一个 @Test**（`fontScale` 作参数、不靠状态切换）。
     *
     * 教训：把 `fontScale` 做成状态、在同一测试里连抓三张，三张 png 的 MD5 完全相同 ——
     * 等于没出图而看起来出了。项目里已验证可行的是 `ControlPanelLayoutTest.renderAtFontScale`
     * 那种「参数进、一次 setContent」的写法，这里照搬。
     */
    private fun shootToolbarAtFontScale(fontScale: Float, path: String) {
        composeRule.setContent {
            val base = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(base.density, fontScale),
            ) {
                MaterialTheme {
                    Column { Toolbar(vertical = false, allEnded = true) }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(path)
    }

    @Test
    fun toolbarReplayFont100() =
        shootToolbarAtFontScale(1f, "build/roborazzi/toolbar-replay-font100.png")

    @Test
    fun toolbarReplayFont125() =
        shootToolbarAtFontScale(1.25f, "build/roborazzi/toolbar-replay-font125.png")

    @Test
    fun toolbarReplayFont150() =
        shootToolbarAtFontScale(1.5f, "build/roborazzi/toolbar-replay-font150.png")

    @Test
    fun toolbarReplayFont200() =
        shootToolbarAtFontScale(2f, "build/roborazzi/toolbar-replay-font200.png")

    /** 窄屏 320dp 下的「重播全部」：这是最容易被挤爆的一档。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun toolbarReplayNarrow() {
        composeRule.setContent {
            MaterialTheme { Column { Toolbar(vertical = false, allEnded = true) } }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/toolbar-replay-narrow320.png")
    }

    /** 横屏（右列胶囊）下的「重播全部」。 */
    @Test
    @Config(sdk = [34], qualifiers = "w844dp-h390dp-xhdpi")
    fun toolbarReplayLandscape() {
        composeRule.setContent {
            MaterialTheme { Column { Toolbar(vertical = true, allEnded = true) } }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/toolbar-replay-landscape.png")
    }

    @androidx.compose.runtime.Composable
    private fun Toolbar(
        vertical: Boolean,
        allEnded: Boolean = false,
        anySourcePlaying: Boolean = false,
    ) {
        WorkspaceToolbar(
            openSliderPopover = null,
            onSliderPopoverToggle = { _, _, _ -> },
            vertical = vertical,
            displayMode = ComparisonDisplayMode.SPLIT,
            onDisplayModeChange = {},
            anySourcePlaying = anySourcePlaying,
            allEnded = allEnded,
            toolbarConfig = ToolbarConfig.DEFAULT,
            onPlayPause = {},
            allSourcesAsync = false,
            onScopeChange = {},
            onSyncRestore = {},
            audioVolumePercent = 80,
            onAudioVolumeChange = {},
            isMuted = false,
            onMuteChange = {},
            onToggleScreenOrientation = {},
            controls = testControls(),
            hScroll = rememberScrollState(),
            vScroll = rememberScrollState(),
            onOpenControl = {},
            onOpenInspect = {},
            loopRecordPhase = LoopRecordingPhase.IDLE,
            loopDraftStartMs = -1L,
            loopDraftEndMs = -1L,
            onLoopRecordStart = {},
            onLoopRecordEnd = {},
            onLoopRecordCommit = {},
        )
    }

    @androidx.compose.runtime.Composable
    private fun FlashPill(modifier: Modifier, text: String) {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(50),
            color = Color.Black.copy(alpha = 0.62f),
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
