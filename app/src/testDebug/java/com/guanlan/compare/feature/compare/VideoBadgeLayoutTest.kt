package com.guanlan.compare.feature.compare

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.guanlan.compare.media.VideoMetadata
import com.guanlan.compare.playback.PlaybackTelemetry
import com.guanlan.compare.playback.SourceRole
import com.guanlan.compare.playback.SyncTelemetry
import com.guanlan.compare.ui.theme.VideoCompareTheme
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import java.io.File
import java.io.FileOutputStream
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 视频标识条的**几何**回归门（无需真机）：
 *
 * 1) 标识关 + 独立路 → 只剩「● · 独立」；
 * 2) 标识开 + 独立路 → 「● · 参数 · 独立」并入同一行（曾做成第二枚徽章 → 用户报「两个条间距大」）；
 * 3) 标识条与性能条的视觉间隙必须 ≈ 4dp——两者各自带 padding，上提量没跟上的话间隙会松到 9dp。
 *
 * 第 3 条是量真实像素的硬门：`PerformanceStripOverlapOffset` 或任一条的 padding 改动都会让它跳出窗口。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
@UnstableApi
class VideoBadgeLayoutTest {
    @get:Rule
    val composeRule = createComposeRule()

    /** 徽章只读角色/元数据，不碰 player，用代理挡掉真实播放器。 */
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
        uri = Uri.parse("content://fake/video-0.mp4"),
        player = fakePlayer(),
        isReference = true,
        metadata = VideoMetadata(
            width = 1920,
            height = 1080,
            mimeType = "video/avc",
            codecString = "avc1.640028",
            frameRate = 30f,
            displayName = "sample-0.mp4",
            bitrateBps = 8_000_000L,
        ),
        role = SourceRole.REF,
    )

    private fun renderBadge(detached: Boolean, hideDetails: Boolean, path: String): Bitmap {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.width(390.dp).fillMaxSize().background(Color(0xFF202020))) {
                    VideoMetadataOverlay(
                        video = video(),
                        onRoleChange = { _, _ -> },
                        interactive = false,
                        detached = detached,
                        hideDetails = hideDetails,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        return captureRoot().also { it.writeSample(path) }
    }

    /** 与 CompareScreen 同构：标识条下紧跟性能条，上提量走产品代码的同一常量。 */
    private fun renderBadgeAboveStrip(path: String): Bitmap {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.width(390.dp).fillMaxSize().background(Color(0xFF202020))) {
                    Column(Modifier.align(Alignment.TopStart)) {
                        VideoMetadataOverlay(
                            video = video(),
                            onRoleChange = { _, _ -> },
                            interactive = false,
                            detached = true,
                        )
                        PerformanceStrip(
                            performance = null,
                            telemetry = PlaybackTelemetry(),
                            sync = SyncTelemetry(),
                            sourceFrameRate = 30f,
                            isReady = true,
                            isPlaying = true,
                            // 与生产一致：只补垂直上提，水平内缩由 PerformanceStrip 自管
                            modifier = Modifier.offset(y = PerformanceStripOverlapOffset),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        return captureRoot().also { it.writeSample(path) }
    }

    /**
     * 左侧对齐门：标识条与性能条**左边缘必须齐平**（真机报障「视频标识条和性能条左侧没有对齐」）。
     *
     * 由来：标识条内容起点 = 自身外层 `padding(start = 10.dp)`；性能条内容起点 = 自身内层
     * `padding(horizontal = 8.dp)` + 外层补的 `padding(start = 10.dp)`（无徽章时）——
     * 两条各算各的，于是「徽章在时错 2dp、徽章不在时错 8dp」。
     */
    /** 只开性能条 + 独立时：「独立」与 fps 必须在同一行（并入判定见 DetachedBadgeRowTest）。 */
    @Test
    fun detachedMarkInlineWithStrip() {
        val path = "build/roborazzi/badge-detached-inline.png"
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.width(390.dp).fillMaxSize().background(Color(0xFF202020))) {
                    Column(Modifier.align(androidx.compose.ui.Alignment.TopStart)) {
                        PerformanceStrip(
                            performance = null,
                            telemetry = PlaybackTelemetry(),
                            sync = SyncTelemetry(),
                            sourceFrameRate = 30f,
                            isReady = true,
                            isPlaying = true,
                            trailingDetached = true,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        captureRoot().writeSample(path)
    }

    @Test
    fun leftEdgesAlign() {
        val image = renderBadgeAboveStrip("build/roborazzi/badge-left-align.png")
        val background = image.getPixel(2, image.height - 2)
        // 取两段（标识条 / 性能条）各自最左侧的非背景像素列
        fun leftEdgeOf(y: Int): Int {
            for (x in 0 until image.width) if (image.getPixel(x, y) != background) return x
            return -1
        }
        val runs = mutableListOf<IntRange>()
        var start = -1
        val probeX = (16 * density()).toInt()
        for (y in 0 until image.height) {
            val filled = image.getPixel(probeX, y) != background
            if (filled && start < 0) start = y
            if (!filled && start >= 0) {
                runs += start until y
                start = -1
                if (runs.size == 2) break
            }
        }
        assertEquals("应有标识条与性能条两段，实际 ${runs.size} 段", 2, runs.size)
        val badgeLeft = leftEdgeOf(runs[0].first + (runs[0].last - runs[0].first) / 2)
        val stripLeft = leftEdgeOf(runs[1].first + (runs[1].last - runs[1].first) / 2)
        val deltaDp = kotlin.math.abs(badgeLeft - stripLeft) / density()
        assertTrue("标识条左边缘 ${badgeLeft}px 与性能条 ${stripLeft}px 相差 ${deltaDp}dp（应 <1dp）", deltaDp < 1f)
    }

    private fun density() = composeRule.density.density

    /**
     * 进程内取像素。
     *
     * ⚠ **不要**改成 `captureRoboImage` 落盘再 `BitmapFactory.decodeFile` 读回来：Recording 关掉时
     * `captureRoboImage` 是空操作，门会读到上一轮留下的旧 png —— 平时"绿"、删掉 `app/build/roborazzi`
     * 就 NPE，而两次都不是在判当前布局（AGENTS.md §6 有明文禁令）。
     */
    private fun captureRoot(): Bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()

    /** 样张只给人看；写盘与判据无关（判据吃的是进程内那张 bitmap）。 */
    private fun Bitmap.writeSample(path: String) {
        val file = File(path)
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun badgeWithMetadataAndDetached() {
        renderBadge(detached = true, hideDetails = false, path = "build/roborazzi/badge-metadata-detached.png")
    }

    @Test
    fun badgeDetachedOnly() {
        renderBadge(detached = true, hideDetails = true, path = "build/roborazzi/badge-detached-only.png")
    }

    @Test
    fun badgeWithMetadataOnly() {
        renderBadge(detached = false, hideDetails = false, path = "build/roborazzi/badge-metadata-only.png")
    }

    @Test
    fun badgeAbovePerformanceStrip() {
        renderBadgeAboveStrip("build/roborazzi/badge-above-performance.png")
    }

    @Test
    fun stripGapStaysTight() {
        val image = renderBadgeAboveStrip("build/roborazzi/badge-gap-measure.png")
        val density = composeRule.density.density
        val x = (16 * density).toInt()
        val background = image.getPixel(2, image.height - 2)
        // 沿该列收集「非背景」的纵向区段：依次应是标识条、fps 胶囊
        val runs = mutableListOf<IntRange>()
        var start = -1
        for (y in 0 until image.height) {
            val filled = image.getPixel(x, y) != background
            if (filled && start < 0) start = y
            if (!filled && start >= 0) {
                runs += start until y
                start = -1
                if (runs.size == 2) break
            }
        }
        assertEquals("应有标识条与性能条两段，实际 ${runs.size} 段", 2, runs.size)
        val gapDp = (runs[1].first - runs[0].last - 1) / density
        assertTrue("标识条与性能条间距 $gapDp dp 超出 2~6dp 窗口（目标 4dp）", gapDp in 2f..6f)
    }
}
