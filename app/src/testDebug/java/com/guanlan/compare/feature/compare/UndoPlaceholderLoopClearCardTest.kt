package com.guanlan.compare.feature.compare

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.guanlan.compare.media.VideoMetadata
import com.guanlan.compare.playback.SourceRole
import com.guanlan.compare.playback.StepMode
import com.guanlan.compare.session.LoopRange
import com.guanlan.compare.ui.theme.VideoCompareTheme
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 整卡占位条（批量清除循环预设）的**行为门**：装真 `ControlDrawerPanel`，量用户能看到 / 能点的东西。
 *
 * 为什么不能只靠源码门（`UndoTipMotionWiringTest.loopClearCardStagesThenCommitsAndReplacesTheList`）：
 * 源码扫描只证明「`pendingLoopClearCount` 传给了占位文案」，证不了装进面板之后：
 *  ① N 到底取自**宿主快照**还是 `loopRanges` 现算——本门刻意让两者不等（快照 3、列表 2）：
 *     文案必须是「已清除 3 个循环预设」，取 `loopRanges.size` 会印成 2；
 *  ② 窗口内列表区真的被矮条**替代**（2 条循环行与「清除全部预设并退出循环」那一行都不在树上，
 *     于是窗口内无法再次触发清空）；
 *  ③ 矮条体高读数 = 32dp（槽位 48dp 是另一回事：条体居中在槽位里）——量**像素**，不是读源码常量；
 *  ④ 「撤销」真的接回宿主。
 *
 * 对照组（`notPendingKeepsTheListAndTheClearRow`）：无暂存时循环行与清空行都在，且点清空行的键
 * 真的回调宿主——否则上一条的「都不在树上」可能只是装置把整块区域漏渲染了。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
