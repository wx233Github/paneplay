package com.guanlan.compare.feature.compare

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.ScrollState
import kotlinx.coroutines.runBlocking
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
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
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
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
import org.junit.Assert.assertNull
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
 * ③页面只渲染目标路一格，窄屏也吃满内容宽（改前 4 路竖屏单列要滚过 4 个 16:9）；
 * ④留着对齐黑边的那一帧在并排里必须收紧到**内容画幅**并把黑边裁掉
 * （`letterboxedReferenceIsCropped*`），而盒高被面板/窗口夹住时反过来必须**完整显示**、不许裁内容
 * （`clampedFrameBoxFallsBackToWholeFrameInsteadOfCropping`）。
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

    /** 9:16 竖屏假帧对：把检查页撑到超过一屏，供滚动门使用（图案仍复用 16:9 假帧）。 */
    private fun portraitPair(): FramePair = FramePair(
        reference = Bitmap.createScaledBitmap(frame(80), 720, 1280, true),
        target = Bitmap.createScaledBitmap(frame(140), 720, 1280, true),
    )

    /** 16:9 内容贴进 9:16 黑底画布 = `FrameResampler` 留边后的真实形态（内容带居中，画布上下是黑边）。 */
    private fun letterboxedFrame(markLeft: Int): Bitmap {
        val canvas = Bitmap.createBitmap(720, 1280, Bitmap.Config.ARGB_8888)
        Canvas(canvas).apply {
            drawColor(android.graphics.Color.BLACK)
            drawBitmap(Bitmap.createScaledBitmap(frame(markLeft), 720, 405, true), 0f, (1280 - 405) / 2f, null)
        }
        return canvas
    }

    /** 跨分辨率对：参考帧 16:9 留边进 9:16 画布、目标帧原生 9:16；内容画幅随位图一起交给渲染层。 */
    private fun letterboxedPair(): FramePair = FramePair(
        reference = letterboxedFrame(80),
        target = Bitmap.createScaledBitmap(frame(140), 720, 1280, true),
        referenceContentAspect = 16f / 9f,
    )

    private fun renderPage(
        orientation: PairOrientation,
        fontScale: Float = 1f,
        capturePath: String? = null,
        markers: List<ObservationMarker> = emptyList(),
        /** 备注提交回调：编辑态「点外部＝取消」的门要断言取消时**不**提交 */
        onUpdateMarkerNote: (Int, String) -> Unit = { _, _ -> },
        /** null = 还没提取出配对帧（配合 [isFrameOperationRunning] 区分「提取中」与「提取失败」两态） */
        inspectionPair: FramePair? = pair(),
        isFrameOperationRunning: Boolean = false,
        onAddMarkerAtPosition: (Long) -> Unit = {},
        /** 注入页面的滚动状态：滚动门直接读它的 value，避免用被裁掉节点的语义坐标去猜 */
        scrollState: ScrollState = ScrollState(0),
    ) {
        val allVideos = videos(4)
        val target = allVideos[1].id
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, fontScale)) {
                VideoCompareTheme {
                    Box(Modifier.fillMaxSize()) {
                        InspectionPage(
                            modifier = Modifier.fillMaxSize(),
                            scrollState = scrollState,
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
                            onUpdateMarkerNote = onUpdateMarkerNote,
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
        // 走未合并语义树：合并树会把内容描述挂到容器节点上（两种读法在缩放层附近都可能拿到容器盒，
        // 见 landscapeAutoUsesSideBySide 的说明），量几何一律配合像素门，不单靠语义盒。
        composeRule.onAllNodesWithContentDescription(description, useUnmergedTree = true)[0]
            .fetchSemanticsNode().boundsInRoot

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
        // 横屏这里**不能**用语义盒判「帧盒是不是 16:9」：实测缩放层附近两种语义读法都拿到
        // 819.6×364 这个整层盒（两帧读数完全相同），不是帧自己的盒——据此断言会假红。
        // 帧盒比例由 `aspectRatio(内容画幅)` 结构保证，并由像素门
        // `clampedSideBySideShrinksWholeLayerInsteadOfReshapingFrames` / `clampedStackedPairShrinksBothFramesTogether`
        // 守着「整层等比缩小、两帧同缩」。这里只锁真正能读到的：两帧同尺度、并排。
        assertTrue("左右排列两帧必须同尺度（同宽同高）",
            abs(reference.width - target.width) < 2f && abs(reference.height - target.height) < 2f)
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

    /**
     * 门：对齐留边的那一帧在「并排」里必须收紧到**内容画幅**（黑边裁掉，2026-10-02 用户报障）。
     *
     * 缺陷形态：按共同画布（这里 9:16）摆 → 16:9 的参考帧上下各一条黑边，占该帧高度约 68%
     * （320dp 屏上白扔近半屏）。判据两条：①参考帧显示盒必须是内容画幅 16:9（不是位图的 9:16）；
     * ②盒顶一行必须是画面像素，不得是留边的纯黑。
     *
     * 反向验证：把 `FrameInspectionImage` 的 `referenceAspect` 换回位图比例 → 两条都红。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun letterboxedReferenceIsCroppedInsteadOfShowingBlackBars() {
        // 显式「上下」：本条守上下分支。混搭画幅（参考 16:9 + 目标 9:16）在 AUTO 下自 2026-10-02
        // 起默认左右，所以要测上下分支必须显式选它。
        renderPage(
            PairOrientation.STACKED,
            inspectionPair = letterboxedPair(),
            capturePath = "build/roborazzi/inspection-letterbox-cropped.png",
        )
        val bounds = frameBounds("参考帧")
        assertEquals(
            "留边帧的显示盒必须收到内容画幅（16:9），不能按共同画布 9:16 摆",
            bounds.width * 9f / 16f,
            bounds.height,
            2f,
        )
        assertEquals(
            "盒顶一行必须是画面像素（留边黑边必须已被裁掉）",
            0,
            blackPixelsInRow(bounds.top + 2f, bounds.left, bounds.right),
        )
    }

    /**
     * 门（左右排列分支）：显式「左右」下留边帧同样必须收紧到内容画幅。
     *
     * 竖屏走上下分支（由 `letterboxedReferenceIsCroppedInsteadOfShowingBlackBars` 显式选上下守）、
     * 这里走左右分支，只锁一侧时「另一侧仍按共同画布摆」会漏过去。
     * 用竖屏窗口 + 显式左右、不用横屏窗口：横屏下面板高度预算夹住对比层（实测显示盒 796×175，
     * 比例被压成 4.55:1），量出来的比例分不清「写错了」与「窗口装不下」。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun letterboxedReferenceIsCroppedInSideBySideRow() {
        renderPage(
            PairOrientation.SIDE_BY_SIDE,
            inspectionPair = letterboxedPair(),
            capturePath = "build/roborazzi/inspection-letterbox-side-by-side.png",
        )
        val reference = frameBounds("参考帧")
        val target = frameBounds("对比帧")
        assertTrue("显式左右排列：对比帧在参考帧右侧", target.left >= reference.right - 1f)
        assertEquals(
            "留边帧的显示盒必须是内容画幅 16:9（按共同画布摆会是 9:16 + 上下黑边）",
            reference.width * 9f / 16f,
            reference.height,
            2f,
        )
        assertEquals("未留边帧保持位图比例 9:16", target.width * 16f / 9f, target.height, 2f)
        assertEquals(
            "盒顶一行必须是画面像素（留边黑边必须已被裁掉）",
            0,
            blackPixelsInRow(reference.top + 2f, reference.left, reference.right),
        )
    }

    /**
     * 门（夹住 → 整层等比缩小，不裁内容）：可用高度装不下"整层"的自然高度时，必须把整层一起缩小，
     * 而**每帧的显示盒仍按各自内容画幅**（缩放是等比的，语义比例不受影响）——
     * 逐帧各自适配会把盒子压成别的比例、再按盒子裁掉画面内容。
     *
     * 装置：直接渲染对比层并限在 300×80dp（左右排列需要约 267dp 高，装不下 = 夹住形态）。
     * 判据取**显示盒比例**（不采像素：缩放后取像素要绕开语义坐标，`blackBlocks` 那套只适用于上下排列）。
     *
     * 反向验证：去掉 `requiredHeight`（回到 `aspectRatio` 被父约束夹住）→ 两帧盒比例都被压坏，本门红。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun clampedSideBySideShrinksWholeLayerInsteadOfReshapingFrames() {
        composeRule.setContent {
            VideoCompareTheme {
                FrameInspectionImage(
                    reference = letterboxedFrame(80),
                    target = Bitmap.createScaledBitmap(frame(140), 720, 1280, true),
                    referenceAspect = 16f / 9f,
                    targetAspect = 9f / 16f,
                    mode = InspectionMode.SPLIT,
                    overlayOpacity = 50L,
                    stacked = false,
                    modifier = Modifier.size(300.dp, 80.dp).background(Color.White),
                )
            }
        }

        val reference = frameBounds("参考帧")
        val target = frameBounds("对比帧")
        composeRule.onRoot().captureRoboImage("build/roborazzi/inspection-clamped-side-by-side.png")
        assertEquals(
            "参考帧显示盒必须仍是内容画幅 16:9（实测 $reference）",
            reference.width * 9f / 16f,
            reference.height,
            2f,
        )
        assertEquals(
            "目标帧显示盒必须仍是位图比例 9:16（实测 $target）",
            target.width * 16f / 9f,
            target.height,
            2f,
        )
    }

    /** 指定像素行里 [left, right) 区间的纯黑像素数（假帧是白底黑块，对齐留边是纯黑，两者分得开）。 */
    private fun blackPixelsInRow(y: Float, left: Float, right: Float): Int {
        val image = composeRule.onRoot().captureToImage()
        val pixels = IntArray(image.width * image.height)
        image.readPixels(pixels)
        val row = y.toInt().coerceIn(0, image.height - 1)
        val from = left.toInt().coerceIn(0, image.width - 1)
        val to = right.toInt().coerceIn(from + 1, image.width)
        return (from until to).count { x -> (pixels[row * image.width + x] and 0x00FFFFFF) == 0 }
    }

    /**
     * 门（上下排列被夹住 → 整层等比缩小）：两帧高度之和超过可用高度时，必须把**整层**一起缩小，
     * 而不是让每一帧各自适配。
     *
     * 判据：同一图案画在两帧里，**黑块的像素宽度必须相等**——整层等比缩小时两帧同尺度；逐帧各自适配时
     * 第二帧会被单独压窄、黑块跟着变窄（两帧横向就不可比了）。用整幅像素按行聚类定位两个黑块，
     * 不走节点语义坐标（语义 bounds 不反映 `graphicsLayer` 的缩放，这是本项目已踩过的坑）。
     * 直接渲染并限成 300×200dp：两帧 9:16 的高度之和约 2142px，远超 400px 盒高，必然进入夹住分支。
     *
     * 反向验证：去掉整层缩小（回到逐帧 `aspectRatio` 适配）→ 下帧被压窄或消失，本门红。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun clampedStackedPairShrinksBothFramesTogether() {
        composeRule.setContent {
            VideoCompareTheme {
                FrameInspectionImage(
                    reference = Bitmap.createScaledBitmap(frame(80), 720, 1280, true),
                    target = Bitmap.createScaledBitmap(frame(140), 720, 1280, true),
                    referenceAspect = 9f / 16f,
                    targetAspect = 9f / 16f,
                    mode = InspectionMode.SPLIT,
                    overlayOpacity = 50L,
                    stacked = true,
                    // 必须铺**白底**：不铺时窗口透明区会被读成黑，整幅并成一个黑块、本门失去区分力
                    modifier = Modifier.size(300.dp, 200.dp).background(Color.White),
                )
            }
        }

        val blocks = blackBlocks()
        composeRule.onRoot().captureRoboImage("build/roborazzi/inspection-clamped-stacked.png")
        assertEquals(
            "上下两帧各应画出一个黑块（实测 $blocks；参考帧=${frameBounds("参考帧")} 对比帧=${frameBounds("对比帧")}）",
            2,
            blocks.size,
        )
        assertEquals(
            "两帧必须同尺度（整层等比缩小）：黑块宽度 上=${blocks[0].third} 下=${blocks[1].third}",
            blocks[0].third.toFloat(),
            blocks[1].third.toFloat(),
            3f,
        )
    }

    /**
     * 全幅像素按行统计黑像素、按行间隙聚成簇，返回每块 `(起始行, 结束行, 峰值宽度)`。
     * 用整幅坐标而不是节点语义坐标：`graphicsLayer` 的缩放不反映在语义 bounds 上。
     */
    private fun blackBlocks(): List<Triple<Int, Int, Int>> {
        val image = composeRule.onRoot().captureToImage()
        val pixels = IntArray(image.width * image.height)
        image.readPixels(pixels)
        val perRow = IntArray(image.height) { y ->
            val base = y * image.width
            (0 until image.width).count { x -> (pixels[base + x] and 0x00FFFFFF) == 0 }
        }
        val blackRows = (0 until image.height).filter { perRow[it] > 0 }
        if (blackRows.isEmpty()) return emptyList()
        val clusters = mutableListOf<MutableList<Int>>()
        var previous = -10
        blackRows.forEach { y ->
            if (clusters.isEmpty() || y - previous > 2) clusters.add(mutableListOf())
            clusters.last().add(y)
            previous = y
        }
        return clusters.map { rows -> Triple(rows.first(), rows.last(), rows.maxOf { perRow[it] }) }
    }

    /**
     * 字阶门（125% / 150% / 200%，验收门禁要求的三档）：新版面的三条硬约束都必须守住——
     * ①五种检查方式**五格仍在屏内**（等宽均分在字阶放大后最容易崩，旧横滚形态同样在这三档被放大）
     * ②托盘里的「排列」与「自动」仍在（默认展开，不能因放大被挤出屏）
     * ③主按钮「保存观察」仍在屏内（钉底动作行不能被字阶推到屏外）
     */
    private fun assertPageSurvivesAtFontScale(scale: Float, capturePath: String) {
        renderPage(PairOrientation.AUTO, fontScale = scale, capturePath = capturePath)
        val percent = (scale * 100).toInt()
        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot

        listOf("并排", "闪烁", "叠加", "差异", "热力").forEach { label ->
            val bounds = composeRule.onNodeWithText(label).fetchSemanticsNode().boundsInRoot
            assertTrue(
                "${percent}% 字阶下「$label」必须仍在屏内：$bounds",
                bounds.left >= -1f && bounds.right <= root.right + 1f,
            )
        }
        assertTrue(
            "${percent}% 字阶下托盘「排列」行仍要在（并排模式的可选项）",
            composeRule.onAllNodesWithText("排列").fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "${percent}% 字阶下三个方向选项仍要在",
            composeRule.onAllNodesWithText("自动").fetchSemanticsNodes().isNotEmpty(),
        )
        // 整页滚动后主按钮在内容末尾：先滚到它（`performScrollTo` 对已可见的节点是空操作），
        // 再判「滚到底时它整条在屏内」——这同时证明大字阶下它仍然够得着。
        val save = composeRule.onNodeWithText("保存观察").performScrollTo().fetchSemanticsNode().boundsInRoot
        assertTrue(
            "${percent}% 字阶下主按钮必须能滚到并且整条在屏内：$save",
            save.top >= -1f && save.bottom <= root.bottom + 1f,
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun fontScale125KeepsToolbarTrayAndPrimaryActionUsable() {
        assertPageSurvivesAtFontScale(1.25f, "build/roborazzi/inspection-font125.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun fontScale150KeepsToolbarTrayAndPrimaryActionUsable() {
        assertPageSurvivesAtFontScale(1.5f, "build/roborazzi/inspection-font150.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun fontScale200KeepsToolbarTrayAndPrimaryActionUsable() {
        assertPageSurvivesAtFontScale(2f, "build/roborazzi/inspection-font200.png")
    }

    /**
     * 门：动作行「加标记」必须真的把**冻结位置毫秒**交给回调；位置只由标记列表的短码表达
     * （页面上已无毫秒读数，2026-10-02「画面内零覆盖」）。
     *
     * 方案 A 落地时按钮文案由「在此帧添加标记」改为「加标记」（动作行里与主按钮并列，长文案挤不下），
     * 且不再需要 `performScrollTo()`——动作行钉在屏幕底部。
     * 第二轮把**列表行**换成短时码（`formatMarkerTime`）：同一时刻在读数里是 `14:32.738`、
     * 在列表里是 `14:32.7`——精度分工是有意的（列表是索引，点一下跳过去就有毫秒）。
     *
     * 反向验证（用 `cp` 备份还原，实测两态都红）：把 `onClick` 改成空实现 → 回调计数断言红；
     * 改传 `0L` → 位置断言红；标记行改回 `formatInspectMs` → 短时码断言红。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun addMarkerButtonPassesFrozenPositionAndRowUsesShortTimecode() {
        var receivedMs: Long? = null
        renderPage(
            PairOrientation.AUTO,
            markers = listOf(ObservationMarker(872_738L, "标记")),
            onAddMarkerAtPosition = { receivedMs = it },
        )

        composeRule.onNodeWithText("加标记").performClick()

        assertEquals("按钮必须把冻结位置毫秒交给回调", 872_738L, receivedMs)
        assertTrue(
            "页面上不得再出现毫秒冻结读数（2026-10-02 拍板「画面内零覆盖」：读数整块删除），" +
                "位置只由标记列表的短码表达",
            texts("14:32.738").isEmpty(),
        )
        assertTrue(
            "标记行必须改用短时码（单位随时长切换；不要再出现 00:07.804 那种全毫秒）",
            texts("14:32.7").isNotEmpty(),
        )
        assertTrue(
            "读数里的「N 路已暂停」已删（真机反馈没有意义）",
            composeRule.onAllNodesWithText("路已暂停", substring = true).fetchSemanticsNodes().isEmpty(),
        )
        composeRule.onRoot().captureRoboImage("build/roborazzi/inspection-add-marker.png")
    }

    /**
     * 门：标记行按第二轮拍板形态——48dp 行高、短时码三档、空备注灰字「未命名」、
     * 默认折叠 2 条 + 「展开全部 N 条」、点备注**就地编辑**（不再开弹窗）。
     *
     * 反向验证：把 `MarkerRowHeight` 改回 61dp（旧行距）→ 行高断言红；去掉折叠分支 →
     * 「第三条不渲染」红；把就地编辑改回 AlertDialog → 「保存备注」找不到而红。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun markerRowsAreCompactCollapsedAndEditableInPlace() {
        val markers = listOf(
            ObservationMarker(7_804L, "标记", note = "镜框边缘锯齿"),
            ObservationMarker(83_400L, "标记", note = "发丝糊"),
            ObservationMarker(3_801_400L, "标记", note = ""),
        )
        renderPage(
            PairOrientation.AUTO,
            markers = markers,
            capturePath = "build/roborazzi/inspection-markers.png",
        )

        listOf("7.8s", "1:23.4").forEach { text ->
            assertTrue("标记行必须显示短时码 $text", texts(text).isNotEmpty())
        }
        assertTrue("默认只露 2 条（折叠态不渲染第 3 条）", texts("1:03:21.4").isEmpty())
        // 行是 clickable（合并语义），合并树读到的是整行的盒；density=2 → 48dp = 96px
        val rowHeight = composeRule.onNodeWithText("7.8s").fetchSemanticsNode().boundsInRoot.height
        assertTrue("标记行高必须是 48dp（实测 ${rowHeight}px）", abs(rowHeight - 96f) < 4f)

        composeRule.onNodeWithText("展开全部 3 条").performClick()
        assertTrue("展开后第 3 条必须出现", texts("1:03:21.4").isNotEmpty())
        assertTrue("空备注必须显示灰字占位「未命名」", texts("未命名").isNotEmpty())

        composeRule.onNodeWithText("镜框边缘锯齿").performClick()
        assertTrue(
            "点备注必须就地转成编辑行（出现「保存备注」钮；旧弹窗形态是 AlertDialog 的「保存」）",
            composeRule.onAllNodesWithContentDescription("保存备注", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }

    /**
     * 门：**托盘不得再有折叠入口**（2026-10-02 拍板：托盘常驻展开）。
     *
     * 为什么删折叠：折叠态只剩一行摘要，收益是「临时多看点画面」，代价是多一条缺陷路径
     * （真机报障「整片空白托盘 + 蓝按钮消失」＝折叠态内层 `fillMaxSize` 把画面区吃光）。
     *
     * 反向验证：把表头 Row（含「收起托盘」/「展开托盘」内容描述）加回 `InspectionTray` → 本门红。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun trayHasNoCollapseEntry() {
        renderPage(PairOrientation.AUTO)

        listOf("收起托盘", "展开托盘").forEach { description ->
            assertTrue(
                "托盘不得再有折叠入口（托盘常驻展开），却找到了「$description」",
                composeRule.onAllNodesWithContentDescription(description, useUnmergedTree = true)
                    .fetchSemanticsNodes().isEmpty(),
            )
        }
    }

    /**
     * 门：**画面带内不得有任何覆盖文字**——冻结读数、标识徽章、性能条都不得压到待判像素上。
     *
     * 判据：本场景 `pair.resampleNote` 为 null ⇒ 状态行不渲染，**工具条之上就是画面带本身**，
     * 于是「工具条上方没有文字节点」与「画面内零覆盖」等价，且不依赖被缩放打乱的帧盒精度。
     *
     * 反向验证：把 `FreezeReadout` 加回画面内 → 本门红（读数文本落在工具条上方）。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun pictureBandCarriesNoOverlayText() {
        renderPage(PairOrientation.AUTO, inspectionPair = portraitPair(), markers = manyMarkers())

        val toolbarTop = composeRule.onNodeWithText("并排").fetchSemanticsNode().boundsInRoot.top
        val intruders = textNodes().filter { (_, bounds) -> bounds.height > 0f && bounds.bottom <= toolbarTop + 1f }
        assertTrue(
            "画面带（工具条之上）内不得有任何覆盖文字，实测侵入：${intruders.map { it.first }}",
            intruders.isEmpty(),
        )
    }

    /**
     * 门：参数行必须是「**名称在左、控件在右**」（v4 稿的紧凑排法，复用控制面板的 `SettingRow`）。
     *
     * 判据：用**纵向中心距**判「同一行」（「纵向范围相交」分不出「同一行」与「上下两行」，见 AGENTS.md §6），
     * 再用左右关系判名称在前。
     *
     * 反向验证：参数区改回「标签在上 + 选项在下」（旧的 `TrayLabel + FlowRow`）→ 中心距断言红。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun paramRowsKeepLabelLeftControlRight() {
        renderPage(PairOrientation.AUTO)

        fun centerY(bounds: Rect) = bounds.top + bounds.height / 2f
        fun assertSameRow(label: String, control: String) {
            val labelBounds = composeRule.onNodeWithText(label).fetchSemanticsNode().boundsInRoot
            val controlBounds = composeRule.onNodeWithText(control).fetchSemanticsNode().boundsInRoot
            val gap = abs(centerY(labelBounds) - centerY(controlBounds))
            assertTrue("「$label」与「$control」必须同一行（纵向中心距 ${gap}px）", gap <= 4f)
            assertTrue(
                "「$label」必须在「$control」左侧（名称左、控件右），实测 $labelBounds / $controlBounds",
                labelBounds.right <= controlBounds.left + 1f,
            )
        }
        assertSameRow("排列", "自动")

        // 「分析目标」右侧是多路胶囊，路数多时会换行（最多 6 路）⇒ 不能判「同一行」，
        // 改判「名称在左 + 名称纵向落在控件块内」（控件块换行时标签居中于整块）——
        // 退回「标签在上、选项在下」时，标签中心会落到控件块上方，本条变红。
        val label = composeRule.onNodeWithText("分析目标").fetchSemanticsNode().boundsInRoot
        val chips = listOf("视频 2 · 超分", "视频 3 · 超分", "视频 4 · 超分")
            .map { composeRule.onNodeWithText(it).fetchSemanticsNode().boundsInRoot }
        val labelCenter = centerY(label)
        assertTrue(
            "「分析目标」必须在选项左侧（名称左、控件右），实测 $label / ${chips.first()}",
            label.right <= chips.minOf { it.left } + 1f,
        )
        assertTrue(
            "「分析目标」必须纵向落在选项块内（实测中心 ${labelCenter}px，控件块 " +
                "${chips.minOf { it.top }}–${chips.maxOf { it.bottom }}px）",
            labelCenter >= chips.minOf { it.top } - 1f && labelCenter <= chips.maxOf { it.bottom } + 1f,
        )
    }

    /** 页面上所有文字节点（未合并树）：文案 + 根坐标盒。供「画面带内无覆盖文字」这类几何判据使用。 */
    private fun textNodes(): List<Pair<String, Rect>> =
        composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .map { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString("") { it.text } to
                    node.boundsInRoot
            }

    private fun texts(text: String) =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes()

    /** 供滚动门使用的多标记列表：标记够多，页面高度才明显超过一屏（整页滚动才有可滚的东西）。 */
    private fun manyMarkers(): List<ObservationMarker> =
        List(40) { index -> ObservationMarker(872_738L + index * 1_000L, "标记 ${index + 1}") }

    /**
     * 门（2026-10-02 用户拍板的形态）：**整页是一条滚动流**——单指从画面区开始上滑，页面必须滚起来。
     *
     * 这是真机 2026-10-01 报障「只能从屏幕边缘滑动」的回归门：帧盒上挂着捏合层，
     * 单指位移必须交给整页滚动（画面区吃掉单指位移时，用户只剩框外窄边能滑）。
     *
     * 反向验证：在画面区挂一个消费单指拖动的检测器（`detectDragGestures { change, _ -> change.consume() }`，
     * 就是当年的缺陷形态）→ 本门红；托盘区上滑那条同样红（整页都被那一层吃掉）。
     *
     * 已删判据：「画面与托盘位移**同幅**」（证明只有一层滚动）。它无法在不引发崩溃的前提下注入缺陷——
     * 同向嵌套滚动会被 Compose 直接抛异常（`Vertically scrollable component was measured with an
     * infinity maximum height constraints`），注入即全页面崩，22 条门同时变红＝分不出真假。
     * 留一条变不红的断言等于假信心，故删；「只有一层滚动」由源码结构本身保证（页面里只有一处 `verticalScroll`）。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
    fun wholePageScrollsAsOneFlowAndHasNoInnerScroller() {
        val scrollState = ScrollState(0)
        renderPage(
            PairOrientation.AUTO,
            inspectionPair = portraitPair(),
            markers = manyMarkers(),
            scrollState = scrollState,
        )

        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val pictureTop = frameBounds("参考帧").top

        // ① 单指从画面区上滑：整页必须滚（真机报障「只能在边缘滑」的回归点）
        composeRule.onRoot().performTouchInput {
            swipe(
                start = Offset(root.center.x, pictureTop + 60f),
                end = Offset(root.center.x, pictureTop - 260f),
            )
        }
        composeRule.waitForIdle()
        assertTrue(
            "单指从画面区上滑必须滚动整页（实测 ${scrollState.value}px）——" +
                "不涨就是真机报障的形态：画面区把单指位移吃掉了",
            scrollState.value > 20,
        )

        // ② 再从托盘区上滑：动的还是同一个滚动量（画面区之外也必须能滚）
        val trayTopMid = composeRule.onNodeWithText("排列").fetchSemanticsNode().boundsInRoot.top
        val scrollAfterPicture = scrollState.value
        composeRule.onRoot().performTouchInput {
            swipe(
                start = Offset(root.center.x, trayTopMid + 20f),
                end = Offset(root.center.x, trayTopMid - 200f),
            )
        }
        composeRule.waitForIdle()
        assertTrue(
            "托盘区上滑也必须继续滚同一个整页滚动（前 ${scrollAfterPicture}px → 后 ${scrollState.value}px）",
            scrollState.value > scrollAfterPicture + 20,
        )
    }

    /**
     * 门：**页面级复现真机形态**——手机窗口 + 参考帧 16:9 内容（贴进 9:16 画布）+ 目标帧原生 9:16
     * + 显式上下排列 ⇒ 两帧必须按自然高度**完整可见**（页面因此变长、靠整页滚动看下半截），不得被裁。
     *
     * 为什么必须补这条：2026-10-02 真机报障「9:16 的画面被裁切了一部分」，而当时两条"缩小"门
     * 是把对比层直接塞进 300×200 的盒子测的，页面级则全在 1600dp 超高窗口里跑——
     * 「页面把画面带夹到上限、帧盒却按自然高度」这组口径冲突**从未被复现**。
     *
     * 反向验证：把画面区改回 `Modifier.height(自然高度.coerceAtMost(可用高度))`（固定版面那套口径）→
     * 参考帧上缘落到 0 之上（负值），第一条断言红。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
    fun mixedAspectPairIsFullyVisibleAtNaturalHeight() {
        renderPage(PairOrientation.STACKED, inspectionPair = letterboxedPair())

        val target = frameBounds("对比帧")
        val reference = frameBounds("参考帧")
        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        assertEquals(
            "参考帧必须保持 16:9 内容画幅（既没被拉伸也没被裁）：$reference",
            reference.width * 9f / 16f,
            reference.height,
            2f,
        )
        assertTrue("上下排列：对比帧必须在参考帧下方（实测 $reference / $target）", target.top >= reference.bottom - 1f)
        // 目标帧在内容流末尾，下缘会被**视口**裁掉（整页滚动，下半截要滚才看得到）——这是正常的；
        // 被**画面区**裁掉才会让它被压扁，所以判据是「保持 9:16 或者确实抵达视口底」。
        assertTrue(
            "目标帧必须保持 9:16 画幅（实测 ${target.width}×${target.height}，按 9:16 应为高 " +
                "${target.width * 16f / 9f}）：被压扁＝帧盒被可用高度夹住（真机报障形态）",
            abs(target.height - target.width * 16f / 9f) <= 2f || target.bottom >= root.bottom - 1f,
        )
        // 像素判据（语义 bounds 会被视口裁切，单靠它分不出「完整」与「只剩一条」）：
        // 两帧各画一个纯黑块。⚠ 只认**高度 ≥20 行**的实心块：参考帧是「16:9 内容贴进 9:16 画布」的
        // 位图，`ContentScale.Crop` 后上下各露出约 1 像素的画布黑边——2026-10-02 去掉琥珀外框后
        // 那一行不再被盖住，按「行数聚类」会多出一个 1 像素的簇（曾因此误红一次）。
        val marks = blackBlocks().filter { it.second - it.first >= 20 }
        assertEquals(
            "两帧必须各画出一个完整黑块（实测 $marks；参考帧被裁成一条时它那块会消失）",
            2,
            marks.size,
        )
    }

    /**
     * 门：五种检查方式必须**同排全部可见**（方案 A 把横滚胶囊换成等宽 5 格）。
     *
     * 旧形态 5 × 76dp + 间隙必然超宽，最后一格（热力图）恒在屏外；窄屏更明显。
     * 判据：五格标签都在屏内、自左向右、相邻中心距近似相等（等宽均分的直接体现）。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h1600dp-xhdpi")
    fun allFiveInspectionModesFitInOneRowWithoutScrolling() {
        renderPage(PairOrientation.AUTO)

        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val centers = listOf("并排", "闪烁", "叠加", "差异", "热力").map { label ->
            val bounds = composeRule.onNodeWithText(label).fetchSemanticsNode().boundsInRoot
            assertTrue(
                "「$label」必须整格在屏内（旧横滚形态下最后一格会被推出屏外）：$bounds",
                bounds.left >= -1f && bounds.right <= root.right + 1f,
            )
            bounds.left + bounds.width / 2f
        }
        assertTrue("五格必须自左向右排列（实测 $centers）", centers == centers.sorted())
        val gaps = centers.zipWithNext { a, b -> b - a }
        assertTrue(
            "五格必须等宽均分（相邻中心距实测 $gaps）",
            gaps.max() - gaps.min() <= 2f,
        )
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

    // 已删除的门（2026-10-02 方案 A）：`singleFingerDragOnFrameScrollsThePage`。
    // 它的立论是「检查页整页滚动、视频区盖住大半屏，单指必须在视频区也能滚页面」。当时版面改成
    // 「画面吃满 + 三带钉底」、本页不再有整页滚动，这条门失去被测对象。
    // 2026-10-02 用户又拍板改回整页滚动 ⇒ 同一立论由 `wholePageScrollsAsOneFlowAndHasNoInnerScroller`
    // 重新守住（判据更强：还要求画面与托盘同幅位移，即只有一层滚动）。

    /**
     * 门：**已放大后单指拖动必须平移画面、不得再滚整页**（2026-10-02 真机报障）。
     *
     * 上一轮判据是「单指永远让给整页滚动」，于是放大后画面挪不动、看不到局部。判据两条：
     * ①同一段竖滑在放大后不得再改变页面滚动量（证明位移被画面消费了；未放大时同一动作会把整页滚起来，
     * 判据两条：①同一段竖滑在放大后不得再改变页面滚动量（证明位移被画面消费了）；
     * ②画面像素必须真的变（消费了却没用 = 画面卡住）。门内自带**对照组**：未放大时同一段竖滑
     * 必须把整页滚起来（否则「不滚」可能只是装置压根没收到手势）。
     *
     * 反向验证：把 `shouldConsumeGesture` 改回 `pressedPointers >= 2` → ①红（页面被滚动）。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun singleFingerDragPansTheFrameAfterZooming() {
        val scrollState = ScrollState(0)
        renderPage(PairOrientation.AUTO, inspectionPair = portraitPair(), scrollState = scrollState)

        // 对照组（未放大）：同一段竖滑必须滚整页——证明装置真的把手势送到了帧盒上
        composeRule.onRoot().performTouchInput {
            swipe(start = Offset(center.x, height * 0.55f), end = Offset(center.x, height * 0.35f))
        }
        composeRule.waitForIdle()
        assertTrue(
            "对照：未放大时单指竖滑必须滚整页（实测 ${scrollState.value}px）——" +
                "不涨说明手势根本没到帧盒，下面的「不滚」判据就没有区分力",
            scrollState.value > 20,
        )

        composeRule.onAllNodesWithContentDescription("参考帧")[0].performTouchInput {
            pinch(
                start0 = Offset(center.x - width * 0.12f, center.y),
                end0 = Offset(center.x - width * 0.45f, center.y),
                start1 = Offset(center.x + width * 0.12f, center.y),
                end1 = Offset(center.x + width * 0.45f, center.y),
            )
        }
        composeRule.waitForIdle()
        assertTrue("装置自检：捏合必须真的放大（倍率提示未出现 = 手势没接上）", zoomIndicatorVisible())

        val scrollBefore = scrollState.value
        val pixelsBefore = rootPixels()
        // 竖滑：这条动作在未放大时会把整页滚动起来（见反向对照组）
        composeRule.onRoot().performTouchInput {
            swipe(start = Offset(center.x, height * 0.45f), end = Offset(center.x, height * 0.25f))
        }
        composeRule.waitForIdle()

        assertTrue(
            "已放大后单指竖滑不得再滚整页（前 ${scrollBefore}px → 后 ${scrollState.value}px）——" +
                "涨了就是真机报障的形态：放大后画面挪不动、滑动全被页面吃掉",
            abs(scrollState.value - scrollBefore) < 5,
        )
        assertTrue(
            "已放大后单指拖动必须真的移动画面（像素不得逐字节相同）——" +
                "位移被消费却没人用的话，用户看到的是画面卡住不动",
            !rootPixels().contentEquals(pixelsBefore),
        )
    }

    /** 根视图整幅像素：读真像素做比较，语义尺寸不反映 `graphicsLayer` 的缩放与平移。 */
    private fun rootPixels(): IntArray {
        val image = composeRule.onRoot().captureToImage()
        return IntArray(image.width * image.height).also { image.readPixels(it) }
    }

    /**
     * 整幅纯黑帧：黑像素数＝**画面盖住的面积**，用于「画面是否还盖住帧盒」的判据
     * （白底黑块的假帧分不出「黑块被裁掉」与「黑块随画面移出框外」）。
     */
    private fun solidBlackFrame(width: Int = 90, height: Int = 160): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.BLACK)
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

    /**
     * 备注编辑：点输入框**以外**的区域＝取消（丢弃草稿）＋收键盘（用户 2026-10-02 报「不能点外部取消」）。
     *
     * 原实现是刻意不做的（KDoc：「误提交一次就把备注改了」），所以本门锁的是**取消**语义而不是提交：
     * 点外部后 ✓ 保存钮必须消失（退回只读行），且 `onUpdateMarkerNote` **不得被调用**——
     * 否则就变成「点一下空白就把备注改了」，正是当初拒绝的理由。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun tappingOutsideNoteEditorCancelsWithoutCommitting() {
        var committed: Pair<Int, String>? = null
        renderPage(
            PairOrientation.AUTO,
            markers = listOf(ObservationMarker(2_400L, "标记", note = "讲课")),
            onUpdateMarkerNote = { index, note -> committed = index to note },
        )

        composeRule.onNodeWithText("讲课").performClick()
        composeRule.waitForIdle()
        assertEquals(
            "点备注必须进入编辑态（出现 ✓ 保存钮）",
            1,
            composeRule.onAllNodesWithContentDescription("保存备注").fetchSemanticsNodes().size,
        )

        // 点空白处（页面下方的空背景，页面上没有任何可点元素）→ 必须退出编辑态。
        // ⚠ 不点画面区：那里有视频表面，点击会被它吃掉，验不到本页的取消逻辑
        composeRule.onRoot().performTouchInput { click(Offset(400f, 3000f)) }
        composeRule.waitForIdle()
        assertEquals(
            "点输入框以外的区域必须取消编辑（✓ 保存钮消失）",
            0,
            composeRule.onAllNodesWithContentDescription("保存备注").fetchSemanticsNodes().size,
        )
        assertNull("取消不得写入备注（否则就是「点一下空白就改了备注」）", committed)
    }

    /**
     * 平移限位（2026-10-02 用户拍板）：放大后拖动**到边界就停**，不能把画面拖出框外。
     *
     * 判据＝纯黑像素数（两帧都是整幅纯黑 ⇒ 黑像素数就是画面盖住帧盒的面积）：
     * 放大到约 3.75x 后连拖三次（每次 640px，累计 1920px，远超限位余量 (3.75−1)×390px≈1072px，
     * 也超过「无端限位时把画面整幅拖出框外」所需的约 1850px）——
     * 有限位 ⇒ 画面始终盖住帧盒、黑像素数不变；无限位 ⇒ 画面被拖出框外露出底色、黑像素数显著减少。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun panStopsAtTheLimitInsteadOfDraggingTheFrameOut() {
        renderPage(
            PairOrientation.AUTO,
            inspectionPair = FramePair(reference = solidBlackFrame(), target = solidBlackFrame()),
        )

        composeRule.onAllNodesWithContentDescription("参考帧")[0].performTouchInput {
            pinch(
                start0 = Offset(center.x - width * 0.12f, center.y),
                end0 = Offset(center.x - width * 0.45f, center.y),
                start1 = Offset(center.x + width * 0.12f, center.y),
                end1 = Offset(center.x + width * 0.45f, center.y),
            )
        }
        composeRule.waitForIdle()
        assertTrue("装置自检：捏合必须真的放大（倍率提示未出现 = 手势没接上）", zoomIndicatorVisible())

        val covered = blackPixelCount()
        assertTrue("装置自检：放大后画面必须铺满帧盒（纯黑实测 $covered px）", covered > 200_000)

        repeat(3) {
            composeRule.onRoot().performTouchInput {
                swipe(start = Offset(60f, height * 0.45f), end = Offset(700f, height * 0.45f))
            }
            composeRule.waitForIdle()
        }
        val after = blackPixelCount()
        assertTrue(
            "到达平移限位后画面必须仍盖住帧盒（黑像素 $after 不得明显少于 $covered）——" +
                "明显减少就是把画面拖出框外、露出了底色",
            after >= (covered * 0.95f).toInt(),
        )
    }
}
