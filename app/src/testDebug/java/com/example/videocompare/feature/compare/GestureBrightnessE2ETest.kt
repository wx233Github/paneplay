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
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.down
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.geometry.Offset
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
 * 亮度手势**端到端**门：走真实 `VideoPane`，用左半屏竖滑，断言 `onBrightnessChange` 被调用。
 *
 * 为什么需要它：`BrightnessWiringTest` 只做源码字符串扫描，能证明「参数传了」，
 * 证不了「手势真的会调到它」。两者缺一，漏接就不会被抓到。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
@UnstableApi
class GestureBrightnessE2ETest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun fakePlayer(): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { _, method, _ ->
        // PlayerView.setPlayer 会 checkArgument(player.getApplicationLooper() == Looper.myLooper())
        if (method.name == "getApplicationLooper") return@newProxyInstance android.os.Looper.getMainLooper()
        if (method.name == "getCurrentPosition" || method.name == "getDuration") return@newProxyInstance 0L
        if (method.name == "isPlaying" || method.name == "isLoading") return@newProxyInstance false
        when (method.returnType) {
            Boolean::class.javaPrimitiveType -> false
            Int::class.javaPrimitiveType -> 0
            Long::class.javaPrimitiveType -> 0L
            Float::class.javaPrimitiveType -> 0f
            else -> null
        }
    } as Player

    @Test
    fun rightHalfSwipeChangesVolume() {
        val seen = mutableListOf<Int>()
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
                Box(Modifier.width(390.dp).height(220.dp).background(Color.Black)) {
                    VideoPane(
                        video = video,
                        modifier = Modifier.fillMaxSize(),
                        onReferenceSourceChange = {},
                        onRoleChange = { _, _ -> },
                        offsetMs = 0L,
                        onOffsetChange = { _, _ -> },
                        isPlaying = false,
                        isSeeking = false,
                        isGrid = false,
                        onReplaceSource = {},
                        controls = PerVideoControls(onSourceVolumeChange = { _, v -> seen += v }),
                        gestures = GestureSettings(brightnessEnabled = true, pinchZoomEnabled = true),
                        isVideoOverlayEnabled = false,
                        roiRect = null,
                        onRoiChange = {},
                        isRoiMode = false,
                    
                        inspectionOverlayOpacity = 50L,
                        inspectionBlinkIntervalMs = 500L,
                        resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT,)
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().performTouchInput {
            down(Offset(width * 0.75f, height * 0.8f))
            repeat(20) { moveBy(Offset(0f, -height * 0.03f)) }
            up()
        }
        composeRule.waitForIdle()
        assertTrue("对照组：右半屏竖滑应触发 onSourceVolumeChange，实际 seen=$seen", seen.isNotEmpty())
    }

    @Test
    fun leftHalfSwipeChangesBrightnessThroughRealVideoPane() {
        val seen = mutableListOf<Float>()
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
                Box(Modifier.width(390.dp).height(220.dp).background(Color.Black)) {
                    VideoPane(
                        video = video,
                        modifier = Modifier.fillMaxSize(),
                        onReferenceSourceChange = {},
                        onRoleChange = { _, _ -> },
                        offsetMs = 0L,
                        onOffsetChange = { _, _ -> },
                        isPlaying = false,
                        isSeeking = false,
                        isGrid = false,
                        onReplaceSource = {},
                        controls = PerVideoControls(
                            onBrightnessChange = { seen += it },
                            brightness = 1f,
                        ),
                        gestures = GestureSettings(brightnessEnabled = true, pinchZoomEnabled = true),
                        isVideoOverlayEnabled = false,
                        roiRect = null,
                        onRoiChange = {},
                        isRoiMode = false,
                    
                        inspectionOverlayOpacity = 50L,
                        inspectionBlinkIntervalMs = 500L,
                        resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT,)
                }
            }
        }
        composeRule.waitForIdle()
        // 左半屏（x 取宽度的 1/4 处）从下往上滑：手写 down/moveBy/up，
        // 保证产生足够多的 move 事件（swipeUp 在 Robolectric 下只给少数几步，
        // 过不了 touchSlop 级的方向判定）
        composeRule.onRoot().performTouchInput {
            down(Offset(width * 0.25f, height * 0.8f))
            repeat(20) { moveBy(Offset(0f, -height * 0.03f)) }
            up()
        }
        composeRule.waitForIdle()
        assertTrue("左半屏竖滑必须触发 onBrightnessChange，实际 seen=$seen", seen.isNotEmpty())
    }
}
