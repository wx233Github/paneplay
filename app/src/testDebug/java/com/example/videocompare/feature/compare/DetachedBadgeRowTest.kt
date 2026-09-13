package com.example.videocompare.feature.compare

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.example.videocompare.playback.GestureSettings
import com.example.videocompare.playback.SourceRole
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
 * 渲染侧依旧把徽章行与性能条当两行画。
 *
 * **装置走真实 `VideoPane`**，不复制生产布局——本项目已三次栽在
 * 「测试里重写一份布局、测的不是真代码」上，所以这里只喂参数、不搭结构。
 *
 * 判据用**纵向中心距**而非「是否相交」：性能条带 `PerformanceStripOverlapOffset` 上提量，
 * 两行状态下也会相交几个 dp（那正是设计里的贴合量），相交判据分不出两行。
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
        if (method.name == "getApplicationLooper") return@newProxyInstance android.os.Looper.getMainLooper()
        // 真实 VideoSize（不可为 null，否则 VideoMetadataOverlay 里 videoSize.height 会 NPE）
        if (method.name == "getVideoSize") return@newProxyInstance androidx.media3.common.VideoSize.UNKNOWN
        when (method.returnType) {
            Boolean::class.javaPrimitiveType -> false
            Int::class.javaPrimitiveType -> 0
            Long::class.javaPrimitiveType -> 0L
            Float::class.javaPrimitiveType -> 0f
            else -> null
        }
    } as Player

    /** 只开性能条 + 视频标识关 + 该路独立 + 控件不可见 → resolve() 的 markOnly 档。 */
    private fun renderRealVideoPane() {
        val visibility = VideoOverlayPolicy.resolve(
            videoOverlayEnabled = false,
            performanceOverlayEnabled = true,
            detached = true,
            controlsVisible = false,
        )
        assertTrue(
            "前提：该档必须判定为显示徽章（markOnly），实际 $visibility",
            visibility.showBadge && visibility.markOnly,
        )
        val video = CompareVideo(
            id = "video-0",
            uri = Uri.parse("content://fake/v.mp4"),
            player = fakePlayer(),
            isReference = true,
            metadata = null,
            role = SourceRole.REF,
        )
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.width(390.dp).height(220.dp).background(Color(0xFF202020))) {
                    VideoPane(
                        video = video,
                        modifier = Modifier.fillMaxSize(),
                        onReferenceSourceChange = {},
                        onRoleChange = { _, _ -> },
                        offsetMs = 0L,
                        onOffsetChange = { _, _ -> },
                        isPlaying = true,
                        isSeeking = false,
                        isGrid = false,
                        onReplaceSource = {},
                        // 该路独立由此判定（生产同一出口）
                        controls = PerVideoControls(isSourceDetached = { it == "video-0" }),
                        gestures = GestureSettings(),
                        isVideoOverlayEnabled = false,
                        roiRect = null,
                        onRoiChange = {},
                        isRoiMode = false,
                        performanceOverlayEnabled = true,
                        isReady = true,
                    
                        inspectionOverlayOpacity = 50L,
                        inspectionBlinkIntervalMs = 500L,
                        resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT,)
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun detachedMarkSharesRowWithPerformanceStrip() {
        renderRealVideoPane()
        val detached = composeRule.onNodeWithText("独立").fetchSemanticsNode().boundsInRoot
        val fps = composeRule.onNodeWithText("fps", substring = true).fetchSemanticsNode().boundsInRoot
        val centerDelta = kotlin.math.abs(
            (detached.top + detached.bottom) / 2f - (fps.top + fps.bottom) / 2f,
        )
        assertTrue(
            "「独立」($detached) 与 fps 胶囊 ($fps) 纵向中心距 ${centerDelta}px——同一行应 ≈0，" +
                "一整行高即为真机报障的「独立单独占一行」形态",
            centerDelta < 6f,
        )
        // 末位：用户拍板独立徽章落在性能条**最后一个**（改前在首枚，会占掉 fps 的位置）
        assertTrue(
            "「独立」必须在性能条末位（右侧），实际 detached.left=${detached.left} fps.left=${fps.left}",
            detached.left > fps.left,
        )
    }
}
