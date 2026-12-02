package com.paneplay.feature.compare

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.paneplay.media.VideoMetadata
import com.paneplay.playback.GestureSettings
import com.paneplay.playback.SourceRole
import com.paneplay.ui.theme.PanePlayTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.lang.reflect.Proxy

/**
 * 裁剪/整帧路径的**单指手势**端到端门（用户 2026-10-04 拍板「五布局全功能」）。
 *
 * 为什么必须是端到端：源码扫描只能证明「参数传了」，证不了**手势真的会调到它**——逐路那条
 * 曾有整整一个版本亮度没接线（`BrightnessWiringTest` 的由来）。这里走真实
 * [SharedComparisonSurface] + 真实裁剪格，在格内做竖滑/横滑，断言回调**被打到**。
 *
 * 装置要点（照 [GestureBrightnessE2ETest] 的教训）：
 *  · 起点取标识那一行的正下方——画布 16:9 contain 后是居中一条，按屏幕比例算会点到画布外；
 *    标识行必然在格内，取它的下缘往下一点即稳在同一格；x 取标识左侧 ⇒ 落在该格**左半屏**。
 *  · 对照组是「同一条手势 + 开关关掉」：证明红/绿来自分派，而不是装置见谁调谁。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
@UnstableApi
class CroppedPaneGestureTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun fakePlayer(): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { proxy, method, args ->
        when (method.name) {
            "equals" -> proxy === args?.getOrNull(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "FakePlayer@${Integer.toHexString(System.identityHashCode(proxy))}"
        }
        if (method.name == "getApplicationLooper") return@newProxyInstance android.os.Looper.getMainLooper()
        when (method.returnType) {
            Boolean::class.javaPrimitiveType -> false
            Int::class.javaPrimitiveType -> 0
            Long::class.javaPrimitiveType -> 0L
            Float::class.javaPrimitiveType -> 0f
            else -> null
        }
    } as Player

    private fun videos(): List<CompareVideo> = listOf(0, 1).map { index ->
        CompareVideo(
            id = "video-$index",
            uri = Uri.parse("content://fake/v$index.mp4"),
            player = fakePlayer(),
            isReference = index == 0,
            metadata = VideoMetadata(
                width = 1920,
                height = 1080,
                mimeType = "video/avc",
                codecString = "avc1.640028",
                frameRate = 30f,
                displayName = "sample-$index.mp4",
                bitrateBps = 8_000_000L,
            ),
            role = if (index == 0) SourceRole.REF else SourceRole.UNASSIGNED,
        )
    }

    private val brightnessCalls = mutableListOf<Float>()
    private val seekCommits = mutableListOf<Long>()

    @Composable
    private fun Surface(gestures: GestureSettings) {
        // 提示的延时收起由**注入的虚拟时钟**驱动：把提示时间源绑到 Compose 测试时钟，
        // 于是「抬手 1.5s 后自动收起」可以随 mainClock 推进被验证（真实时钟在测试里不走）。
        CompositionLocalProvider(LocalGestureFlashClock provides { composeRule.mainClock.currentTime }) {
            PanePlayTheme {
                Box(Modifier.fillMaxSize()) {
                    SharedComparisonSurface(
                        videos = videos(),
                        isSeeking = false,
                        displayMode = ComparisonDisplayMode.SAME_CANVAS,
                        inspectionMode = null,
                        overlayOpacity = 50L,
                        blinkIntervalMs = 500L,
                        isVideoOverlayEnabled = true,
                        performanceOverlayEnabled = true,
                        performanceStates = emptyMap(),
                        readyStates = emptyMap(),
                        playbackTelemetry = emptyMap(),
                        syncTelemetry = emptyMap(),
                        blockedStates = emptyMap(),
                        offsetsMs = emptyMap(),
                        onReferenceSourceChange = {},
                        onRoleChange = { _, _ -> },
                        onOffsetChange = { _, _ -> },
                        analysisTargetSource = null,
                        controls = testControls(
                            onBrightnessChange = { brightnessCalls += it },
                            onSourceSeekCommit = { _, target -> seekCommits += target },
                            sourcePositionMs = { 30_000L },
                            sourceDurationMs = { 60_000L },
                        ),
                        gestures = gestures,
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT,
                    )
                }
            }
        }
    }

    /** 在标识行下方的左半屏区域做单指拖动（dx/dy 由调用方给）。 */
    private fun dragOnZone(dx: Float, dy: Float) {
        val row = composeRule.onAllNodesWithText("1920×1080", substring = true).onFirst()
            .fetchSemanticsNode().boundsInRoot
        val start = Offset(row.left + 20f, row.bottom + 60f)
        composeRule.onRoot().performTouchInput {
            down(start)
            moveBy(Offset(dx * 0.4f, dy * 0.4f))
            moveBy(Offset(dx * 0.6f, dy * 0.6f))
            up()
        }
        composeRule.waitForIdle()
    }

    private fun hasText(t: String): Boolean =
        composeRule.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()

    /** 用户第 1 步：裁剪/整帧档的手势也要浮出提示胶囊（与逐路同一份样式）。 */
    @Test
    fun gestureShowsHintPillInCroppedZone() {
        composeRule.setContent { Surface(GestureSettings(brightnessEnabled = true)) }
        composeRule.waitForIdle()
        dragOnZone(dx = 0f, dy = -160f)
        assertTrue("裁剪档手势必须浮出提示胶囊（如「亮度 62%」），实测没有", hasText("亮度"))
    }

    /**
     * ① 配套机制门：抬手后提示必须**自己收掉**（1.5s 保留窗 + 回收驱动器）。
     * 只把提示 UI 抽成共用组件而不搬回收机制 → 提示永不消失（真机已踩），这条门就是防它。
     */
    @Test
    fun gestureHintFadesOutAfterGestureEnds() {
        composeRule.setContent { Surface(GestureSettings(brightnessEnabled = true)) }
        composeRule.waitForIdle()
        dragOnZone(dx = 0f, dy = -160f)
        assertTrue("抬手后短时间窗内提示应还在（1.5s 保留）", hasText("亮度"))
        composeRule.mainClock.autoAdvance = false
        composeRule.mainClock.advanceTimeBy(3_000L)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertFalse("抬手 1.5s 后提示必须自动消失（配套回收驱动器）", hasText("亮度"))
    }

    /** 左半屏竖滑 = 亮度；开关打开时必须打到回调。 */
    @Test
    fun verticalSwipeOnCroppedZoneRecruitsBrightness() {
        brightnessCalls.clear()
        composeRule.setContent { Surface(GestureSettings(brightnessEnabled = true)) }
        composeRule.waitForIdle()
        dragOnZone(dx = 0f, dy = -160f)
        assertTrue(
            "裁剪格上的竖滑必须调到亮度回调（全功能：与逐路同一份手势实现），实测 0 次",
            brightnessCalls.isNotEmpty(),
        )
    }

    /** 对照组：同一条手势、把亮度开关关掉 ⇒ 不得调到它（证明上面那条来自分派而非装置）。 */
    @Test
    fun verticalSwipeDoesNothingWhenBrightnessGestureIsOff() {
        brightnessCalls.clear()
        composeRule.setContent { Surface(GestureSettings(brightnessEnabled = false)) }
        composeRule.waitForIdle()
        dragOnZone(dx = 0f, dy = -160f)
        assertFalse(
            "亮度手势关掉后不得再调回调（否则等于开关无效）",
            brightnessCalls.isNotEmpty(),
        )
    }

    /** 横滑 = 进退：抬手时才提交 seek，且目标位置必须落在时长内。 */
    @Test
    fun horizontalSwipeOnCroppedZoneCommitsSeek() {
        seekCommits.clear()
        composeRule.setContent { Surface(GestureSettings()) }
        composeRule.waitForIdle()
        dragOnZone(dx = 140f, dy = 0f)
        assertTrue(
            "裁剪格上的横滑必须在抬手时提交 seek（全功能），实测 0 次",
            seekCommits.isNotEmpty(),
        )
        assertTrue(
            "提交的位置必须落在 [0, 时长] 内，实测 ${seekCommits.firstOrNull()}",
            seekCommits.all { it in 0L..60_000L },
        )
    }
}
