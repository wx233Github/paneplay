package com.paneplay.feature.compare

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.ui.AspectRatioFrameLayout
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.paneplay.analysis.NormalizedRoi
import com.paneplay.feature.player.PlayPauseCapsule
import com.paneplay.playback.BufferingIndicatorPolicy
import com.paneplay.playback.GestureZone
import com.paneplay.playback.GestureZonePolicy
import com.paneplay.playback.PerformanceSessionState
import com.paneplay.playback.PlaybackTelemetry
import com.paneplay.playback.SourceRole
import com.paneplay.playback.SyncTelemetry
import com.paneplay.ui.glass.paneGlassRecorder
import com.paneplay.ui.theme.MediaTokens
import com.paneplay.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay

@Composable
internal fun SharedComparisonSurface(
    videos: List<CompareVideo>,
    isSeeking: Boolean,
    displayMode: ComparisonDisplayMode,
    inspectionMode: InspectionMode?,
    inspectionPair: com.paneplay.analysis.FramePair? = null,
    /** 并排对比是否上下排列。只有检查页会传 true；工作区是逐路分格，不涉及两帧摆放 */
    pairStacked: Boolean = false,
    overlayOpacity: Long,
    blinkIntervalMs: Long,
    isVideoOverlayEnabled: Boolean,
    performanceOverlayEnabled: Boolean,
    performanceStates: Map<String, PerformanceSessionState>,
    readyStates: Map<String, Boolean>,
    playbackTelemetry: Map<String, PlaybackTelemetry>,
    syncTelemetry: Map<String, SyncTelemetry>,
    blockedStates: Map<String, String>,
    offsetsMs: Map<String, Long>,
    onReferenceSourceChange: (String) -> Unit,
    onRoleChange: (String, SourceRole) -> Unit,
    onOffsetChange: (String, Long) -> Unit,
    analysisTargetSource: String?,
    onReplaceSource: (String) -> Unit = {},
    /** 单路控件集。**不带默认值**：带默认值会让中间层漏传静默回落（本项目 gestures 漏传六轮）。 */
    controls: PerVideoControls,
    gestures: com.paneplay.playback.GestureSettings,
    resizeMode: Int,
    onResizeModeChange: (Int) -> Unit = {},
    onReloadSource: (String) -> Unit = {},
    contentScrollable: Boolean = true,
    /** 滚动布局内容的底部内缩（工具条胶囊化后传入胶囊脚位：滚到底时胶囊落进空档） */
    contentBottomInset: androidx.compose.ui.unit.Dp = 0.dp,
) {
    if (videos.isEmpty()) return
    // 检查页 BLINK 且 pair 已就绪时走冻结帧交替（对比层），不走路画面闪烁
    val inspectionBlinkActive = inspectionMode == InspectionMode.BLINK && inspectionPair != null
    if (inspectionMode == InspectionMode.BLINK && videos.size == 2 && !inspectionBlinkActive) {
        LiveBlinkComparisonSurface(
            videos = videos,
            blinkIntervalMs = blinkIntervalMs,
            overlayOpacity = overlayOpacity,
            isSeeking = isSeeking,
            isVideoOverlayEnabled = isVideoOverlayEnabled,
            performanceOverlayEnabled = performanceOverlayEnabled,
            performanceStates = performanceStates,
            readyStates = readyStates,
            playbackTelemetry = playbackTelemetry,
            syncTelemetry = syncTelemetry,
            blockedStates = blockedStates,
            offsetsMs = offsetsMs,
            onReferenceSourceChange = onReferenceSourceChange,
            onRoleChange = onRoleChange,
            onOffsetChange = onOffsetChange,
            analysisTargetSource = analysisTargetSource,
            onReplaceSource = onReplaceSource,
            controls = controls,
            gestures = gestures,
            resizeMode = resizeMode,
            onResizeModeChange = onResizeModeChange,
            onReloadSource = onReloadSource,
        )
        return
    }
    if (displayMode == ComparisonDisplayMode.SAME_CANVAS || displayMode == ComparisonDisplayMode.SAME_CANVAS_FULL) {
        CroppedComparisonSurface(
            videos = videos,
            isSeeking = isSeeking,
            inspectionMode = inspectionMode,
            fullFrame = displayMode == ComparisonDisplayMode.SAME_CANVAS_FULL,
            inspectionPair = inspectionPair,
            overlayOpacity = overlayOpacity,
            blinkIntervalMs = blinkIntervalMs,
            isVideoOverlayEnabled = isVideoOverlayEnabled,
            performanceOverlayEnabled = performanceOverlayEnabled,
            performanceStates = performanceStates,
            readyStates = readyStates,
            playbackTelemetry = playbackTelemetry,
            syncTelemetry = syncTelemetry,
            blockedStates = blockedStates,
            offsetsMs = offsetsMs,
            onReferenceSourceChange = onReferenceSourceChange,
            onRoleChange = onRoleChange,
            onOffsetChange = onOffsetChange,
            analysisTargetSource = analysisTargetSource,
            onReplaceSource = onReplaceSource,
            controls = controls,
            gestures = gestures,
        )
    } else if (displayMode == ComparisonDisplayMode.COMPACT) {
        CompactComparisonSurface(
            videos = videos,
            isSeeking = isSeeking,
            inspectionMode = inspectionMode,
            inspectionPair = inspectionPair,
            overlayOpacity = overlayOpacity,
            blinkIntervalMs = blinkIntervalMs,
            isVideoOverlayEnabled = isVideoOverlayEnabled,
            performanceOverlayEnabled = performanceOverlayEnabled,
            performanceStates = performanceStates,
            readyStates = readyStates,
            playbackTelemetry = playbackTelemetry,
            syncTelemetry = syncTelemetry,
            blockedStates = blockedStates,
            offsetsMs = offsetsMs,
            onReferenceSourceChange = onReferenceSourceChange,
            onRoleChange = onRoleChange,
            onOffsetChange = onOffsetChange,
            analysisTargetSource = analysisTargetSource,
            onReplaceSource = onReplaceSource,
            controls = controls,
            gestures = gestures,
            resizeMode = resizeMode,
            onResizeModeChange = onResizeModeChange,
            onReloadSource = onReloadSource,
        )
    } else {
        SplitComparisonSurface(
            videos = videos,
            isSeeking = isSeeking,
            inspectionMode = inspectionMode,
            inspectionPair = inspectionPair,
            pairStacked = pairStacked,
            overlayOpacity = overlayOpacity,
            blinkIntervalMs = blinkIntervalMs,
            isVideoOverlayEnabled = isVideoOverlayEnabled,
            performanceOverlayEnabled = performanceOverlayEnabled,
            performanceStates = performanceStates,
            readyStates = readyStates,
            playbackTelemetry = playbackTelemetry,
            syncTelemetry = syncTelemetry,
            blockedStates = blockedStates,
            offsetsMs = offsetsMs,
            onReferenceSourceChange = onReferenceSourceChange,
            onRoleChange = onRoleChange,
            onOffsetChange = onOffsetChange,
            analysisTargetSource = analysisTargetSource,
            onReplaceSource = onReplaceSource,
            controls = controls,
            gestures = gestures,
            resizeMode = resizeMode,
            onResizeModeChange = onResizeModeChange,
            onReloadSource = onReloadSource,
            contentScrollable = contentScrollable,
            contentBottomInset = contentBottomInset,
        )
    }
}

