package com.guanlan.compare.feature.compare

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.guanlan.compare.media.VideoMetadata
import com.guanlan.compare.playback.GestureSettings
import com.guanlan.compare.playback.SourceRole
import com.guanlan.compare.ui.theme.VideoCompareTheme
import java.lang.reflect.Proxy
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 切片/整帧路径的**标识分档**门（用户 2026-10-04 拍板）：
 *
 * 1) **单行档** = 切片（不分方向）+ **横屏**整帧：标识与漂移必须在**同一行**，且**只报「分辨率 · 漂移」**——
 *    编码/帧率/码率（原先由元数据徽章承担）与 fps/掉帧（原先由性能条承担）在这一档不显示；
 * 2) **完整档** = **竖屏**整帧 + 逐路（滚动/同屏）：仍是「徽章一行 + 性能条一行」，徽章带编码/帧率/码率、性能条带 fps。
 *    两档走的是同一个裁剪分支，靠 `compactOverlay = !fullFrame || isWide` 分档（isWide 复用画布那段的方向判定）。
 *
 * 走真实 [SharedComparisonSurface]（线上那条渲染路径），不手搭镜像装置——手搭的装置
 * 只能证明「参数传了」，证不了切片分支真的收成一行。
 *
 * ⚠ 行判定必须用纵向**中心距**：用「纵向范围相交」会把上下相邻的两行判成同一行
 * （两条都压在中线附近时范围必然相交），本项目已踩过。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
@UnstableApi
class CompactOverlayRowTest {

    @get:Rule
    val composeRule = createComposeRule()

    /** 徽章/性能条只读角色、元数据与播放态，不碰真实播放器。 */
    private fun fakePlayer(): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { proxy, method, args ->
        // 代理会拦下 Object 三方法：漏掉 equals/hashCode 会让表面绑定判据在初始态就报错
        when (method.name) {
            "equals" -> proxy === args?.getOrNull(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "FakePlayer@${Integer.toHexString(System.identityHashCode(proxy))}"
        }
        // PlayerView.setPlayer 要求 getApplicationLooper() == Looper.myLooper()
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

    @Composable
    private fun Surface(mode: ComparisonDisplayMode) {
        VideoCompareTheme {
            Box(Modifier.fillMaxSize()) {
                SharedComparisonSurface(
                    videos = videos(),
                    isSeeking = false,
                    displayMode = mode,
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
                    controls = testControls(),
                    gestures = GestureSettings(),
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT,
                )
            }
        }
    }

    /** 某段文本所在节点的纵向中心（px）。多路时同一文本会有多个节点，取第一个即可（各路形态一致）。 */
    private fun centerY(text: String): Float =
        composeRule.onAllNodesWithText(text, substring = true).onFirst().fetchSemanticsNode().boundsInRoot.center.y

    private fun hasText(text: String): Boolean =
        composeRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    /** 单行档断言（切片恒单行；整帧只在横屏单行）。⚠ 一个测试只能 setContent 一次，故每档一条用例。 */
    private fun assertCompactOverlay(label: String) {
        assertTrue("$label：标识里必须有分辨率", hasText("1920×1080"))
        assertTrue("$label：标识里必须有漂移", hasText("漂移"))
        val deltaPx = kotlin.math.abs(centerY("1920×1080") - centerY("漂移"))
        assertTrue(
            "$label：分辨率与漂移必须在同一行，实测纵向中心相差 ${deltaPx}px（同行为 0px）",
            deltaPx < 2f,
        )
        // 只保留分辨率 · 漂移：编码/帧率/码率与 fps/掉帧这一档不得出现。
        // ⚠ 否定断言的词必须是**逐路路径真会显示**的词（H.264 是格式化后的品牌名；avc 这类内部 mime 串
        //   任何一档都不显示——拿它当判据等于没有区分力，本项目已踩过）。
        listOf("H.264", "Mbps", "30fps", " fps", "掉帧").forEach { token ->
            assertTrue("$label：单行标识里不应再出现「$token」", !hasText(token))
        }
    }

    /** 完整档断言（竖屏整帧 / 逐路）：徽章带编码帧率码率、与性能条各占一行。 */
    private fun assertFullOverlay(label: String) {
        assertTrue("$label：徽章仍应带编码/帧率/码率", hasText("H.264") && hasText("Mbps"))
        assertTrue("$label：性能条仍应带 fps", hasText(" fps"))
        val deltaPx = kotlin.math.abs(centerY("1920×1080") - centerY(" fps"))
        assertTrue(
            "$label：徽章与性能条应各占一行（这正与单行档相反），实测中心相差仅 ${deltaPx}px",
            deltaPx > 4f,
        )
    }

    @Test
    fun slicePutsResolutionAndDriftOnOneLine() {
        composeRule.setContent { Surface(ComparisonDisplayMode.SAME_CANVAS) }
        composeRule.waitForIdle()
        assertCompactOverlay("切片(竖屏)")
    }

    /** 横屏整帧：与切片同一档（单行）。 */
    @Test
    @Config(sdk = [34], qualifiers = "w844dp-h390dp-xhdpi")
    fun landscapeFullFrameAlsoPutsResolutionAndDriftOnOneLine() {
        composeRule.setContent { Surface(ComparisonDisplayMode.SAME_CANVAS_FULL) }
        composeRule.waitForIdle()
        assertCompactOverlay("横屏整帧")
    }

    /** 竖屏整帧：用户拍板**保留完整标识**（每格是整屏宽的横条，两行放得下）。 */
    @Test
    fun portraitFullFrameKeepsFullBadgeOnItsOwnLine() {
        composeRule.setContent { Surface(ComparisonDisplayMode.SAME_CANVAS_FULL) }
        composeRule.waitForIdle()
        assertFullOverlay("竖屏整帧")
    }

    /** 逐路（滚动/同屏）：不变，仍完整档——同时也是「完整档断言」的对照，证明两组判据有区分力。 */
    @Test
    fun perVideoPathKeepsFullBadgeAndFpsOnSeparateLines() {
        composeRule.setContent { Surface(ComparisonDisplayMode.SPLIT) }
        composeRule.waitForIdle()
        assertFullOverlay("逐路(SPLIT)")
    }
}
