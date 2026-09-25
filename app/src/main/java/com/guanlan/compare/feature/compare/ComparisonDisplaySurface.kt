package com.guanlan.compare.feature.compare

import android.graphics.RectF
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import com.guanlan.compare.analysis.NormalizedRoi
import com.guanlan.compare.playback.BufferingIndicatorPolicy
import com.guanlan.compare.playback.PerformanceSessionState
import com.guanlan.compare.playback.PlaybackTelemetry
import com.guanlan.compare.playback.SourceRole
import com.guanlan.compare.playback.SyncTelemetry
import com.guanlan.compare.ui.theme.MediaTokens
import kotlinx.coroutines.delay

@Composable
internal fun SharedComparisonSurface(
    videos: List<CompareVideo>,
    isSeeking: Boolean,
    displayMode: ComparisonDisplayMode,
    inspectionMode: InspectionMode?,
    inspectionPair: com.guanlan.compare.analysis.FramePair? = null,
    wipePosition: Long = 50L,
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
    roiRect: RectF?,
    analysisTargetSource: String?,
    isRoiMode: Boolean,
    onRoiChange: (RectF?) -> Unit,
    onReplaceSource: (String) -> Unit = {},
    /** 单路控件集。**不带默认值**：带默认值会让中间层漏传静默回落（本项目 gestures 漏传六轮）。 */
    controls: PerVideoControls,
    gestures: com.guanlan.compare.playback.GestureSettings,
    onOpenInspect: () -> Unit = {},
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
            roiRect = roiRect,
            analysisTargetSource = analysisTargetSource,
            isRoiMode = isRoiMode,
            onRoiChange = onRoiChange,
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
            wipePosition = wipePosition,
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
            roiRect = roiRect,
            analysisTargetSource = analysisTargetSource,
            isRoiMode = isRoiMode,
            onRoiChange = onRoiChange,
            onReplaceSource = onReplaceSource,
            controls = controls,
            gestures = gestures,
            onOpenInspect = onOpenInspect,
        )
    } else if (displayMode == ComparisonDisplayMode.COMPACT) {
        CompactComparisonSurface(
            videos = videos,
            isSeeking = isSeeking,
            inspectionMode = inspectionMode,
            inspectionPair = inspectionPair,
            wipePosition = wipePosition,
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
            roiRect = roiRect,
            analysisTargetSource = analysisTargetSource,
            isRoiMode = isRoiMode,
            onRoiChange = onRoiChange,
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
            wipePosition = wipePosition,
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
            roiRect = roiRect,
            analysisTargetSource = analysisTargetSource,
            isRoiMode = isRoiMode,
            onRoiChange = onRoiChange,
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
    roiRect: RectF?,
    analysisTargetSource: String?,
    isRoiMode: Boolean,
    onRoiChange: (RectF?) -> Unit,
    onReplaceSource: (String) -> Unit,
    controls: PerVideoControls,
    gestures: com.guanlan.compare.playback.GestureSettings,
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
        roiRect = if (isTarget) roiRect else null,
        onRoiChange = onRoiChange,
        isRoiMode = isRoiMode && isTarget,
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
    inspectionPair: com.guanlan.compare.analysis.FramePair? = null,
    wipePosition: Long,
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
    roiRect: RectF?,
    analysisTargetSource: String?,
    isRoiMode: Boolean,
    onRoiChange: (RectF?) -> Unit,
    onReplaceSource: (String) -> Unit,
    controls: PerVideoControls,
    gestures: com.guanlan.compare.playback.GestureSettings,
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
    } else 0
    val fixedStage = stageCols > 0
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
                roiRect = if (isTarget) roiRect else null,
                onRoiChange = onRoiChange,
                isRoiMode = isRoiMode && isTarget,
                transientSurface = inspectionMode != null,
                isInspectionTarget = isTarget && inspectionMode != null,
                inspectionMode = if (isTarget) inspectionMode else null,
                inspectionPair = if (isTarget) inspectionPair else null,
                inspectionOverlayOpacity = overlayOpacity,
                inspectionBlinkIntervalMs = blinkIntervalMs,
                wipePosition = wipePosition,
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
    inspectionPair: com.guanlan.compare.analysis.FramePair? = null,
    wipePosition: Long,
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
    roiRect: RectF?,
    analysisTargetSource: String?,
    isRoiMode: Boolean,
    onRoiChange: (RectF?) -> Unit,
    onReplaceSource: (String) -> Unit,
    controls: PerVideoControls,
    gestures: com.guanlan.compare.playback.GestureSettings,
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
            roiRect = if (isTarget) roiRect else null,
            onRoiChange = onRoiChange,
            isRoiMode = isRoiMode && isTarget,
            transientSurface = inspectionMode != null,
            isInspectionTarget = isTarget && inspectionMode != null,
            inspectionMode = if (isTarget) inspectionMode else null,
            inspectionPair = if (isTarget) inspectionPair else null,
            inspectionOverlayOpacity = overlayOpacity,
            inspectionBlinkIntervalMs = blinkIntervalMs,
            wipePosition = wipePosition,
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
    inspectionPair: com.guanlan.compare.analysis.FramePair? = null,
    wipePosition: Long,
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
    roiRect: RectF?,
    analysisTargetSource: String?,
    isRoiMode: Boolean,
    onRoiChange: (RectF?) -> Unit,
    onReplaceSource: (String) -> Unit,
    controls: PerVideoControls,
    gestures: com.guanlan.compare.playback.GestureSettings,
    onOpenInspect: () -> Unit,
    fullFrame: Boolean = false,
) {
    // 选中的是**身份**而不是格位：拖动排序后「选中的那一路」必须还是原来那路，
    // 用下标记会漂到别人身上（选中态/控制层跟着错位）。
    var selectedId by remember(videos.map { it.id }) { mutableStateOf(videos.firstOrNull()?.id) }
    // 裁剪模式选中路的轻量控制可见性：点击选路即显示，再点同路隐藏，播放中自动隐藏
    var zoneControlsVisible by remember(videos.map { it.id }) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(controls.isSourcePlaying(selectedId ?: ""), selectedId) {
        if (controls.isSourcePlaying(selectedId ?: "")) {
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
            val projectedRoi = ComparisonDisplayGeometry.projectRoi(
                roi = roiRect?.let { NormalizedRoi(it.left, it.top, it.right, it.bottom) },
                sourceCount = videos.size,
                sourceIndex = index,
                displayMode = if (fullFrame) ComparisonDisplayMode.SAME_CANVAS_FULL else ComparisonDisplayMode.SAME_CANVAS,
            )
            val isSelected = video.id == selectedId
            // key 按身份：换序时节点跟着身份走。若按格位（forEachIndexed 的 index）承载，
            // 拖动排序后同一格会换成另一路 → `AndroidView.update` 里被换上不同 player
            // = 重绑表面 = 黑帧（docs/design-log.md「2026-09-25 播放页调整视频排序」）。
            key(video.id) {
            Box(
                Modifier
                    .offset(canvasWidth * region.left, canvasHeight2 * region.top)
                    .width(canvasWidth * region.width)
                    .height(canvasHeight2 * region.height)
                    .then(if (!isRoiMode) Modifier.pointerInput(video.id, isSelected) {
                        detectTapGestures {
                            // 点同一路在显示/隐藏间切换，点其他路切到该路并显示
                            val alreadySelected = video.id == selectedId
                            selectedId = video.id
                            zoneControlsVisible = if (alreadySelected) !zoneControlsVisible else true
                        }
                    } else Modifier),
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
                    wipePosition = wipePosition,
                    isVideoOverlayEnabled = isVideoOverlayEnabled,
                    performanceOverlayEnabled = performanceOverlayEnabled,
                    performanceState = performanceStates[video.id],
                    isReady = readyStates[video.id] == true,
                    telemetry = playbackTelemetry[video.id] ?: PlaybackTelemetry(),
                    syncTelemetry = syncTelemetry[video.id] ?: SyncTelemetry(),
                    blockedMessage = blockedStates[video.id],
                    errorMessage = playbackTelemetry[video.id]?.errorMessage,
                    roiRect = if (isTarget) projectedRoi?.toRectF() else null,
                    isRoiMode = isRoiMode && isTarget,
                    onRoiChange = onRoiChange,
                    onRoleChange = onRoleChange,
                    interactive = controls.enabled,
                    detached = controls.isSourceDetached(video.id),
                    // 裁剪模式的控制层是「选中该格才出现」，故控件可见性用 isSelected+zoneControlsVisible
                )
                if (isSelected && controls.enabled && zoneControlsVisible) {
                    ZoneLightControls(
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                        label = video.displayLabelWithRole(),
                        // 本路是否真在播，不是全局意图位：异步档逐路起播时全局位=false，
                        // 该格图标会错显「播放」（用户报「图标不联动」同源）
                        isPlaying = controls.isSourcePlaying(video.id),
                        onPlayPause = controls.onPlayPause,
                        onOpenInspect = onOpenInspect,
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
private fun ZoneLightControls(
    modifier: Modifier = Modifier,
    label: String,
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onOpenInspect: () -> Unit,
) {
    Row(
        modifier
            .background(MediaTokens.mediaScrim)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White, style = MaterialTheme.typography.bodySmall)
        IconButton(onClick = onPlayPause) {
            Icon(
                if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                if (isPlaying) "暂停" else "播放",
                tint = Color.White,
            )
        }
        IconButton(onClick = onOpenInspect) {
            Icon(Icons.Default.Visibility, "检查当前帧", tint = Color.White)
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
    inspectionPair: com.guanlan.compare.analysis.FramePair? = null,
    wipePosition: Long = 50L,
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
    roiRect: RectF?,
    isRoiMode: Boolean,
    onRoiChange: (RectF?) -> Unit,
    onRoleChange: (String, SourceRole) -> Unit,
    interactive: Boolean = true,
    detached: Boolean = false,
    /** 裁剪模式的控制层是「选中该格才出现」，故控件可见性 = isSelected && zoneControlsVisible */
    isSelected: Boolean = false,
    zoneControlsVisible: Boolean = false,
) {
    var roiStart by remember(video.id) { mutableStateOf<Offset?>(null) }
    var roiEnd by remember(video.id) { mutableStateOf<Offset?>(null) }
    Box(
        modifier
            .clip(RoundedCornerShape(1.dp))
            .background(Color.Black)
            .then(if (isInspectionTarget) Modifier.border(2.dp, MediaTokens.roiBorder, RoundedCornerShape(1.dp)) else Modifier)
            .then(if (isInspectionTarget && inspectionMode == InspectionMode.OVERLAY) Modifier.graphicsLayer(alpha = 0.55f) else Modifier)
            .pointerInput(video.id, isRoiMode) {
                if (isRoiMode) {
                    detectDragGestures(
                        onDragStart = { offset -> roiStart = offset; roiEnd = offset },
                        onDrag = { change, _ -> change.consume(); roiEnd = change.position },
                        onDragEnd = {
                            val start = roiStart
                            val end = roiEnd
                            if (start != null && end != null && size.width > 0 && size.height > 0) {
                                val local = RectF(
                                    minOf(start.x, end.x) / size.width,
                                    minOf(start.y, end.y) / size.height,
                                    maxOf(start.x, end.x) / size.width,
                                    maxOf(start.y, end.y) / size.height,
                                )
                                if (local.width() > 0.02f && local.height() > 0.02f) {
                                    onRoiChange(
                                        RectF(
                                            region.left + local.left * region.width,
                                            region.top + local.top * region.height,
                                            region.left + local.right * region.width,
                                            region.top + local.bottom * region.height,
                                        ),
                                    )
                                }
                            }
                            roiStart = null
                            roiEnd = null
                        },
                    )
                }
            },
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
                cropRegion = com.guanlan.compare.analysis.NormalizedRoi(region.left, region.top, region.right, region.bottom),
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
        Column(Modifier.align(Alignment.TopStart)) {
            // markOnly 档（只有性能条陪同）不渲染本行：「独立」并入性能条首枚，见 trailingDetached
            if (overlayVisibility.badgeRowRendered) {
                VideoMetadataOverlay(
                    video,
                    onRoleChange,
                    interactive = interactive,
                    // 原先这条路径根本没传 detached：裁剪/整帧模式下独立路没有标记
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
                    // 与逐路排版同一上提量；水平内缩由 PerformanceStrip 自己管（OverlayHorizontalInset），
                    // 这里只补垂直——两条路径都不许再各自补水平 padding（会导致左侧不齐）。
                    // 上提键只认「上方徽章行**实际有没有渲染**」：markOnly 档不渲染徽章行，上提会悬空。
                    trailingDetached = overlayVisibility.markOnly,
                    modifier = Modifier.fillMaxWidth().then(
                        if (overlayVisibility.badgeRowRendered) Modifier.offset(y = PerformanceStripOverlapOffset) else Modifier,
                    ),
                )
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
        if (roiRect != null) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(
                    color = MediaTokens.markerDot,
                    topLeft = Offset(roiRect.left * size.width, roiRect.top * size.height),
                    size = androidx.compose.ui.geometry.Size(roiRect.width() * size.width, roiRect.height() * size.height),
                    style = Stroke(2.dp.toPx()),
                )
            }
        }
        if (roiStart != null && roiEnd != null) {
            Canvas(Modifier.fillMaxSize()) {
                val start = roiStart ?: return@Canvas
                val end = roiEnd ?: return@Canvas
                drawRect(
                    color = MediaTokens.markerDot,
                    topLeft = Offset(minOf(start.x, end.x), minOf(start.y, end.y)),
                    size = androidx.compose.ui.geometry.Size(kotlin.math.abs(end.x - start.x), kotlin.math.abs(end.y - start.y)),
                    style = Stroke(2.dp.toPx()),
                )
            }
        }
        if (isInspectionTarget && inspectionMode == InspectionMode.WIPE) {
            val wipeX = wipePosition.coerceIn(0L, 100L) / 100f
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width * wipeX
                drawLine(
                    color = MediaTokens.roiBorder,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 3.dp.toPx(),
                )
            }
            androidx.compose.material3.Text(
                "擦除 ${wipePosition}%",
                modifier = Modifier.align(Alignment.TopCenter).padding(4.dp),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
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

private fun NormalizedRoi.toRectF(): RectF = RectF(left, top, right, bottom)