@Composable
private fun LiveBlinkComparisonSurface(
    videos: List<CompareVideo>,
    blinkIntervalMs: Long,
    overlayOpacity: Long,
    isSeeking: Boolean,
    isVideoOverlayEnabled: Boolean,
    performanceOverlayEnabled: Boolean,
    performanceStates: Map<String, PerformanceSessionState>,
    readyStates: Map<String, Boolean>,
    playbackTelemetry: Map<String, PlaybackTelemetry>,
    syncTelemetry: Map<String, SyncTelemetry>,
    blockedStates: Map<String, String>,
    offsetsMs: Map<String, Long>,
    onReferenceSourceChange: (String) -> Unit,
    onRoleChange: (String, SourceRole) -> Unit,
    onOffsetChange: (String, Long) -> Unit,
    analysisTargetSource: String?,
    onReplaceSource: (String) -> Unit,
    controls: PerVideoControls,
    gestures: com.paneplay.playback.GestureSettings,
    resizeMode: Int,
    onResizeModeChange: (Int) -> Unit = {},
    onReloadSource: (String) -> Unit = {},
) {
    var shownIndex by remember(videos.map { it.id }) { mutableStateOf(0) }
    LaunchedEffect(videos.map { it.id }, blinkIntervalMs) {
        while (true) {
            delay(blinkIntervalMs.coerceAtLeast(100L))
            shownIndex = 1 - shownIndex
        }
    }
    val video = videos[shownIndex]
    val isTarget = video.id == analysisTargetSource
    VideoPane(
        video = video,
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
        onReferenceSourceChange = onReferenceSourceChange,
        onRoleChange = onRoleChange,
        offsetMs = offsetsMs[video.id] ?: 0L,
        onOffsetChange = onOffsetChange,
        isSeeking = isSeeking,
        isGrid = false,
        onReplaceSource = onReplaceSource,
        controls = controls,
        gestures = gestures,
        resizeMode = resizeMode,
        onResizeModeChange = onResizeModeChange,
        onReloadSource = onReloadSource,
        isVideoOverlayEnabled = isVideoOverlayEnabled,
        errorMessage = playbackTelemetry[video.id]?.errorMessage,
        performanceOverlayEnabled = performanceOverlayEnabled,
        performanceState = performanceStates[video.id],
        isReady = readyStates[video.id] == true,
        blockedMessage = blockedStates[video.id],
        telemetry = playbackTelemetry[video.id] ?: PlaybackTelemetry(),
        syncTelemetry = syncTelemetry[video.id] ?: SyncTelemetry(),
        inspectionOverlayOpacity = overlayOpacity,
        inspectionBlinkIntervalMs = blinkIntervalMs,
    )
}

/**
 * 可换序的分格容器：**所有 pane 同父、组合顺序按身份固定、显示序只体现在落点坐标**。
 *
 * 为什么不能用 `FlowRow`（已实测踩过）：`FlowRow` 测量时会向子项索取 **intrinsic** 尺寸，
 * 而 `VideoPane` 内含 `BoxWithConstraints`（SubcomposeLayout）→ 渲染即抛
 * `IllegalStateException: Asking for intrinsic measurements of SubcomposeLayout layouts is not supported`。
 * 自定义 `Layout` 用显式 `Constraints` 测量，永不触发 intrinsic。
 *
 * 为什么不能沿用原 `Column > Row > { video }` 嵌套：跨行换序会让 pane **换父容器**
 * → Compose 销毁重建该 View → 视频表面销毁 → 纯黑 80~150ms（`docs/rules-playback.md`）。
 * 本组件下换序只是 `placeRelative` 参数变化，View 实例全程复用（门 `VideoReorderSurfaceStabilityTest` 守）。
 *
 * [keys] 是**显示序**的身份列表；组合顺序按 [keys] 排序后的稳定次序建立，
 * 使同一身份在两次组合里总是落在同一个子槽位（配合 `key` 保证节点复用）。
 */
