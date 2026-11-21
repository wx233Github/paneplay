package com.guanlan.compare.feature.compare

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import com.guanlan.compare.ui.theme.Spacing
import com.guanlan.compare.ui.theme.VideoCompareTheme
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.guanlan.compare.ui.glass.ToolbarGlassMode

/**
 * 工具条胶囊化后的离线出图（本机无设备时的视觉通道）。
 *
 * 用**真实** [WorkspaceToolbar] + [ToolbarCapsule] 渲染新几何：竖屏底部浮层胶囊（含分屏滚动
 * 内缩）、横屏右列胶囊。视频区用简化方块代替真实 VideoPane（真 surface 要真实 Player），
 * 方块上的角部控件按 VideoPane 实测位置复刻：顶部左角色徽章、顶部右换行 40dp、底部 48dp 进度行。
 *
 * 跑法（**debug 变体**，quick 变体没有 ui-test-manifest 的 ComponentActivity）：
 * `./gradlew testDebugUnitTest --tests "*ToolbarCapsuleLayoutTest*" -Proborazzi.test.record=true`
 * 出图在 `app/build/roborazzi/toolbar-capsule-*.png`。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
@UnstableApi
class ToolbarCapsuleLayoutTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val videoColor = Color(0xFF3C3F44)

    @Composable
    private fun toolbar(vertical: Boolean) {
        WorkspaceToolbar(
            openSliderPopover = null,
            onSliderPopoverToggle = { _, _, _ -> },
            vertical = vertical,
            displayMode = ComparisonDisplayMode.SPLIT,
            onDisplayModeChange = {},
            anySourcePlaying = false,
            allEnded = false,
            toolbarConfig = ToolbarConfig.DEFAULT,
            onPlayPause = {},
            allSourcesAsync = false,
            onScopeChange = {},
            onSyncRestore = {},
            autoReplay = true,
            onAutoReplayChange = {},
            audioVolumePercent = 80L,
            onAudioVolumeChange = {},
            isMuted = false,
            onMuteChange = {},
            onToggleScreenOrientation = {},
            controls = testControls(),
            hScroll = rememberScrollState(),
            vScroll = rememberScrollState(),
            onOpenControl = {},
            onOpenInspect = {},
            onOpenSettings = {},
            loopRecordPhase = LoopRecordingPhase.IDLE,
            loopDraftStartMs = -1L,
            loopDraftEndMs = -1L,
            onLoopRecordStart = {},
            onLoopRecordEnd = {},
            onLoopRecordCommit = {},
        )
    }

    @Composable
    private fun mockTile(label: String, modifier: Modifier) {
        Box(modifier.clip(RoundedCornerShape(4.dp)).background(videoColor)) {
            Text(
                label,
                color = Color.White,
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.align(Alignment.Center),
            )
            Surface(
                modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 8.dp),
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.45f),
            ) {
                Text(
                    "参考 · 30fps",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Box(
                Modifier.align(Alignment.TopEnd).padding(4.dp).size(40.dp)
                    .background(Color.Black.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("⇩", color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.fillMaxWidth(0.9f).height(4.dp).background(Color.White.copy(alpha = 0.35f)))
            }
        }
    }

    @Composable
    private fun sessionBar() = Box(
        Modifier.fillMaxWidth().height(56.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text("当前会话名", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = Spacing.page))
    }

    /** 竖屏：工作区（分屏滚动 + 胶囊脚位内缩）+ 底部浮层胶囊，与 CompareScreen 同构 */
    @Composable
    private fun portrait(count: Int, scrollToEnd: Boolean) {
        val scrollState = rememberScrollState()
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            sessionBar()
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Spacing.page)) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(scrollState).padding(bottom = ToolbarScrollInset),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    repeat(count) { i ->
                        mockTile("第 ${i + 1} 路", Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                    }
                }
                if (scrollToEnd) {
                    androidx.compose.runtime.LaunchedEffect(Unit) { scrollState.scrollTo(scrollState.maxValue) }
                }
                Box(
                    Modifier.align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = Spacing.page, vertical = ToolbarCapsuleMargin)
                ) {
                    ToolbarCapsule(glassMode = ToolbarGlassMode.DEFAULT, glassBackdrop = null) { Box(Modifier.padding(horizontal = 6.dp)) { toolbar(false) } }
                }
            }
        }
    }

    /** 横屏：右置竖列胶囊 + 固定 2×2 舞台 */
    @Composable
    private fun landscape(
        videoBounds: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null,
        capsuleBounds: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null,
    ) {
        Row(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                .padding(horizontal = Spacing.page).padding(bottom = 4.dp),
        ) {
            Box(Modifier.weight(1f).onGloballyPositioned { videoBounds?.invoke(it.boundsInRoot()) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(listOf("1", "2"), listOf("3", "4")).forEach { labels ->
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            labels.forEach { mockTile(it, Modifier.weight(1f).fillMaxHeight()) }
                        }
                    }
                }
            }
            ToolbarCapsule(
                modifier = Modifier.onGloballyPositioned { capsuleBounds?.invoke(it.boundsInRoot()) },
                glassMode = ToolbarGlassMode.DEFAULT,
                glassBackdrop = null,
            ) {
                toolbar(true)
            }
        }
    }

    @Test
    fun portraitTwoSources() {
        composeRule.setContent { VideoCompareTheme { portrait(count = 2, scrollToEnd = false) } }
        composeRule.onRoot().captureRoboImage("build/roborazzi/toolbar-capsule-portrait-2.png")
    }

    // 这里**不给出玻璃态的出图用例**：Roborazzi 的 `captureRoboImage` 在录制本库
    // `GraphicsLayer` 时会让测试进程 SIGSEGV（exit 139，实测稳定复现），而换 `decorView.draw()`
    // 就正常——是录制路径的 native 崩溃，不是玻璃本身的问题。玻璃的「生效/回落」由
    // `LiquidGlassToolbarTest` 用进程内取像素判定（门），无需再补一张离线图。

    @Test
    fun portraitFourSourcesScrolled() {
        composeRule.setContent { VideoCompareTheme { portrait(count = 4, scrollToEnd = true) } }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/toolbar-capsule-portrait-4-bottom.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun portraitNarrow() {
        composeRule.setContent { VideoCompareTheme { portrait(count = 2, scrollToEnd = false) } }
        composeRule.onRoot().captureRoboImage("build/roborazzi/toolbar-capsule-portrait-narrow.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w844dp-h390dp-xhdpi")
    fun landscapeRightColumn() {
        composeRule.setContent { VideoCompareTheme { landscape() } }
        composeRule.onRoot().captureRoboImage("build/roborazzi/toolbar-capsule-landscape.png")
    }

    /**
     * 横屏胶囊必须与视频区等高、两端齐平（实测过原差 16dp：胶囊上下各内缩 8dp 外边距）。
     * 这是一个离线回归门：容器外观改动碰到这圈外边距就会在这里红。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w844dp-h390dp-xhdpi")
    fun landscapeCapsuleMatchesVideoAreaHeight() {
        var video: androidx.compose.ui.geometry.Rect? = null
        var capsule: androidx.compose.ui.geometry.Rect? = null
        composeRule.setContent {
            VideoCompareTheme {
                landscape(videoBounds = { video = it }, capsuleBounds = { capsule = it })
            }
        }
        composeRule.waitForIdle()
        val v = requireNotNull(video) { "未量到视频区" }
        val c = requireNotNull(capsule) { "未量到胶囊" }
        println("PROBE video=$v capsule=$c")
        assertTrue("胶囊顶部 ${c.top} 未与视频区 ${v.top} 齐平", kotlin.math.abs(c.top - v.top) < 1f)
        assertTrue("胶囊底部 ${c.bottom} 未与视频区 ${v.bottom} 齐平", kotlin.math.abs(c.bottom - v.bottom) < 1f)
    }
}
