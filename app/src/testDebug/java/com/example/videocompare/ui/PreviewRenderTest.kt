package com.example.videocompare.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.example.videocompare.feature.compare.ComparisonDisplayMode
import com.example.videocompare.feature.compare.FreezeBar
import com.example.videocompare.feature.compare.HoldSpeedBadge
import com.example.videocompare.feature.compare.WorkspaceToolbar
import com.example.videocompare.ui.theme.VideoCompareTheme
import com.github.takahirom.roborazzi.captureRoboImage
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

    private enum class Scene { VOLUME_FLASH, SEEK_FLASH_LIGHT, FLASH_WITH_BADGE, HOLD_FWD_DARK, HOLD_FWD_LIGHT, HOLD_BACKWARD }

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
            Scene.HOLD_BACKWARD -> "step-hold-backward-dark"
        }

    /**
     * 手势瞬时提示与长按徽章的离线核对：两类反馈都铺在画面上，底色深浅不定，
     * 深色胶囊在浅色画面（雪景/白墙）上是否够对比、两者是否撞在一起，纯逻辑测不出。
     */
    @Test
    fun videoOverlays() {
        composeRule.setContent {
            VideoCompareTheme {
                val backdrop = when (scene) {
                    Scene.SEEK_FLASH_LIGHT, Scene.HOLD_FWD_LIGHT -> Color(0xFFE8E8E8)
                    Scene.FLASH_WITH_BADGE -> Color(0xFF1E1E1E)
                    else -> Color(0xFF141414)
                }
                Box(Modifier.fillMaxSize().background(backdrop)) {
                    val badge = when (scene) {
                        Scene.FLASH_WITH_BADGE -> 4f to true
                        Scene.HOLD_FWD_DARK, Scene.HOLD_FWD_LIGHT -> 4f to true
                        Scene.HOLD_BACKWARD -> 4f to false
                        else -> null
                    }
                    if (badge != null) {
                        Box(Modifier.align(Alignment.TopCenter).padding(top = 12.dp)) {
                            HoldSpeedBadge(speed = badge.first, showSpeed = badge.second)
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
            Scene.HOLD_BACKWARD,
        )
    }

    /** 工具条在 320dp 窄屏的溢出、以及冻结条大数值排版。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun toolbarNarrowAndFreezeBar() {
        composeRule.setContent {
            MaterialTheme { Column { Toolbar(vertical = false) } }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/toolbar-narrow.png")
    }

    @Test
    fun toolbarWide() {
        composeRule.setContent {
            MaterialTheme { Column { Toolbar(vertical = false) } }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/toolbar.png")
    }

    /** 冻结条独立出图（大数值 + 路数） */
    @Test
    fun freezeBar() {
        composeRule.setContent {
            MaterialTheme {
                Spacer(Modifier.height(8.dp))
                FreezeBar(positionMs = 12345678, routeCount = 4)
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/freezebar.png")
    }

    @androidx.compose.runtime.Composable
    private fun Toolbar(vertical: Boolean) {
        WorkspaceToolbar(
            vertical = vertical,
            displayMode = ComparisonDisplayMode.SPLIT,
            onDisplayModeChange = {},
            anySourcePlaying = false,
            onPlayPause = {},
            allSourcesAsync = false,
            onScopeChange = {},
            onSyncRestore = {},
            audioVolumePercent = 80,
            onAudioVolumeChange = {},
            isMuted = false,
            onMuteChange = {},
            onToggleScreenOrientation = {},
            hScroll = rememberScrollState(),
            vScroll = rememberScrollState(),
            onOpenControl = {},
            onOpenInspect = {},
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