@UnstableApi
class UndoPlaceholderLoopClearCardTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val clearClicks = AtomicInteger()
    private val undoClicks = AtomicInteger()

    /** 矮条填色（渲染时从主题取）：容器填色 + 进度线两态色。 */
    private var containerArgb = 0
    private var progressArgb = 0

    /** 假播放器：只要 `getApplicationLooper()` 回主 Looper（否则 `PlayerView.setPlayer` 抛异常）。 */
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

    /** 快照条数刻意与列表条数**不同**（3 vs 2）：文案取错来源时本门必红。 */
    private companion object {
        const val SnapshotCount = 3
    }

    /** 宿主收到的暂存条数（`pendingLoopClearCount` 的原样）：撤销 = 丢快照后重新喂 0。 */
    private var pendingClearState by mutableStateOf(0)

    private fun showPanel(pendingClearCount: Int) {
        pendingClearState = pendingClearCount
        val list = videos(3)
        composeRule.setContent {
            VideoCompareTheme {
                containerArgb = MaterialTheme.colorScheme.primaryContainer.toArgb()
                progressArgb = MaterialTheme.colorScheme.primary.toArgb()
                Box(Modifier.fillMaxSize()) {
                    ControlDrawerPanel(
                        onRoleChange = { _, _ -> },
                        videos = list,
                        orderListVideos = list,
                        onMoveVideo = { _, _ -> },
                        canHideVideo = true,
                        canDeleteVideo = true,
                        onToggleHidden = {},
                        onDeleteVideo = {},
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
                        // 窗口内数据原样未动：列表里**仍是**这两条（宿主到点才清空）
                        loopRanges = listOf(LoopRange(1_000L, 9_000L), LoopRange(20_000L, 30_000L)),
                        activeLoopIndex = 0,
                        onStartLoopRecording = {},
                        onToggleLoop = {},
                        onDeleteLoop = {},
                        onClearLoop = { clearClicks.incrementAndGet() },
                        pendingLoopClearCount = pendingClearState,
                        onUndoLoopClear = { undoClicks.incrementAndGet() },
                        sourceCount = 3,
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
        composeRule.waitForIdle()
    }

    private fun countWithText(text: String): Int =
        composeRule.onAllNodesWithText(text).fetchSemanticsNodes().size

    private fun countWithDescription(description: String): Int =
        composeRule.onAllNodesWithContentDescription(description).fetchSemanticsNodes().size

    private fun renderRoot(): Bitmap {
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    /** 轨道底色 = `primary` 25% 叠在 `primaryContainer` 上（同 `UndoPlaceholderClipTest`）。 */
    private fun blendOver(fg: Int, bg: Int, alpha: Float): Int {
        fun channel(shift: Int): Int {
            val f = (fg shr shift) and 0xFF
            val b = (bg shr shift) and 0xFF
            return (f * alpha + b * (1f - alpha)).roundToInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    private fun channelDistance(a: Int, b: Int): Int {
        fun diff(shift: Int): Int = abs(((a shr shift) and 0xFF) - ((b shr shift) and 0xFF))
        return maxOf(diff(16), diff(8), diff(0))
    }

    /**
     * 量矮条体的**像素高度**：在文案右侧那一列（避开字形，仍在条体填色里）从槽位中线向上向下
     * 扫连续的「条体填色」像素。
     *
     * 条体填色三态都算：`primaryContainer` 底、轨道底（`primary` 25% 叠底）、进度块（`primary`）——
     * 进度线走到哪一档都不影响高度读数。
     */
    private fun barFillHeightPx(bitmap: Bitmap, x: Int, centerY: Int): Int {
        val trackArgb = blendOver(progressArgb, containerArgb, 0.25f)
        fun isFill(y: Int): Boolean {
            if (y !in 0 until bitmap.height || x !in 0 until bitmap.width) return false
            val c = bitmap.getPixel(x, y)
            return c == containerArgb ||
                channelDistance(c, trackArgb) <= 6 ||
                channelDistance(c, progressArgb) <= 6
        }
        if (!isFill(centerY)) return 0
        var top = centerY
        while (isFill(top - 1)) top--
        var bottom = centerY
        while (isFill(bottom + 1)) bottom++
        return bottom - top + 1
    }

    @Test
    fun pendingClearReplacesTheLoopListWithASingle32dpBar() {
        showPanel(pendingClearCount = SnapshotCount)

        // ① N 取自宿主快照（3），不是 loopRanges 的条数（2）
        assertEquals(
            "整卡矮条文案必须是「已清除 ${SnapshotCount} 个循环预设」——N 取自宿主快照。" +
                "列表里此刻只有 2 条，所以印成「2 个」就说明 N 是拿 loopRanges 现算的",
            1,
            countWithText("已清除 $SnapshotCount 个循环预设"),
        )
        // ② 窗口内列表区被替代：2 条循环行 + 清空行都不在树上（于是不可能再次触发清空）
        assertEquals("窗口内循环行必须整块让位给矮条", 0, countWithDescription("删除该预设"))
        assertEquals(
            "窗口内不得留下「清除全部预设并退出循环」那一行：留着就能在窗口里再点一次",
            0,
            countWithText("清除全部预设并退出循环"),
        )
        assertEquals(
            "前置：清空键不得在窗口内仍可点（本门是「替代」不是「叠加禁用」）",
            0,
            countWithDescription("清除全部预设并退出循环"),
        )

        // ③ 条体高读数 = 32dp
        val textBounds = composeRule.onNodeWithText("已清除 $SnapshotCount 个循环预设")
            .fetchSemanticsNode().boundsInWindow
        val density = composeRule.activity.resources.displayMetrics.density
        val bitmap = renderRoot()
        // 文案右侧那一列：字形已结束（文案左对齐）、按钮背景透明，读到的是条体填色
        val x = (textBounds.right - 12f).roundToInt()
        val centerY = textBounds.center.y.roundToInt()
        val height = barFillHeightPx(bitmap, x, centerY)
        assertTrue(
            "矮条体高读数必须 = 32dp（= ${(32f * density).roundToInt()}px，@density=$density）：" +
                "实测 ${height}px（x=$x y=$centerY 文案边界=$textBounds）。" +
                "读到 48dp（= ${(48f * density).roundToInt()}px）说明量到了槽位、读到 0 说明那一列没落在条体上",
            abs(height - (32f * density).roundToInt()) <= 3,
        )

        // ④ 撤销接回宿主
        assertEquals("整卡矮条恰好一枚可点的「撤销」", 1, countWithText("撤销"))
        composeRule.onNodeWithText("撤销").performClick()
        assertEquals("点整卡「撤销」必须回调宿主（宿主据此丢快照，不清空数据）", 1, undoClicks.get())
        assertEquals("撤销不得顺手把清空也触发掉", 0, clearClicks.get())
    }

    /** 撤销：宿主丢快照（`undoLoopClear`）→ 面板收到 0 → 列表区恢复原样。 */
    @Test
    fun undoRestoresTheListArea() {
        showPanel(pendingClearCount = SnapshotCount)
        assertEquals(
            "前置：必须先进入整卡占位",
            1,
            countWithText("已清除 $SnapshotCount 个循环预设"),
        )

        pendingClearState = 0
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()

        assertEquals(
            "撤销后整卡矮条必须消失（原行原路回放回来）",
            0,
            countWithText("已清除 $SnapshotCount 个循环预设"),
        )
        assertEquals("撤销后两条循环行必须回来（数据从未改动）", 2, countWithDescription("删除该预设"))
        assertEquals(
            "撤销后清空行必须回来（窗口结束，可以再触发）",
            1,
            countWithText("清除全部预设并退出循环"),
        )
    }

    /** 对照组：无暂存时列表与清空行照常在，且点清空键真的回调宿主。 */
    @Test
    fun notPendingKeepsTheListAndTheClearRow() {
        showPanel(pendingClearCount = 0)

        assertEquals("无暂存时整卡矮条不得存在", 0, countWithText("已清除 $SnapshotCount 个循环预设"))
        assertEquals("无暂存时两条循环行都在", 2, countWithDescription("删除该预设"))
        assertEquals(
            "无暂存时清空行必须在（本门的「替代」判据靠它做对照）",
            1,
            countWithText("清除全部预设并退出循环"),
        )

        assertEquals("无暂存时不得有「撤销」入口", 0, countWithText("撤销"))
        composeRule.onNodeWithContentDescription("清除全部预设并退出循环").performClick()
        assertEquals("点清空键必须回调宿主（宿主走 requestLoopClear 暂存，不当帧清空）", 1, clearClicks.get())
        assertEquals("点清空当帧不得触发撤销", 0, undoClicks.get())
    }
}
