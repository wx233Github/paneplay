package com.example.videocompare.feature.compare

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.example.videocompare.playback.PlaybackTelemetry
import com.example.videocompare.playback.SourceRole
import com.example.videocompare.playback.SyncTelemetry
import com.example.videocompare.ui.theme.VideoCompareTheme
import java.lang.reflect.Proxy
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 「只开性能条 + 该路独立」时，**独立标记必须并入性能条同一行**。
 *
 * 真机报障（附截图）：「独立视频的徽章在只存在性能条的时候怎么没有并入」——
 * 截图里「独立」单独占一行、fps 胶囊在它下面。起因是 `resolve()` 只算了「要不要显示」，
 * 渲染侧依旧把徽章行与性能条当两行画；仅「视频标识开」那一档真正并进同一行。
 *
 * 判定用**真实渲染的两条文本纵向范围是否相交**，不是看有没有调用某函数——
 * 「调了但画成两行」正是这条 bug 的形态，源码扫描抓不到。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
@UnstableApi
class DetachedBadgeRowTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun fakePlayer(): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { _, method, _ ->
        when (method.returnType) {
            Boolean::class.javaPrimitiveType -> false
            Int::class.javaPrimitiveType -> 0
            Long::class.javaPrimitiveType -> 0L
            Float::class.javaPrimitiveType -> 0f
            else -> null
        }
    } as Player

    private fun video() = CompareVideo(
        id = "video-0",
        uri = Uri.parse("content://fake/v.mp4"),
        player = fakePlayer(),
        isReference = true,
        metadata = null,
        role = SourceRole.REF,
    )

    /** 与生产同一结构：markOnly 档不渲染徽章行，改由 PerformanceStrip(leadingDetached = true) 承担。 */
    private fun renderMarkOnlyTier() {
        val visibility = VideoOverlayPolicy.resolve(
            videoOverlayEnabled = false,
            performanceOverlayEnabled = true,
            detached = true,
            controlsVisible = false,
        )
        assertTrue("前提：该档必须判定为显示徽章（markOnly）", visibility.showBadge && visibility.markOnly)
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.width(390.dp).fillMaxSize().background(Color(0xFF202020))) {
                    Column(Modifier.align(androidx.compose.ui.Alignment.TopStart)) {
                        if (visibility.badgeRowRendered) {
                            VideoMetadataOverlay(
                                video = video(),
                                onRoleChange = { _, _ -> },
                                interactive = false,
                                detached = true,
                                hideDetails = true,
                                markOnly = true,
                            )
                        }
                        PerformanceStrip(
                            performance = null,
                            telemetry = PlaybackTelemetry(),
                            sync = SyncTelemetry(),
                            sourceFrameRate = 30f,
                            isReady = true,
                            isPlaying = true,
                            leadingDetached = visibility.markOnly,
                            modifier = Modifier.then(
                                if (visibility.badgeRowRendered) {
                                    Modifier.offset(y = PerformanceStripOverlapOffset)
                                } else {
                                    Modifier
                                },
                            ),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun detachedMarkSharesRowWithPerformanceStrip() {
        renderMarkOnlyTier()
        val detached = composeRule.onNodeWithText("独立").fetchSemanticsNode().boundsInRoot
        val fps = composeRule.onNode(androidx.compose.ui.test.hasText("fps", substring = true)).fetchSemanticsNode().boundsInRoot
        // 判据用「纵向中心距」而不是「是否相交」：性能条带 PerformanceStripOverlapOffset
        // 上提量，两行状态下也会相交几个 dp（那正是设计里的贴合量），相交判据分不出两行。
        // 同一行时中心距 ≈ 0；上下两行时中心距 ≈ 一整行高（约 20dp+）。
        val centerDelta = kotlin.math.abs(
            (detached.top + detached.bottom) / 2f - (fps.top + fps.bottom) / 2f,
        )
        assertTrue(
            "「独立」($detached) 与 fps 胶囊 ($fps) 纵向中心距 ${centerDelta}px——同一行应 ≈0，" +
                "一整行高即为真机报障的「独立单独一行」形态",
            centerDelta < 6f,
        )
    }
}

