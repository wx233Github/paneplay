package com.example.videocompare.feature.compare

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
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.platform.LocalConfiguration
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import com.example.videocompare.analysis.NormalizedRoi
import com.example.videocompare.playback.BufferingIndicatorPolicy
import com.example.videocompare.playback.PerformanceSessionState
import com.example.videocompare.playback.PlaybackTelemetry
import com.example.videocompare.playback.SourceRole
import com.example.videocompare.playback.SyncTelemetry
import com.example.videocompare.ui.theme.MediaTokens
import kotlinx.coroutines.delay

@Composable
internal fun SharedComparisonSurface(
    videos: List<CompareVideo>,
    isPlaying: Boolean,
    isSeeking: Boolean,
    displayMode: ComparisonDisplayMode,
    inspectionMode: InspectionMode?,
    inspectionPair: com.example.videocompare.analysis.FramePair? = null,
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
    controls: PerVideoControls = PerVideoControls(),
    gestures: com.example.videocompare.playback.GestureSettings,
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
            isPlaying = isPlaying,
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
            isPlaying = isPlaying,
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
            isPlaying = isPlaying,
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
            isPlaying = isPlaying,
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
    isPlaying: Boolean,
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
    gestures: com.example.videocompare.playback.GestureSettings,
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
        isPlaying = isPlaying,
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

@Composable
private fun SplitComparisonSurface(
    videos: List<CompareVideo>,
    isPlaying: Boolean,
    isSeeking: Boolean,
    inspectionMode: InspectionMode?,
    inspectionPair: com.example.videocompare.analysis.FramePair? = null,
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
    gestures: com.example.videocompare.playback.GestureSettings,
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
    val rows = when {
        fixedStage -> videos.chunked(stageCols)
        shortLandscape -> listOf(videos)
        // 宽屏桌面：基准 video-grid 两列
        width >= 600 -> videos.chunked(2)
        else -> videos.map { listOf(it) }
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
    val splitContent: @Composable () -> Unit = {
        Column(
            modifier = scrollModifier.then(if (fixedStage) Modifier.fillMaxSize() else Modifier),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            rows.forEach { rowVideos ->
                Row(
                    Modifier.fillMaxWidth().then(if (fixedStage) Modifier.weight(1f) else Modifier),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowVideos.forEach { video ->
                        val isTarget = video.id == analysisTargetSource
                        VideoPane(
                            video = video,
                            modifier = Modifier.weight(1f).then(if (fixedStage) Modifier.fillMaxHeight() else Modifier),
                        onReferenceSourceChange = onReferenceSourceChange,
                        onRoleChange = onRoleChange,
                        offsetMs = offsetsMs[video.id] ?: 0L,
                        onOffsetChange = onOffsetChange,
                        isPlaying = isPlaying,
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
                    if (rowVideos.size == 1 && shortLandscape) Box(Modifier.weight(1f))
                }
            }
        }
    }
    if (centered) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { splitContent() }
    } else {
        splitContent()
    }
}

@Composable
private fun CompactComparisonSurface(
    videos: List<CompareVideo>,
    isPlaying: Boolean,
    isSeeking: Boolean,
    inspectionMode: InspectionMode?,
    inspectionPair: com.example.videocompare.analysis.FramePair? = null,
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
    gestures: com.example.videocompare.playback.GestureSettings,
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
            isPlaying = isPlaying,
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
        // 有界高（工作区舞台）撑满；无界高（检查页整页滚动）补 90% 屏高上界，weight 恢复有效
        val containerModifier =
            if (!maxHeight.value.isInfinite()) Modifier.fillMaxSize()
            else Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.9f).dp)
        if (landscape && videos.size == 4) {
            Column(
                containerModifier,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                videos.chunked(2).forEach { rowVideos ->
                    Row(
                        Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        rowVideos.forEach { video -> pane(video, Modifier.weight(1f).fillMaxHeight()) }
                        if (rowVideos.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
        } else {
            Column(
                containerModifier,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                videos.forEach { video -> pane(video, Modifier.fillMaxWidth().weight(1f)) }
            }
        }
    }
}

@Composable
private fun CroppedComparisonSurface(
    videos: List<CompareVideo>,
    isPlaying: Boolean,
    isSeeking: Boolean,
    inspectionMode: InspectionMode?,
    inspectionPair: com.example.videocompare.analysis.FramePair? = null,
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
    gestures: com.example.videocompare.playback.GestureSettings,
    onOpenInspect: () -> Unit,
    fullFrame: Boolean = false,
) {
    var selectedIndex by remember(videos.map { it.id }) { mutableStateOf(0) }
    // 裁剪模式选中路的轻量控制可见性：点击选路即显示，再点同路隐藏，播放中自动隐藏
    var zoneControlsVisible by remember(videos.map { it.id }) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(isPlaying, selectedIndex) {
        if (isPlaying) {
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
            val isSelected = index == selectedIndex
            Box(
                Modifier
                    .offset(canvasWidth * region.left, canvasHeight2 * region.top)
                    .width(canvasWidth * region.width)
                    .height(canvasHeight2 * region.height)
                    .then(if (!isRoiMode) Modifier.pointerInput(video.id, isSelected) {
                        detectTapGestures {
                            // 点同一路在显示/隐藏间切换，点其他路切到该路并显示
                            selectedIndex = index
                            zoneControlsVisible = if (index == selectedIndex) !zoneControlsVisible else true
                        }
                    } else Modifier),
            ) {
                CroppedVideoPane(
                    video = video,
                    modifier = Modifier.fillMaxSize(),
                    region = region,
                    fullFrame = fullFrame,
                    isPlaying = isPlaying,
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
                        label = run {
                            val n = video.id.substringAfterLast('-').toIntOrNull()?.plus(1) ?: 1
                            "视频 $n" + when (video.role) {
                                SourceRole.REF -> " · 参考"
                                SourceRole.UNASSIGNED -> ""
                                else -> " · ${video.role.label}"
                            }
                        },
                        isPlaying = isPlaying,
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
    inspectionPair: com.example.videocompare.analysis.FramePair? = null,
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
                cropRegion = com.example.videocompare.analysis.NormalizedRoi(region.left, region.top, region.right, region.bottom),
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
