package com.guanlan.compare.feature.compare

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.down
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.Density
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.guanlan.compare.analysis.FramePair
import com.guanlan.compare.media.VideoMetadata
import com.guanlan.compare.playback.SourceRole
import com.guanlan.compare.session.ObservationMarker
import com.guanlan.compare.ui.theme.VideoCompareTheme
import java.lang.reflect.Proxy
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 检查页冻结帧对比的**排列与帧盒几何门**（2026-10-01 起）。
 *
 * 锁三件事：①「并排」上下/左右两种排列真的按判定摆（AUTO 竖屏上下、横屏左右，显式选择优先）；
 * ②每一帧的显示盒必须是 16:9 本体（不留空底——改前左右排列按单帧比例给整行定高，两帧各有约 41dp 死白）；
 * ③页面只渲染目标路一格，窄屏也吃满内容宽（改前 4 路竖屏单列要滚过 4 个 16:9）。
 *
 * 判据一律取 `contentDescription`（"参考帧"/"对比帧"）节点的根坐标，不依赖像素色彩——
 * 像素色断言在主题/字阶变化下会假红。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
@UnstableApi
class InspectionPageLayoutTest {
    @get:Rule
    val composeRule = createComposeRule()

    /** 页面只读 player 的少量状态，不碰解码，用代理挡掉真实播放器 */
    private fun fakePlayer(): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { _, method, _ ->
        when {
            // PlayerView.setPlayer 会 Preconditions.checkArgument(looper != null)：
            // 代理必须回答主 Looper，否则渲染时抛 IllegalArgumentException（本项目已踩过）
            method.name == "getApplicationLooper" -> android.os.Looper.getMainLooper()
            method.returnType == Boolean::class.javaPrimitiveType -> false
            method.returnType == Int::class.javaPrimitiveType -> 0
            method.returnType == Long::class.javaPrimitiveType -> 0L
            method.returnType == Float::class.javaPrimitiveType -> 0f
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
                width = 3840,
                height = 2160,
                mimeType = "video/hevc",
                codecString = "hvc1.1.6.L150",
                frameRate = 60f,
                displayName = "sample-$index.mp4",
                bitrateBps = 40_000_000L,
            ),
            role = if (index == 0) SourceRole.REF else SourceRole.UPSCALE,
        )
    }

    /** 16:9 假帧：两张内容不同（差异图/热力图要有非零差异，否则那两条路径取不到像素） */
    private fun frame(markLeft: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.WHITE)
        canvas.drawRect(
            markLeft.toFloat(),
            60f,
            (markLeft + 200).toFloat(),
            300f,
            Paint().apply { color = android.graphics.Color.BLACK },
        )
        return bitmap
    }

    private fun pair() = FramePair(reference = frame(80), target = frame(140))

    private fun renderPage(
        orientation: PairOrientation,
        fontScale: Float = 1f,
        capturePath: String? = null,
        markers: List<ObservationMarker> = emptyList(),
        /** null = 还没提取出配对帧（配合 [isFrameOperationRunning] 区分「提取中」与「提取失败」两态） */
        inspectionPair: FramePair? = pair(),
        isFrameOperationRunning: Boolean = false,
        onAddMarkerAtPosition: (Long) -> Unit = {},
    ) {
        val allVideos = videos(4)
        val target = allVideos[1].id
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, fontScale)) {
                VideoCompareTheme {
                    Box(Modifier.fillMaxSize()) {
                        InspectionPage(
                            modifier = Modifier.fillMaxSize(),
                            videos = allVideos,
                            isSeeking = false,
                            inspectionMode = InspectionMode.SPLIT,
                            onInspectionModeChange = {},
                            pairOrientation = orientation,
                            onPairOrientationChange = {},
                            blinkIntervalMs = 500L,
                            onBlinkIntervalChange = {},
                            overlayOpacity = 50L,
                            inspectionPair = inspectionPair,
                            isVideoOverlayEnabled = false,
                            performanceOverlayEnabled = false,
                            performanceStates = emptyMap(),
                            readyStates = mapOf(target to true),
                            playbackTelemetry = emptyMap(),
                            syncTelemetry = emptyMap(),
                            blockedStates = emptyMap(),
                            offsetsMs = emptyMap(),
                            onReferenceSourceChange = {},
                            onRoleChange = { _, _ -> },
                            onOffsetChange = { _, _ -> },
                            analysisTargetSource = target,
                            onAnalysisTargetChange = {},
                            onOverlayOpacityChange = {},
                            inspectionPositionMs = 872_738L,
                            isFrameOperationRunning = isFrameOperationRunning,
                            markers = markers,
                            onAddMarkerAtPosition = onAddMarkerAtPosition,
                            onDeleteMarker = {},
                            onUpdateMarkerNote = { _, _ -> },
                            onSeekMarker = {},
                            onSaveObservation = {},
                        )
                    }
                }
            }
        }
        capturePath?.let { composeRule.onRoot().captureRoboImage(it) }
    }

    private fun frameBounds(description: String) =
        composeRule.onAllNodesWithContentDescription(description)[0].fetchSemanticsNode().boundsInRoot

    /** 每一帧都必须按 16:9 本体显示（改前左右排列两帧各有约 41dp 空底）。 */
    private fun assertFramesKeepTheirOwnAspect() {
        listOf("参考帧", "对比帧").forEach { description ->
            val bounds = frameBounds(description)
            assertEquals(
                "$description 的显示盒必须是 16:9（不留空底）",
                bounds.width * 9f / 16f,
                bounds.height,
                2f,
            )
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun portraitAutoStacksFramesWithoutLetterbox() {
        renderPage(PairOrientation.AUTO, capturePath = "build/roborazzi/inspection-auto-portrait.png")
        val reference = frameBounds("参考帧")
        val target = frameBounds("对比帧")
        assertTrue("竖屏 AUTO 必须上下排列（对比帧在参考帧下方）", target.top >= reference.bottom - 1f)
        assertTrue("上下排列两帧同宽（各占满内容宽）", abs(reference.width - target.width) < 2f)
        assertFramesKeepTheirOwnAspect()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun explicitSideBySideKeepsFramesOnOneRow() {
        renderPage(PairOrientation.SIDE_BY_SIDE, capturePath = "build/roborazzi/inspection-side-by-side.png")
        val reference = frameBounds("参考帧")
        val target = frameBounds("对比帧")
        assertTrue("显式左右排列：对比帧在参考帧右侧", target.left >= reference.right - 1f)
        assertTrue("左右排列时两帧纵向位置一致", abs(reference.top - target.top) < 2f)
        assertFramesKeepTheirOwnAspect()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w844dp-h390dp-xhdpi")
    fun landscapeAutoUsesSideBySide() {
        renderPage(PairOrientation.AUTO, capturePath = "build/roborazzi/inspection-auto-landscape.png")
        val reference = frameBounds("参考帧")
        val target = frameBounds("对比帧")
        assertTrue("横屏 AUTO 必须左右排列（上下两帧各只剩很窄一条）", target.left >= reference.right - 1f)
        assertFramesKeepTheirOwnAspect()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h1600dp-xhdpi")
    fun narrow320StacksFramesAtFullContentWidth() {
        renderPage(PairOrientation.AUTO, capturePath = "build/roborazzi/inspection-320dp.png")
        val reference = frameBounds("参考帧")
        val target = frameBounds("对比帧")
        assertTrue("320dp 竖屏也走上下排列", target.top >= reference.bottom - 1f)
        // 320dp 屏 - 页面 12dp×2 - 预览块 12dp×2 = 272dp = 544px（xhdpi）。
        // 改前 4 路竖屏单列时每帧只有约 136dp 宽（272px），本断言能把那种形态判红。
        assertTrue("窄屏单格必须吃满内容宽（实际 ${reference.width}px）", reference.width > 500f)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun fontScale200KeepsArrangementRowPresent() {
        renderPage(PairOrientation.AUTO, fontScale = 2f, capturePath = "build/roborazzi/inspection-font200.png")
        assertTrue("200% 字阶下「排列」行仍要在（并排模式的可选项）", composeRule.onAllNodesWithText("排列").fetchSemanticsNodes().isNotEmpty())
        assertTrue("200% 字阶下三个方向选项仍要在", composeRule.onAllNodesWithText("自动").fetchSemanticsNodes().isNotEmpty())
    }

    /**
     * 门：检查页「观察标记」区——按钮必须真的把**冻结位置毫秒**交给回调，标记行必须显示到毫秒。
     *
     * 反向验证（用 `cp` 备份还原，实测两态都红）：把 `onClick` 改成空实现 → 回调计数断言红；
     * 改传 `0L` → 位置断言红；标记行改回 `formatInspectionTime`（mm:ss）→「14:32.738」找不到而红。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun addMarkerButtonPassesFrozenPositionAndRowsShowMilliseconds() {
        var receivedMs: Long? = null
        renderPage(
            PairOrientation.AUTO,
            markers = listOf(ObservationMarker(872_738L, "标记")),
            onAddMarkerAtPosition = { receivedMs = it },
        )

        composeRule.onNodeWithText("在此帧添加标记").performScrollTo().performClick()

        assertEquals("按钮必须把冻结位置毫秒交给回调", 872_738L, receivedMs)
        assertTrue(
            "标记行时间必须与冻结条同格式（mm:ss.SSS）",
            composeRule.onAllNodesWithText("14:32.738").fetchSemanticsNodes().isNotEmpty(),
        )
        composeRule.onRoot().captureRoboImage("build/roborazzi/inspection-add-marker.png")
    }

    /**
     * 门：`pair` 为空且**帧操作已停** = 提取失败，画面区必须给失败原因。
     *
     * 反向验证：把状态行改回旧形态（pair 为空时恒写「正在提取对比帧…」）→ 本门红
     * （失败文案找不到）。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun extractionFailureShowsReasonInsteadOfWaitingForever() {
        renderPage(PairOrientation.AUTO, inspectionPair = null, isFrameOperationRunning = false)

        assertTrue(
            "pair 为空且操作已停 = 提取失败，必须给失败原因",
            composeRule.onAllNodesWithText("无法提取对比帧：两路视频必须能抽取该时刻的帧").fetchSemanticsNodes().isNotEmpty(),
        )
        assertEquals(
            "失败态不得再显示「正在提取对比帧…」（旧形态会永久停在这一句）",
            0,
            composeRule.onAllNodesWithText("正在提取对比帧…").fetchSemanticsNodes().size,
        )
    }

    /**
     * 门：检查页双指缩放必须作用在**肉眼可见的冻结帧对比层**上（2026-10-01 真机报障）。
     *
     * 缺陷形态：`graphicsLayer` 只挂在被冻结帧整块盖住的 `VideoPreview` 上，捏合时状态真的变了
     * （帧盒右下角的倍率提示会亮），但画面纹丝不动——真机上就是「双指缩放看不到效果」。
     *
     * 判据取**真实像素**而不是语义节点尺寸：`boundsInRoot` 不反映 `graphicsLayer` 的缩放
     * （改前实测捏合前后都是 684px，两态分不开）。假帧是「白底 + 黑块」，故比黑块像素数的增量。
     * 倍率提示是装置自检：它亮才说明手势真的接上了，本门才可能在判图层而不是判装置。
     *
     * 反向验证：把 `CompareScreen` 里 `FrameInspectionImage` 的 `modifier` 换成
     * `Modifier.fillMaxSize()`（=缺陷态）→ 黑块像素数不变，本门红。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun pinchOnReferenceFrameEnlargesTheVisibleFrozenFrame() {
        renderPage(PairOrientation.AUTO)
        val before = blackPixelCount()

        composeRule.onAllNodesWithContentDescription("参考帧")[0].performTouchInput {
            // 用内置 pinch：它自带事件时间推进与多指同步。手写 down/moveTo 循环在 Robolectric 下
            // 不推进事件时间，两次位移被当成同一时刻 → transformable 收不到手势（本门第一次跑
            // 就是「倍率提示自检先红」这种假红）。
            val cy = center.y
            val startGap = width * 0.12f
            val endGap = width * 0.45f
            pinch(
                start0 = Offset(center.x - startGap, cy),
                end0 = Offset(center.x - endGap, cy),
                start1 = Offset(center.x + startGap, cy),
                end1 = Offset(center.x + endGap, cy),
            )
        }
        composeRule.waitForIdle()

        assertTrue(
            "装置自检：捏合必须真的调到缩放状态（帧盒倍率提示未出现 = 手势没接上，不是本门要抓的缺陷）",
            zoomIndicatorVisible(),
        )
        val after = blackPixelCount()
        assertTrue(
            "捏合后可见的对比层必须真的变了（黑块像素 前 $before / 后 $after）——" +
                "缩放图层挂在被盖住的视频表面上时，被放大的那层看不见，这两个数逐字节相同",
            kotlin.math.abs(after - before) > before / 100,
        )

        // 同一门里带上复位：本页双击空闲（进退/播放双击都关），双击一次必须回 1.0x 并居中，
        // 否则捏大了没有退出手段（旧行为只能反向捏回）。
        composeRule.onAllNodesWithContentDescription("参考帧")[0].performTouchInput { doubleClick(center) }
        composeRule.waitForIdle()
        assertTrue("双击后倍率提示必须消失（已复位到 1.0x）", !zoomIndicatorVisible())
        val afterReset = blackPixelCount()
        assertTrue(
            "双击复位后可见像素必须回到捏合前（捏合前 $before / 复位后 $afterReset）——" +
                "只清倍率提示、不真的复位时这里不成立",
            kotlin.math.abs(afterReset - before) <= before / 100,
        )
    }

    /** 根视图里的纯黑像素数：假帧是白底黑块，缩放会让黑块面积变大（语义尺寸分不出这两态）。 */
    private fun blackPixelCount(): Int {
        val image = composeRule.onRoot().captureToImage()
        val pixels = IntArray(image.width * image.height)
        image.readPixels(pixels)
        return pixels.count { (it and 0x00FFFFFF) == 0 }
    }

    /**
     * 门：检查页收窄为纯主观工具后，页面上不得再出现 ROI 与「分析当前帧」（2026-10-01 用户拍板）。
     *
     * 反向验证：把 `InspectionTools` 的 ROI 行或「分析当前帧」按钮加回一处 → 本门红。
     * 「分析目标」选择器必须留着：它决定检查方式对比的是哪一路，与服务指标的入口无关。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun inspectionPageHasNoRoiEntryAndNoFrameAnalysis() {
        renderPage(PairOrientation.AUTO)

        assertEquals(
            "ROI 行/框选入口必须已从检查页移除",
            0,
            composeRule.onAllNodesWithText("ROI", substring = true).fetchSemanticsNodes().size,
        )
        assertEquals(
            "「分析当前帧」按钮必须已从检查页移除",
            0,
            composeRule.onAllNodesWithText("分析当前帧", substring = true).fetchSemanticsNodes().size,
        )
        assertEquals(
            "「辅助指标」整块必须已移除",
            0,
            composeRule.onAllNodesWithText("辅助指标").fetchSemanticsNodes().size,
        )
        assertTrue(
            "「分析目标」选择器必须保留（它决定对比哪一路，不属于被删的指标入口）",
            composeRule.onAllNodesWithText("分析目标").fetchSemanticsNodes().isNotEmpty(),
        )
    }

    /** 帧盒右下角的倍率提示（形如 `2.4x`）：只有 `zoomScale > 1f` 才渲染。 */
    private fun zoomIndicatorVisible(): Boolean =
        composeRule.onAllNodes(hasText("x", substring = true)).fetchSemanticsNodes().any { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.endsWith("x") } == true
        }

    /** 对照组：同一 `pair == null` 但操作在跑 → 仍是「提取中」，证明两态真的分得开。 */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun extractionInFlightKeepsProgressText() {
        renderPage(PairOrientation.AUTO, inspectionPair = null, isFrameOperationRunning = true)

        assertTrue(
            "提取中仍要显示进度提示（否则用户以为界面卡死）",
            composeRule.onAllNodesWithText("正在提取对比帧…").fetchSemanticsNodes().isNotEmpty(),
        )
        assertEquals(
            "提取中不得显示失败文案",
            0,
            composeRule.onAllNodesWithText("无法提取对比帧：两路视频必须能抽取该时刻的帧").fetchSemanticsNodes().size,
        )
    }
}