@Composable
private fun ReorderablePaneGrid(
    keys: List<String>,
    cols: Int,
    gap: androidx.compose.ui.unit.Dp,
    rowHeight: androidx.compose.ui.unit.Dp?,
    fillHeight: Boolean,
    pane: @Composable (String) -> Unit,
) {
    // 组合顺序按身份序号排序（与显示序无关）→ 换序不改变子节点顺序，只改落点
    val compositionOrder = keys.sortedBy { it.substringAfterLast('-').toIntOrNull() ?: Int.MAX_VALUE }
    val slotOf = keys.withIndex().associate { (slot, id) -> id to slot }
    val density = LocalDensity.current
    Layout(
        modifier = if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
        content = {
            compositionOrder.forEach { id ->
                key(id) { pane(id) }
            }
        },
    ) { measurables, constraints ->
        val gapPx = with(density) { gap.roundToPx() }
        val columns = cols.coerceAtLeast(1)
        val rows = ((measurables.size + columns - 1) / columns).coerceAtLeast(1)
        val itemW = ((constraints.maxWidth - gapPx * (columns - 1)) / columns).coerceAtLeast(0)
        val fixedRowH = rowHeight?.let { with(density) { it.roundToPx() } }
        val placeables = measurables.map { m ->
            if (fixedRowH != null) m.measure(Constraints.fixed(itemW, fixedRowH))
            else m.measure(Constraints.fixedWidth(itemW))
        }
        // 行高按**显示格位**聚合（组合序 ≠ 显示序，不能按下标聚合）
        val rowHeights = IntArray(rows)
        placeables.forEachIndexed { childIndex, p ->
            val id = compositionOrder.getOrNull(childIndex) ?: return@forEachIndexed
            val slot = slotOf[id] ?: return@forEachIndexed
            val r = slot / columns
            if (r in 0 until rows) rowHeights[r] = maxOf(rowHeights[r], p.height)
        }
        val contentH = rowHeights.sum() + gapPx * (rows - 1)
        val layoutH = if (fillHeight && constraints.hasBoundedHeight) constraints.maxHeight else contentH
        layout(constraints.maxWidth, layoutH) {
            placeables.forEachIndexed { childIndex, placeable ->
                val id = compositionOrder.getOrNull(childIndex) ?: return@forEachIndexed
                val slot = slotOf[id] ?: return@forEachIndexed
                var y = 0
                for (r in 0 until (slot / columns)) y += rowHeights[r] + gapPx
                placeable.placeRelative((slot % columns) * (itemW + gapPx), y)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SplitComparisonSurface(
    videos: List<CompareVideo>,
    isSeeking: Boolean,
    inspectionMode: InspectionMode?,
    inspectionPair: com.paneplay.analysis.FramePair? = null,
    /** 并排对比是否上下排列（决定帧盒高度按两行算，见 `pairLayerHeight`） */
    pairStacked: Boolean,
    overlayOpacity: Long,
    blinkIntervalMs: Long,
    isVideoOverlayEnabled: Boolean,
    performanceOverlayEnabled: Boolean,
    performanceStates: Map<String, PerformanceSessionState>,
    readyStates: Map<String, Boolean>,
    playbackTelemetry: Map<String, PlaybackTelemetry>,
    syncTelemetry: Map<String, SyncTelemetry>,
    blockedStates: Map<String, String>,
    offsetsMs: Map<String, Long>,
    onReferenceSourceChange: (String) -> Unit,
    onRoleChange: (String, SourceRole) -> Unit,
    onOffsetChange: (String, Long) -> Unit,
    analysisTargetSource: String?,
    onReplaceSource: (String) -> Unit,
    controls: PerVideoControls,
    gestures: com.paneplay.playback.GestureSettings,
    resizeMode: Int,
    onResizeModeChange: (Int) -> Unit = {},
    onReloadSource: (String) -> Unit = {},
    contentScrollable: Boolean = true,
    contentBottomInset: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val width = LocalConfiguration.current.screenWidthDp
    val height = LocalConfiguration.current.screenHeightDp
    val shortLandscape = width > height && height <= 600
    // 短横屏 = 自适应网格固定舞台：按容器长宽比选列数（2路→两列/3路→2×2占3格/4路→2×2），
    // 最大化每路 16:9 画面；不滚动、有界均分。竖屏/宽屏保持原规则
    val stageCols = if (shortLandscape) {
        ComparisonDisplayGeometry.adaptiveGrid(videos.size, width.toFloat(), height.toFloat()).first
    } else {
        0
    }
    // 固定舞台只在**本表面自己负责滚动**时才可用：外层若已有 verticalScroll（检查页
    // contentScrollable=false），这里拿到的高度约束就是无界的，`BoxWithConstraints.fillMaxSize`
    // 的 maxHeight 变成 Infinity → rowHeight=Infinity → roundToPx() 溢出
    // `Constraints.fixed(itemW, Int.MAX_VALUE)` 直接抛 IllegalArgumentException（2026-10-01
    // 新增的检查页横屏出图门复现）。降级为内容高（单列、不拉伸）即正确行为。
    val fixedStage = stageCols > 0 && contentScrollable
    // 列数：固定舞台按自适应网格；短横屏单行；宽屏两列；竖屏单列。
    // 原实现用 `videos.chunked(列数)` 切行 + 嵌套 Row 承载，**跨行换序会让 pane 换父容器**
    // → View 重建 → 表面销毁（纯黑 80~150ms，见 docs/rules-playback.md）。
    // 现改为单一 ReorderablePaneGrid（所有 pane 同父、组合顺序按身份固定、只改 place 坐标）。
    val cols = when {
        fixedStage -> stageCols
        shortLandscape -> videos.size.coerceAtLeast(1)
        // 宽屏桌面：基准 video-grid 两列
        width >= 600 -> 2
        else -> 1
    }
    val scrollModifier = if (!fixedStage && contentScrollable) {
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(bottom = contentBottomInset)
    } else {
        // 检查页整页已有 verticalScroll，再套一层会拿到无限高约束直接崩（真机 crash_1）
        Modifier.fillMaxWidth()
    }
    // 横屏单行（如 3 路）内容低于舞台：套居中容器消除贴顶大留白；
    // 画面超舞台时（如 1 路）居中对称裁切与贴顶底裁等价，可接受
    val centered = shortLandscape && !fixedStage
    // 短横屏/舞台不再需要显式补位空格：网格按「每列固定宽」放置，末行不足一行时
    // 剩余格子自然留空（原实现是给「本行只有 1 路」补一个 weight(1f) 空 Box）。
    val rowCount = if (cols > 0) (videos.size + cols - 1) / cols else 1
    val paneGrid: @Composable (androidx.compose.ui.unit.Dp?) -> Unit = { rowHeight ->
        ReorderablePaneGrid(
            keys = videos.map { it.id },
            cols = cols,
            gap = 8.dp,
            rowHeight = rowHeight,
            fillHeight = fixedStage,
        ) { paneKey ->
            val video = videos.firstOrNull { it.id == paneKey } ?: return@ReorderablePaneGrid
            val isTarget = video.id == analysisTargetSource
            VideoPane(
                video = video,
                modifier = Modifier.fillMaxWidth(),
                onReferenceSourceChange = onReferenceSourceChange,
                onRoleChange = onRoleChange,
                offsetMs = offsetsMs[video.id] ?: 0L,
                onOffsetChange = onOffsetChange,
                isSeeking = isSeeking,
                isGrid = videos.size > 2,
                onReplaceSource = onReplaceSource,
                controls = controls,
                gestures = gestures,
                resizeMode = resizeMode,
                onResizeModeChange = onResizeModeChange,
                onReloadSource = onReloadSource,
                isVideoOverlayEnabled = isVideoOverlayEnabled,
                transientSurface = inspectionMode != null,
                isInspectionTarget = isTarget && inspectionMode != null,
                inspectionMode = if (isTarget) inspectionMode else null,
                inspectionPair = if (isTarget) inspectionPair else null,
                inspectionOverlayOpacity = overlayOpacity,
                inspectionBlinkIntervalMs = blinkIntervalMs,
                pairStacked = pairStacked,
                errorMessage = playbackTelemetry[video.id]?.errorMessage,
                performanceOverlayEnabled = performanceOverlayEnabled,
                performanceState = performanceStates[video.id],
                isReady = readyStates[video.id] == true,
                blockedMessage = blockedStates[video.id],
                telemetry = playbackTelemetry[video.id] ?: PlaybackTelemetry(),
                syncTelemetry = syncTelemetry[video.id] ?: SyncTelemetry(),
                stretch = fixedStage,
            )
        }
    }
    val splitContent: @Composable () -> Unit = {
        if (fixedStage) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val rowHeight = ((maxHeight - 8.dp * (rowCount - 1).coerceAtLeast(0)) / rowCount)
                    .coerceAtLeast(1.dp)
                paneGrid(rowHeight)
            }
        } else {
            // 外层 Column 只为挂滚动（行间距由网格自己算）
            Column(modifier = scrollModifier) { paneGrid(null) }
        }
    }
    if (centered) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { splitContent() }
    } else {
        splitContent()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactComparisonSurface(
    videos: List<CompareVideo>,
    isSeeking: Boolean,
    inspectionMode: InspectionMode?,
    inspectionPair: com.paneplay.analysis.FramePair? = null,
    overlayOpacity: Long,
    blinkIntervalMs: Long,
    isVideoOverlayEnabled: Boolean,
    performanceOverlayEnabled: Boolean,
    performanceStates: Map<String, PerformanceSessionState>,
    readyStates: Map<String, Boolean>,
    playbackTelemetry: Map<String, PlaybackTelemetry>,
    syncTelemetry: Map<String, SyncTelemetry>,
    blockedStates: Map<String, String>,
    offsetsMs: Map<String, Long>,
    onReferenceSourceChange: (String) -> Unit,
    onRoleChange: (String, SourceRole) -> Unit,
    onOffsetChange: (String, Long) -> Unit,
    analysisTargetSource: String?,
    onReplaceSource: (String) -> Unit,
    controls: PerVideoControls,
    gestures: com.paneplay.playback.GestureSettings,
    resizeMode: Int,
    onResizeModeChange: (Int) -> Unit = {},
    onReloadSource: (String) -> Unit = {},
) {
    // 短横屏或宽屏：4 路 compact 均 2×2（基准 video-grid repeat(2)）
    val landscape = run {
        val w = LocalConfiguration.current.screenWidthDp
        val h = LocalConfiguration.current.screenHeightDp
        (w > h && h <= 600) || w >= 600
    }
    val pane: @Composable (CompareVideo, Modifier) -> Unit = { video, modifier ->
        val isTarget = video.id == analysisTargetSource
        VideoPane(
            video = video,
            modifier = modifier,
            onReferenceSourceChange = onReferenceSourceChange,
            onRoleChange = onRoleChange,
            offsetMs = offsetsMs[video.id] ?: 0L,
            onOffsetChange = onOffsetChange,
            isSeeking = isSeeking,
            isGrid = videos.size > 2,
            onReplaceSource = onReplaceSource,
            controls = controls,
            gestures = gestures,
            resizeMode = resizeMode,
            onResizeModeChange = onResizeModeChange,
            onReloadSource = onReloadSource,
            isVideoOverlayEnabled = isVideoOverlayEnabled,
            transientSurface = inspectionMode != null,
            isInspectionTarget = isTarget && inspectionMode != null,
            inspectionMode = if (isTarget) inspectionMode else null,
            inspectionPair = if (isTarget) inspectionPair else null,
            inspectionOverlayOpacity = overlayOpacity,
            inspectionBlinkIntervalMs = blinkIntervalMs,
            errorMessage = playbackTelemetry[video.id]?.errorMessage,
            performanceOverlayEnabled = performanceOverlayEnabled,
            performanceState = performanceStates[video.id],
            isReady = readyStates[video.id] == true,
            blockedMessage = blockedStates[video.id],
            telemetry = playbackTelemetry[video.id] ?: PlaybackTelemetry(),
            syncTelemetry = syncTelemetry[video.id] ?: SyncTelemetry(),
            stretch = true,
        )
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // 与 SplitComparisonSurface 同源：4 路横屏 2×2 以及逐路单列都必须让所有 pane 同父，
        // 否则换序会换父容器 → View 重建 → 表面销毁（黑 80~150ms）。
        val compactCols = if (landscape && videos.size == 4) 2 else 1
        val compactRows = ((videos.size + compactCols - 1) / compactCols).coerceAtLeast(1)
        // 每行高度自己算：网格不做行高均分；无界高（检查页整页滚动）时保持 wrap-content
        val rowHeight = if (maxHeight.value.isInfinite()) null
        else ((maxHeight - 4.dp * (compactRows - 1).coerceAtLeast(0)) / compactRows).coerceAtLeast(1.dp)
        ReorderablePaneGrid(
            keys = videos.map { it.id },
            cols = compactCols,
            gap = 4.dp,
            rowHeight = rowHeight,
            fillHeight = !maxHeight.value.isInfinite(),
        ) { paneKey ->
            val video = videos.firstOrNull { it.id == paneKey } ?: return@ReorderablePaneGrid
            pane(video, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun CroppedComparisonSurface(
    videos: List<CompareVideo>,
    isSeeking: Boolean,
    inspectionMode: InspectionMode?,
    inspectionPair: com.paneplay.analysis.FramePair? = null,
    overlayOpacity: Long,
    blinkIntervalMs: Long,
    isVideoOverlayEnabled: Boolean,
    performanceOverlayEnabled: Boolean,
    performanceStates: Map<String, PerformanceSessionState>,
    readyStates: Map<String, Boolean>,
    playbackTelemetry: Map<String, PlaybackTelemetry>,
    syncTelemetry: Map<String, SyncTelemetry>,
    blockedStates: Map<String, String>,
    offsetsMs: Map<String, Long>,
    onReferenceSourceChange: (String) -> Unit,
    onRoleChange: (String, SourceRole) -> Unit,
    onOffsetChange: (String, Long) -> Unit,
    analysisTargetSource: String?,
    onReplaceSource: (String) -> Unit,
    controls: PerVideoControls,
    gestures: com.paneplay.playback.GestureSettings,
    fullFrame: Boolean = false,
) {
    // 选中的是**身份**而不是格位：拖动排序后「选中的那一路」必须还是原来那路，
    // 用下标记会漂到别人身上（选中态/控制层跟着错位）。
    var selectedId by remember(videos.map { it.id }) { mutableStateOf(videos.firstOrNull()?.id) }
    // 裁剪模式选中路的轻量控制可见性：点击选路即显示，再点同路隐藏，播放中自动隐藏
    var zoneControlsVisible by remember(videos.map { it.id }) { mutableStateOf(false) }
    // 控件齐全档（用户 2026-10-04 拍板）的续显计时：步进与长按期间不收起（与逐路同一条规则）；
    // 倍速菜单开合只记当前那一格
    var zoneControlsTick by remember(videos.map { it.id }) { mutableStateOf(0) }
    var zonePressingActive by remember(videos.map { it.id }) { mutableStateOf(false) }
    var zoneSpeedMenuFor by remember(videos.map { it.id }) { mutableStateOf<String?>(null) }
    // 手势提示的刷新 tick：GestureFlashLifetime 的 text 不是 Compose 状态，靠它驱动重组
    var zoneFlashTick by remember(videos.map { it.id }) { mutableStateOf(0) }
    val reducedMotion = rememberReducedMotion()
    // 播放态不是可观察状态（宿主给的是 coordinator 查询）：本档必须自己轮询，
    // 否则「起播 3 秒后自动收起」等不到 key 变化、永不触发（真机复测：播放中控制层一直不隐藏）。
    var zonePlayingNow by remember(videos.map { it.id }) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(selectedId) {
        while (true) {
            zonePlayingNow = controls.isSourcePlaying(selectedId ?: "")
            kotlinx.coroutines.delay(400L)
        }
    }
    androidx.compose.runtime.LaunchedEffect(zonePlayingNow, selectedId, zoneControlsTick) {
        if (zonePlayingNow && !zonePressingActive) {
            kotlinx.coroutines.delay(3_000L)
            zoneControlsVisible = false
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // 整帧模式：按容器长宽比自适应排布（最大化每路 16:9 画面，不拉伸）；
        // 裁剪模式：固定切片区域（每格是复合画布对应切片，语义不同不适用自适应）
        val regions = if (fullFrame) {
            ComparisonDisplayGeometry.adaptiveRegions(videos.size, maxWidth.value, maxHeight.value)
        } else {
            ComparisonDisplayGeometry.regions(videos.size)
        }
        // 画布尺寸按模式区分：
        // 裁剪模式每格是视频按比例切片，cropMatrix 用独立 x/y 缩放铺满格子——
        // 画布长宽比 ≠ 视频(16:9)时切片被拉伸/黑条。画布必须维持 16:9（contain 最大化：
        // 受限则收窄/限高并居中），与视频等比才不变形。
        // 整帧模式每格 FIT 等比本身不拉伸；但横屏铺满后自适应网格排布下格子非 16:9，
        // 16:9 视频 FIT 进出现中间黑条——横屏整帧同裁剪强制 16:9 contain；竖屏整帧保持铺满。
        val availWpx = maxWidth
        val availHpx = if (maxHeight != androidx.compose.ui.unit.Dp.Infinity) maxHeight
        else androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp
        // 横屏 = 宽 > 高；竖屏（窄高）整帧铺满显近两倍画面，横屏才受黑条困扰
        val isWide = availWpx > availHpx
        // 标识分档（用户 2026-10-04 拍板）：**切片恒单行**「分辨率 · 漂移」；**整帧按屏幕方向**——
        // 竖屏整帧保留完整标识（每格是整屏宽的横条，徽章+性能条两行也放得下），横屏整帧收成单行。
        // 判据复用本处的 isWide（与「横屏整帧才强制 16:9」同一口径），不再另算一份方向判定。
        val compactOverlay = !fullFrame || isWide
        // 「更多设置」⋮（用户 2026-10-04 拍板：「④⑤ 去掉 ⋮ 改成在手机上隐藏，其他平台正常显示」）：
        // 手机档不渲染，平板/大屏照常显示。判据与项目其他「手机」判定同一口径（smallestScreenWidthDp < 600，
        // 与项目库恒竖屏那条一致），不另立第二套分档。
        val isPhone = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp < 600
        val canvasSize = if (!fullFrame || isWide) {
            // 16:9 contain：宽度受限取宽、高度受限取高，居中
            val wByH = availHpx * 16f / 9f
            val w = minOf(availWpx, wByH)
            val h = w * 9f / 16f
            w to h
        } else {
            availWpx to availHpx
        }
        val canvasWidth = canvasSize.first
        val canvasHeight2 = maxOf(1.dp, canvasSize.second)
        // 16:9 contain 后画布可能比可用空间窄/矮（横屏宽画布收窄、受高限制）→ 包一层居中容器
        Box(
            Modifier.fillMaxWidth().height(availHpx),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.width(canvasWidth).height(canvasHeight2)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer),
            ) {
                videos.forEachIndexed { index, video ->
                    val region = regions.getOrNull(index) ?: return@forEachIndexed
                    val isTarget = video.id == analysisTargetSource
                    val isSelected = video.id == selectedId
                    // key 按身份：换序时节点跟着身份走。若按格位（forEachIndexed 的 index）承载，
                    // 拖动排序后同一格会换成另一路 → `AndroidView.update` 里被换上不同 player
                    // = 重绑表面 = 黑帧（docs/design-log.md「2026-09-25 播放页调整视频排序」）。
                    key(video.id) {
                        // 本格的手势提示生命周期：裁剪档暂不画提示浮层（见下方 onFlashDuringGesture 说明），
                        // 但拖动块的收尾计时要有归属，故仍按格持有。
                        val zoneFlashClock = LocalGestureFlashClock.current
                        val zoneFlashLifetime = remember(video.id) { GestureFlashLifetime(clock = zoneFlashClock) }
                        // 播放键与提示胶囊都按格高自适应（用户第 4 步：控件不得超出画面边界）
                        val zoneKeySize = (canvasHeight2 * region.height * 0.3f).coerceIn(28.dp, 50.dp)
                        val zoneShort = (canvasHeight2 * region.height) < 140.dp
                        // 提示的配套回收：与逐路同一份驱动器（缺了它提示永不消失；曾因还原错备份丢过一次）
                        GestureFlashRecycler(zoneFlashLifetime, zoneFlashTick) { zoneFlashTick++ }
                        // 本格在窗口中的原点 + 进度条矩形：拖动时出「预览帧」浮层（与逐路同一份组件）
                        var zoneOrigin by remember(video.id) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
                        var zoneTrackBounds by remember(video.id) { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
                        // 双击中间格的播放/暂停提示（与播放页共用 `PlayPauseCapsule`）：
                        // 序号自增 = 再弹一次，`paused` 取动作**前**的播放态
                        var zonePlayCapsuleSeq by remember(video.id) { mutableIntStateOf(0) }
                        var zonePlayCapsulePaused by remember(video.id) { mutableStateOf(false) }
                        // 本格的采样源（只录这一格画面）与滑块条档位：供格内音量条做玻璃。
                        // 不能复用页面级 backdrop —— 音量条在本格录制容器内部，采样外层会采到自己上一帧。
                        val zoneGlassBackdrop = rememberLayerBackdrop()
                        val zoneSliderGlassMode = LocalSliderGlassMode.current
                        Box(
                            Modifier
                                .offset(canvasWidth * region.left, canvasHeight2 * region.top)
                                .width(canvasWidth * region.width)
                                .height(canvasHeight2 * region.height)
                                .onGloballyPositioned { zoneOrigin = it.positionInWindow() }
                                // 单指拖动＝竖滑音量/亮度、横滑进退（与逐路同一份实现；用户 2026-10-04 拍板
                                // 「五布局全功能」，纵向手势优先的裁定只影响滚动布局的滚动让位，这一档照常接管拖动）。
                                .then(
                                    paneDragGestures(
                                        video = video,
                                        controls = controls,
                                        gestures = gestures,
                                        // 本档没有捏合缩放：切片是画布级裁剪，缩放不属于这一档
                                        zoomed = false,
                                        // 多指分流只服务捏合，本档没有捏合
                                        multiTouchActive = false,
                                        flashLifetime = zoneFlashLifetime,
                                        onFlashTick = { zoneFlashTick++ },
                                        // 手势提示胶囊在裁剪档同样显示（用户 2026-10-04 第 1 步）：写文案 + 递增 tick 驱动重组
                                        onFlashDuringGesture = { zoneFlashLifetime.showDuringGesture(it); zoneFlashTick++ },
                                    ),
                                )
                                .pointerInput(video.id, isSelected, gestures) {
                                    detectTapGestures(
                                        onTap = {
                                            // 点同一路在显示/隐藏间切换，点其他路切到该路并显示
                                            val alreadySelected = video.id == selectedId
                                            selectedId = video.id
                                            zoneControlsVisible = if (alreadySelected) !zoneControlsVisible else true
                                        },
                                        onDoubleTap = { offset ->
                                            // 与「滚动 / 同屏」同一套语义（用户 2026-11-08 定「甲」：直接挂在
                                            // 这个 detectTapGestures 上，代价是单击要等双击判定窗口）：
                                            // 左/右 1/3 进退、中 1/3 播放暂停，都受设置页手势分组的开关控制。
                                            // 同步档里 `onSourceSeekCommit` 会以被点这一路为锚换算整条逻辑轴，
                                            // 所以只给这一路发起也不会破同步。
                                            when (GestureZonePolicy.zoneOf(offset.x, size.width.toFloat())) {
                                                GestureZone.LEFT -> if (gestures.doubleTapSeekEnabled) {
                                                    val base = controls.sourcePositionMs(video.id)
                                                    controls.onSourceSeekCommit(
                                                        video.id,
                                                        (base - gestures.doubleTapSeekMs).coerceAtLeast(0L),
                                                    )
                                                    zoneFlashLifetime.showOnce("◂◂ ${gestures.doubleTapSeekMs / 1000} 秒")
                                                    zoneFlashTick++
                                                }
                                                GestureZone.RIGHT -> if (gestures.doubleTapSeekEnabled) {
                                                    val base = controls.sourcePositionMs(video.id)
                                                    val duration = controls.sourceDurationMs(video.id)
                                                    controls.onSourceSeekCommit(
                                                        video.id,
                                                        (base + gestures.doubleTapSeekMs)
                                                            .coerceIn(0L, duration.coerceAtLeast(1L)),
                                                    )
                                                    zoneFlashLifetime.showOnce("${gestures.doubleTapSeekMs / 1000} 秒 ▸▸")
                                                    zoneFlashTick++
                                                }
                                                GestureZone.CENTER -> if (gestures.doubleTapPlayEnabled) {
                                                    // 先看再切：切完再读就永远是「已播放」
                                                    zonePlayCapsulePaused = controls.isSourcePlaying(video.id)
                                                    controls.onToggleSourcePlay(video.id)
                                                    zonePlayCapsuleSeq++
                                                }
                                            }
                                        },
                                    )
                                },
                        ) {
                            // 格内小录制层：只录画面本身，音量条必须在这一层之外（见 LiquidGlass.paneGlassRecorder）
                            Box(
                                Modifier.fillMaxSize().paneGlassRecorder(
                                    enabled = controls.sourceVolumeOpenFor == video.id && zoneSliderGlassMode.isGlass,
                                    backdrop = zoneGlassBackdrop,
                                ),
                            ) {
                                CroppedVideoPane(
                                    video = video,
                                    modifier = Modifier.fillMaxSize(),
                                    region = region,
                                    fullFrame = fullFrame,
                                    // 本路是否真在播（同 ZoneLightControls 理由）：裁剪/整帧的 spinner 与状态字不得读全局意图位
                                    isPlaying = controls.isSourcePlaying(video.id),
                                    isSeeking = isSeeking,
                                    isInspectionTarget = isTarget && inspectionMode != null,
                                    inspectionMode = if (isTarget) inspectionMode else null,
                                    inspectionPair = if (isTarget) inspectionPair else null,
                                    overlayOpacity = overlayOpacity,
                                    blinkIntervalMs = blinkIntervalMs,
                                    isVideoOverlayEnabled = isVideoOverlayEnabled,
                                    performanceOverlayEnabled = performanceOverlayEnabled,
                                    performanceState = performanceStates[video.id],
                                    isReady = readyStates[video.id] == true,
                                    telemetry = playbackTelemetry[video.id] ?: PlaybackTelemetry(),
                                    syncTelemetry = syncTelemetry[video.id] ?: SyncTelemetry(),
                                    blockedMessage = blockedStates[video.id],
                                    errorMessage = playbackTelemetry[video.id]?.errorMessage,
                                    onRoleChange = onRoleChange,
                                    interactive = controls.enabled,
                                    detached = controls.isSourceDetached(video.id),
                                    compactOverlay = compactOverlay,
                                    // 裁剪模式的控制层是「选中该格才出现」，故控件可见性用 isSelected+zoneControlsVisible
                                )
                            } // 格内小录制层结束
                            // 控件齐全档（用户 2026-10-04 拍板）：中央「进退 + 播放/暂停」+ 底部「倍速 | 进度条 | 时间 | 静音」，
                            // 与逐路路径共用同一份实现（PaneCenterControls / PaneControlBar），不另造控件。
                            // 「更多设置」⋮：**手机档隐藏、平板/大屏照常显示**（用户拍板），故按 isPhone 传，而不是一刀切关掉；
                            // 手机档隐去后，其内 5 个入口（回到同步/独立播放/添加标记/重新加载/全屏播放）在该档不出现。
                            // 出现规则沿用现状：点选该格才出现，起播 3 秒后自动收起（步进/长按期间续显）。
                            if (isSelected && controls.enabled && zoneControlsVisible) {
                                // 画面中央键只保留给「手机精简档」（切片 / 横屏整帧）；其余档的播放/后退/前进在控制条上（变体 4）
                                if (isPhone && compactOverlay) {
                                    PaneCenterControls(
                                        video = video,
                                        controls = controls,
                                        latestControls = controls,
                                        showSurfaceControls = true,
                                        reducedMotion = reducedMotion,
                                        hideControlsImmediately = false,
                                        // 手机档只留播放键（用户 2026-10-04 拍板：手机上切片/横屏整帧只显示进度条和播放键）
                                        playOnly = isPhone && compactOverlay,
                                        // 播放键按格高自适应：竖屏切片格矮，固定 50dp 会显得过大（真机复测）
                                        keySize = zoneKeySize,
                                        modifier = Modifier.align(Alignment.Center),
                                        onStepTick = { zoneControlsTick++ },
                                        onPressActiveChange = { zonePressingActive = it },
                                    )
                                }
                                PaneControlBar(
                                    video = video,
                                    controls = controls,
                                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                                    showMoreMenu = !isPhone,
                                    // 手机档只留进度条（同上）
                                    progressOnly = isPhone && compactOverlay,
                                    onStepTick = { zoneControlsTick++ },
                                    onPressActiveChange = { zonePressingActive = it },
                                    onFlash = { zoneFlashLifetime.showOnce(it); zoneFlashTick++ },
                                    // 短格压缩控制条，避免控件越出画面
                                    compressed = zoneShort,
                                    onTrackBounds = { zoneTrackBounds = it },
                                    speedMenuOpen = zoneSpeedMenuFor == video.id,
                                    onSpeedMenuOpenChange = { zoneSpeedMenuFor = if (it) video.id else null },
                                )
                            }
                            // 手势提示胶囊：位置在播放键正上方，不遮挡播放键与进度条（用户第 1 步）
                            // 拖动进度条的预览帧浮层 + 长按静音键的内嵌音量条（与逐路同一份组件）
                            PaneSeekPreviewPopup(video, controls, zoneTrackBounds, zoneOrigin)
                            if (controls.sourceVolumeOpenFor == video.id) {
                                PaneVolumePopover(
                                    video = video,
                                    controls = controls,
                                    bottomOffset = 96.dp,
                                    glassMode = zoneSliderGlassMode,
                                    glassBackdrop = zoneGlassBackdrop,
                                )
                            }
                            // 双击中间的播放/暂停提示：画面正中（与播放页同一份组件）
                            PlayPauseCapsule(seq = zonePlayCapsuleSeq, paused = zonePlayCapsulePaused)
                            val hintText = remember(zoneFlashTick) { zoneFlashLifetime.text }
                            if (hintText != null) {
                                PaneGestureHint(
                                    hintText,
                                    Modifier.align(Alignment.Center).offset(y = -(zoneKeySize / 2 + 26.dp)),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CroppedVideoPane(
    video: CompareVideo,
    modifier: Modifier,
    region: DisplayRegion,
    fullFrame: Boolean = false,
    isPlaying: Boolean,
    isSeeking: Boolean,
    isInspectionTarget: Boolean,
    inspectionMode: InspectionMode?,
    inspectionPair: com.paneplay.analysis.FramePair? = null,
    overlayOpacity: Long,
    blinkIntervalMs: Long,
    isVideoOverlayEnabled: Boolean,
    performanceOverlayEnabled: Boolean,
    performanceState: PerformanceSessionState?,
    isReady: Boolean,
    telemetry: PlaybackTelemetry,
    syncTelemetry: SyncTelemetry,
    blockedMessage: String?,
    errorMessage: String?,
    onRoleChange: (String, SourceRole) -> Unit,
    interactive: Boolean = true,
    detached: Boolean = false,
    /** 裁剪模式的控制层是「选中该格才出现」，故控件可见性 = isSelected && zoneControlsVisible */
    isSelected: Boolean = false,
    zoneControlsVisible: Boolean = false,
    /** 单行标识档：切片恒 true、整帧只在横屏为 true（分档口径见 [CroppedComparisonSurface]）。**不给默认值**，漏传必编译失败。 */
    compactOverlay: Boolean,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(1.dp))
            .background(Color.Black)
            // 检查目标不再画外框（2026-10-02 用户拍板④：不要外框）——这一页只有一块对比画面，
            // 框不承担「区分哪一路」的信息（那由面板的「分析目标」说明），拿掉后画面最干净。
            .then(if (isInspectionTarget && inspectionMode == InspectionMode.OVERLAY) Modifier.graphicsLayer(alpha = 0.55f) else Modifier),
    ) {
        // 每路 TextureView 只占自己的象限格，对齐切片由 TextureView.setTransform 硬件裁剪完成，
        // 不再用「整画布尺寸+负位移+父容器 clip」——Compose 的 clip 不可靠裁 AndroidView 表面，
        // 整画布叠层时 SurfaceFlinger 只更新最顶层 → 其余路黑屏。
        // fullFrame=true：不裁切片，每块显示完整画面（FIT 无黑边）
        if (fullFrame) {
            VideoPreview(
                video,
                Modifier.fillMaxSize(),
                forceTextureView = true,
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT,
            )
        } else {
            VideoPreview(
                video,
                Modifier.fillMaxSize(),
                forceTextureView = true,
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT,
                cropRegion = com.paneplay.analysis.NormalizedRoi(region.left, region.top, region.right, region.bottom),
            )
        }
        // 徽章与性能条同放顶部 Column（与逐路排版一致）：性能条贴徽章底，
        // 不再 align(BottomCenter) 拖到底部造成「两个条一上一下」
        // 与逐路路径（VideoPane）用**同一份**判定：只开性能条时独立徽章也要并排。
        // 原先这里自己拼了一套（showBadge && shouldShow(...)），漏掉「只开性能条」那一档，
        // 且与逐路路径行为不一致（同一判定两份实现 = 改一处漏一处）。
        val overlayVisibility = VideoOverlayPolicy.resolve(
            videoOverlayEnabled = isVideoOverlayEnabled,
            performanceOverlayEnabled = performanceOverlayEnabled,
            detached = detached,
            // 裁剪模式的控制层是「选中该格才出现」
            controlsVisible = isSelected && zoneControlsVisible,
        )
        val badgeShown = overlayVisibility.showBadge
        // 标识两条形态（用户 2026-10-04 拍板，分档见 CroppedComparisonSurface 的 compactOverlay）：
        //  · 单行档（切片 / 横屏整帧）：只报「分辨率 · 漂移」——窄格里两行会被控制层压掉读数；
        //  · 完整档（竖屏整帧）：仍「徽章一行 + 性能条一行」，每格是整屏宽的横条，放得下。
        // 判定两条形态都走**同一份** VideoOverlayPolicy.resolve（禁止各自拼装）。
        if (compactOverlay) {
            // 水平内缩只在这里补一次，两个组件都进 compact 档（不自己补水平内缩），否则各补一次两条左缘会错开
            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = OverlayHorizontalInset, top = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // markOnly 档（只有性能条陪同）不渲染本行：「独立」并入性能条末位，见 trailingDetached
                if (overlayVisibility.badgeRowRendered) {
                    VideoMetadataOverlay(
                        video,
                        onRoleChange,
                        interactive = interactive,
                        // 原先这条路径根本没传 detached：裁剪/整帧模式下独立路没有标记
                        detached = detached,
                        hideDetails = !VideoOverlayPolicy.shouldShow(isVideoOverlayEnabled),
                        markOnly = overlayVisibility.markOnly,
                        compact = true,
                    )
                }
                if (performanceOverlayEnabled) {
                    PerformanceStrip(
                        performance = performanceState,
                        telemetry = telemetry,
                        sync = syncTelemetry,
                        sourceFrameRate = video.metadata?.frameRate,
                        isReady = isReady,
                        isPlaying = isPlaying,
                        // 本行已是一行，「独立」落在末位（不再有上提/叠加的问题）
                        trailingDetached = overlayVisibility.markOnly,
                        compact = true,
                        // 只报漂移：fps/掉帧在这一档不显示（用户拍板「只保留分辨率、漂移」）
                        driftOnly = true,
                    )
                }
            }
        } else {
            Column(Modifier.align(Alignment.TopStart)) {
                if (overlayVisibility.badgeRowRendered) {
                    VideoMetadataOverlay(
                        video,
                        onRoleChange,
                        interactive = interactive,
                        detached = detached,
                        hideDetails = !VideoOverlayPolicy.shouldShow(isVideoOverlayEnabled),
                        markOnly = overlayVisibility.markOnly,
                    )
                }
                if (performanceOverlayEnabled) {
                    PerformanceStrip(
                        performance = performanceState,
                        telemetry = telemetry,
                        sync = syncTelemetry,
                        sourceFrameRate = video.metadata?.frameRate,
                        isReady = isReady,
                        isPlaying = isPlaying,
                        // 与逐路排版同一上提量；水平内缩由 PerformanceStrip 自己管（OverlayHorizontalInset）。
                        // 上提键只认「上方徽章行**实际有没有渲染**」：markOnly 档不渲染徽章行，上提会悬空。
                        trailingDetached = overlayVisibility.markOnly,
                        modifier = Modifier.fillMaxWidth().then(
                            if (overlayVisibility.badgeRowRendered) Modifier.offset(y = PerformanceStripOverlapOffset) else Modifier,
                        ),
                    )
                }
            }
        }
        if (blockedMessage != null || errorMessage != null) {
            Surface(Modifier.fillMaxSize(), color = MediaTokens.mediaFullScrim) {
                Column(
                    Modifier.fillMaxSize().padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    androidx.compose.material3.Text("无法播放", color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
            }
        } else if (BufferingIndicatorPolicy.shouldShow(isPlaying, isSeeking, video.player.playbackState)) {
            CircularProgressIndicator(
                Modifier.size(20.dp).align(Alignment.Center),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 2.dp,
            )
        }
        if (isInspectionTarget && inspectionMode == InspectionMode.HEATMAP) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(
                    brush = androidx.compose.ui.graphics.Brush.linearGradient(
                        colors = listOf(
                            MediaTokens.diffBlue,
                            MediaTokens.diffOrange,
                            MediaTokens.diffRed,
                        ),
                    ),
                )
            }
        }
    }
}
