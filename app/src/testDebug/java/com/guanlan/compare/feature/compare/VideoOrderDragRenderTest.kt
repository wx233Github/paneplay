package com.guanlan.compare.feature.compare

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.guanlan.compare.media.VideoMetadata
import com.guanlan.compare.playback.SourceRole
import com.guanlan.compare.playback.StepMode
import com.guanlan.compare.session.VideoDisplayOrder
import com.guanlan.compare.ui.theme.VideoCompareTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.lang.reflect.Proxy

/**
 * 门：**「视频排序」拖动行的浮起背景必须是圆角**（不是直角矩形）。
 *
 * 为什么单开文件：需要 `decorView.draw(Canvas)` 在**进程内**取像素，只有
 * `createAndroidComposeRule<ComponentActivity>` 能拿到 activity；而同目录的
 * `ControlPanelLayoutTest` 用的是 `createComposeRule`（17 个既有用例都在它上面）。
 *
 * 判据（能区分两态）：在拖动行上逐行量高亮块宽度，**顶行与底行必须明显窄于中行**
 * ——这是圆角的必要条件。直角矩形每行等宽 → 断言必红（反向实验已证实：去掉 `clip` 后门变红）。
 *
 * 🚫 不用「有没有高亮色」当判据：直角矩形同样有高亮色，反向实验不会变红 = 弱门。
 * 🚫 不走 `captureRoboImage` 再读文件：常规轮 Recording 关闭时它是空操作，
 *    门会拿旧 png 断言、**永远不红**（`PaletteDotRowTest` 已记录该坑）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
@UnstableApi
class VideoOrderDragRenderTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun fakePlayer(): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { proxy, method, args ->
        when (method.name) {
            "equals" -> proxy === args?.getOrNull(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "FakePlayer"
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

    private fun videos(count: Int): List<CompareVideo> = List(count) { index ->
        CompareVideo(
            id = "video-$index",
            uri = Uri.parse("content://fake/video-$index.mp4"),
            player = fakePlayer(),
            isReference = index == 0,
            metadata = VideoMetadata(
                width = 1920, height = 1080, mimeType = "video/avc", displayName = "s-$index.mp4",
            ),
            role = if (index == 0) SourceRole.REF else SourceRole.UPSCALE,
        )
    }

    private fun renderBitmap(): Bitmap {
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    @Test
    fun draggingRowBackgroundIsRounded() {
        val order = mutableStateOf(listOf(0, 1, 2, 3))
        val all = videos(4)
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    ControlDrawerPanel(
                        onRoleChange = { _, _ -> },
                        videos = order.value.map { all[it] },
                        onMoveVideo = { from, to -> order.value = VideoDisplayOrder.move(order.value, from, to) },
                        stepMs = 5_000L,
                        stepMode = StepMode.TIME,
                        stepFrames = 1,
                        referenceFrameRate = 30f,
                        playbackSpeed = 1f,
                        onPlaybackSpeedChange = {},
                        holdSpeed = 2f,
                        onHoldSpeedChange = {},
                        onStepModeChange = {},
                        displayMode = ComparisonDisplayMode.SPLIT,
                        resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT,
                        onResizeModeChange = {},
                        onDisplayModeChange = {},
                        offsetsMs = emptyMap(),
                        loopDraftStartMs = 0L,
                        loopDraftEndMs = 0L,
                        loopRanges = emptyList(),
                        activeLoopIndex = -1,
                        onStartLoopRecording = {},
                        onToggleLoop = {},
                        onDeleteLoop = {},
                        onClearLoop = {},
                        pendingLoopClearCount = 0,
                        onUndoLoopClear = {},
                        sourceCount = 4,
                        panelMessage = null,
                        panelMessageAction = null,
                        onPanelMessageAction = {},
                        onStepChange = {},
                        onStepFramesChange = {},
                        onOffsetChange = { _, _ -> },
                        isVideoOverlayEnabled = true,
                        onVideoOverlayEnabledChange = {},
                        performanceOverlayEnabled = false,
                        onPerformanceOverlayEnabledChange = {},
                        isFrameOperationRunning = false,
                        activeOperationMessage = null,
                        modifier = Modifier.fillMaxSize(),
                        onClose = {},
                    )
                }
            }
        }
        // 折叠默认展开的「时间对齐」，避免同名文案干扰取行
        composeRule.onNodeWithText("时间对齐").performClick()
        composeRule.onNodeWithText("视频列表").performClick()
        composeRule.waitForIdle()

        val row = composeRule.onAllNodesWithContentDescription("长按拖动排序")[0]
            .fetchSemanticsNode().boundsInRoot

        composeRule.mainClock.autoAdvance = false
        composeRule.onRoot().performTouchInput {
            down(Offset(row.center.x, row.center.y))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 50)
            moveBy(Offset(0f, row.height * 1.2f))
        }
        composeRule.mainClock.advanceTimeBy(120L)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()

        val bitmap = renderBitmap()

        // ⚠ 必须按**拖动高亮色**匹配，不能按「不等于卡片底色」——面板外还有更浅的窗口底色，
        // 那样每行都会量到全宽（实测 top/mid/bottom 恒 780，门形状失效）。
        // 高亮 = surfaceContainerHighest 压在半透明卡片上；用取样得到的实色并给容差。
        val highlight = Color.rgb(230, 224, 233)
        fun near(p: Int, ref: Int, tol: Int): Boolean =
            kotlin.math.abs(Color.red(p) - Color.red(ref)) <= tol &&
                kotlin.math.abs(Color.green(p) - Color.green(ref)) <= tol &&
                kotlin.math.abs(Color.blue(p) - Color.blue(ref)) <= tol

        /** 该行上拖动高亮块的宽度。 */
        fun highlightWidth(y: Int): Int {
            var lo = -1
            var hi = -1
            for (x in 0 until bitmap.width) {
                if (near(bitmap.getPixel(x, y), highlight, 6)) {
                    if (lo < 0) lo = x
                    hi = x
                }
            }
            return if (lo < 0) 0 else hi - lo + 1
        }

        // ⚠ 不能按宽度阈值过滤 band：圆角**收边的窄行本身宽度就小**，会被滤掉，
        // 于是 bottom 落到直线段上、与 mid 等宽 → 门静默失效（实测 top=650/mid=687/bottom=725
        // 里 bottom 宽度等于 mid）。
        // 正确做法：高亮像素的 y 范围**就是**拖动行的 bbox（圆角外是卡片底色，不算高亮）。
        val centerY = row.center.y.toInt()
        val candidates = (centerY - row.height.toInt()..centerY + row.height.toInt() * 2)
            .filter { it in 0 until bitmap.height && highlightWidth(it) > 0 }
        assertTrue("装置前提：应能找到拖动行的高亮像素（center=$centerY）", candidates.size >= 20)

        // 取连续段（避免把其它位置的高亮像素并进来）
        var segStart = candidates.first()
        var segEnd = candidates.first()
        var bestStart = segStart
        var bestEnd = segEnd
        candidates.zipWithNext().forEach { (a, b) ->
            if (b == a + 1) {
                segEnd = b
            } else {
                if (segEnd - segStart > bestEnd - bestStart) { bestStart = segStart; bestEnd = segEnd }
                segStart = b; segEnd = b
            }
        }
        if (segEnd - segStart > bestEnd - bestStart) { bestStart = segStart; bestEnd = segEnd }

        val top = bestStart
        val bottom = bestEnd
        val mid = (top + bottom) / 2
        // 顶部第 1 行可能只有抗锯齿的最外侧像素（宽度极小），取第 2 行更稳
        val topW = highlightWidth(top + 1)
        val midW = highlightWidth(mid)
        // 底部同理：最后一行是抗锯齿过渡，取倒数第 2 行
        val bottomW = highlightWidth(bottom - 1)
        println("ROUND_DIAG top=$top mid=$mid bottom=$bottom h=${bottom - top + 1} w=$topW/$midW/$bottomW")

        // ① 顶部收边：拖动行顶部必须比中部窄（圆角）
        assertTrue(
            "拖动行顶部必须比中部窄（圆角收边）：top=$topW mid=$midW bottom=$bottomW " +
                "（等宽即直角矩形，圆角失效）",
            topW < midW - 2,
        )
        // ② 底部收边：用「随 y 递增宽度首次达到满宽的位置」判定——
        //    圆角行必然在顶部若干行内由窄变宽；直角矩形第 1 行就是满宽。
        val widest = (top..bottom).maxOf { highlightWidth(it) }
        val firstFull = (top..bottom).first { highlightWidth(it) >= widest - 2 }
        println("ROUND_DIAG firstFullRowOffset=${firstFull - top} widest=$widest")
        assertTrue(
            "圆角必须有一个渐宽过程：第 ${firstFull - top} 行才达到满宽（0 即直角矩形）",
            firstFull - top >= 2,
        )
    }
}
