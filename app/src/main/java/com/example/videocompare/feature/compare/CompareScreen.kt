package com.example.videocompare.feature.compare

import android.content.res.Configuration
import android.graphics.RectF
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.Switch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import kotlin.math.roundToInt
import com.example.videocompare.analysis.AlignmentMode
import com.example.videocompare.navigation.AppDestination
import com.example.videocompare.navigation.WorkspaceNavigationBar
import com.example.videocompare.navigation.WorkspaceNavigationRail
import com.example.videocompare.analysis.FramePair
import com.example.videocompare.analysis.SeekPreviewFrames
import com.example.videocompare.playback.BufferingIndicatorPolicy
import com.example.videocompare.playback.FrameStepPolicy
import com.example.videocompare.playback.InspectionSettings
import com.example.videocompare.playback.StepMode
import com.example.videocompare.media.VideoMetadata
import com.example.videocompare.media.VideoMetadataLabel
import com.example.videocompare.playback.OffsetInput
import com.example.videocompare.playback.SourceRole
import kotlinx.coroutines.delay

data class CompareVideo(
    val id: String,
    val uri: Uri,
    val player: Player,
    val isReference: Boolean,
    val metadata: VideoMetadata?,
    val role: SourceRole,
)

private enum class ComparePage(val label: String) {
    WORKSPACE("对比工作区"),
    INSPECT("检查与分析"),
}


@Composable
private fun TopMoreMenuItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(36.dp).clickable(onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, modifier = Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
    }
}

@Composable
private fun ComparisonTopBar(
    page: ComparePage,
    isDesktop: Boolean,
    sessionName: String,
    routeCount: Int,
    inspectionPositionMs: Long,
    decoderLabel: String,
    onOpenControl: () -> Unit,
    onOpenDecoder: () -> Unit,
    onMoreActions: () -> Unit,
) {
    val title = if (page == ComparePage.WORKSPACE) sessionName.ifBlank { "视频对比" } else "检查与分析"
    val subtitle = if (page == ComparePage.WORKSPACE) {
        "$routeCount 路 · 共享逻辑时间轴"
    } else {
        "当前帧 · ${formatTime(inspectionPositionMs)}"
    }
    Surface(
        modifier = Modifier.fillMaxWidth().statusBarsPadding(),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = if (isDesktop) 24.dp else 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isDesktop) {
                Text("VideoCompare", fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Spacer(Modifier.width(14.dp))
                Box(Modifier.width(1.dp).height(24.dp).background(MaterialTheme.colorScheme.outlineVariant))
                Spacer(Modifier.width(16.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (page == ComparePage.WORKSPACE) {
                CompactTopAction(icon = Icons.Default.Tune, label = "控制", onClick = onOpenControl)
                Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp), contentAlignment = Alignment.Center) {
                    Surface(
                        modifier = Modifier.height(34.dp).clickable(onClick = onOpenDecoder),
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(Modifier.size(6.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50)))
                            Text(decoderLabel, fontSize = 10.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        }
                    }
                }
            }
            CompactTopAction(icon = Icons.Default.MoreVert, label = "更多操作", onClick = onMoreActions)
        }
    }
}

@Composable
private fun CompactTopAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .sizeIn(minWidth = if (label == "控制") 58.dp else 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            if (label == "控制") Text(label, fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CompareScreen(
    destination: AppDestination,
    onNavigate: (AppDestination) -> Unit,
    controlDrawerOpen: Boolean,
    sessionName: String = "",
    onControlDrawerOpenChange: (Boolean) -> Unit,
    videos: List<CompareVideo>,
    isPlaying: Boolean,
    isSeeking: Boolean,
    logicalPositionMs: Long,
    durationMs: Long,
    audioSource: String,
    isMuted: Boolean,
    stepMs: Long,
    stepMode: StepMode,
    referenceFrameRate: Float?,
    onStepModeChange: (StepMode) -> Unit,
    playbackSpeed: Float,
    onPlaybackSpeedChange: (Float) -> Unit,
    onChooseVideos: () -> Unit,
    onReturnHome: () -> Unit,
    inspectionMode: InspectionMode,
    onInspectionModeChange: (InspectionMode) -> Unit,
    liveComparisonMode: LiveComparisonMode,
    onLiveComparisonModeChange: (LiveComparisonMode) -> Unit,
    blinkIntervalMs: Long,
    onBlinkIntervalChange: (Long) -> Unit,
    decoderMode: com.example.videocompare.playback.DecoderMode,
    displayMode: ComparisonDisplayMode,
    onDisplayModeChange: (ComparisonDisplayMode) -> Unit,
    onDecoderModeChange: (com.example.videocompare.playback.DecoderMode) -> Unit,
    overlayOpacity: Long,
    onOverlayOpacityChange: (Long) -> Unit,
    wipePosition: Long,
    onWipePositionChange: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onStep: (Long) -> Unit,
    onSeek: (Long) -> Unit,
    onSeekStart: () -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
    onSeekEnd: () -> Unit,
    onSeekCancel: () -> Unit,
    loopStartMs: Long,
    loopEndMs: Long,
    onSetLoopStart: () -> Unit,
    onSetLoopEnd: () -> Unit,
    onClearLoop: () -> Unit,
    seekPreview: SeekPreviewFrames?,
    showSeekPreview: Boolean,
    seekPreviewPositionMs: Long,
    onAudioSourceChange: (String) -> Unit,
    onReferenceSourceChange: (String) -> Unit,
    offsetsMs: Map<String, Long>,
    onOffsetChange: (String, Long) -> Unit,
    onStepChange: (Long) -> Unit,
    onMuteChange: (Boolean) -> Unit,
    audioVolumePercent: Long,
    onAudioVolumeChange: (Long) -> Unit,
    activeOperationMessage: String?,
    analysisMessage: String?,
    analysisMetricSnapshot: com.example.videocompare.export.ObservationMetricSnapshot?,
    inspectionPositionMs: Long,
    onAnalyzeFrame: () -> Unit,
    onDismissAnalysis: () -> Unit,
    statusMessage: String?,
    onDismissStatus: () -> Unit,
    alignmentMode: AlignmentMode,
    onAlignmentModeChange: (AlignmentMode) -> Unit,
    isFrameOperationRunning: Boolean,
    analysisTargetSource: String?,
    onAnalysisTargetChange: (String) -> Unit,
    playbackTelemetry: Map<String, com.example.videocompare.playback.PlaybackTelemetry>,
    syncTelemetry: Map<String, com.example.videocompare.playback.SyncTelemetry>,
    onOpenFrameInspection: () -> Unit,
    frameInspectionPair: FramePair?,
    onDismissFrameInspection: () -> Unit,
    onSaveObservation: () -> Unit,
    onCaptureReferenceFrame: () -> Unit,
    onSaveDifferenceFrame: () -> Unit,
    isVideoOverlayEnabled: Boolean,
    onVideoOverlayEnabledChange: (Boolean) -> Unit,
    performanceOverlayEnabled: Boolean,
    onPerformanceOverlayEnabledChange: (Boolean) -> Unit,
    performanceStates: Map<String, com.example.videocompare.playback.PerformanceSessionState>,
    bufferingStats: Map<String, com.example.videocompare.playback.BufferingStats>,
    readyStates: Map<String, Boolean>,
    blockedStates: Map<String, String>,
    onResetPerformance: () -> Unit,
    advancedMetricsExpanded: Boolean,
    onAdvancedMetricsExpandedChange: (Boolean) -> Unit,
    onRoleChange: (String, SourceRole) -> Unit,
    markers: List<com.example.videocompare.session.ObservationMarker>,
    onAddMarker: (String) -> Unit,
    onDeleteMarker: (Int) -> Unit,
    onUpdateMarkerNote: (Int, String) -> Unit,
    onSeekMarker: (Long) -> Unit,
    roiRect: RectF?,
    onRoiChange: (RectF?) -> Unit,
) {
    val configuration = LocalConfiguration.current
    val layout = WorkspaceLayout.forWidth(configuration.screenWidthDp)
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val snackbarHostState = remember { SnackbarHostState() }
    val page = if (destination == AppDestination.INSPECT) ComparePage.INSPECT else ComparePage.WORKSPACE
    var isRoiMode by remember { mutableStateOf(false) }
    var showMoreActions by remember { mutableStateOf(false) }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            onDismissStatus()
        }
    }
    if (analysisMessage != null) {
        AlertDialog(
            onDismissRequest = onDismissAnalysis,
            confirmButton = { TextButton(onClick = onDismissAnalysis) { Text("关闭") } },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Analytics, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text(" 当前帧分析", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                }
            },
            text = {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        analysisMessage,
                        Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        lineHeight = 24.sp,
                    )
                }
            },
            shape = RoundedCornerShape(16.dp),
        )
    }
    frameInspectionPair?.let { pair ->
        FrameInspectionDialog(
            reference = pair.reference,
            target = pair.target,
            mode = inspectionMode,
            overlayOpacity = overlayOpacity,
            wipePosition = wipePosition,
            onModeChange = onInspectionModeChange,
            onOverlayOpacityChange = onOverlayOpacityChange,
            onWipePositionChange = onWipePositionChange,
            onDismiss = onDismissFrameInspection,
            roi = roiRect?.let { com.example.videocompare.analysis.NormalizedRoi(it.left, it.top, it.right, it.bottom) },
            blinkIntervalMs = blinkIntervalMs,
            onMoreActions = { showMoreActions = true },
        )
    }
    val controlPanelContent: @Composable () -> Unit = {
        ControlDrawerPanel(
            videos = videos,
            audioSource = audioSource,
            audioVolumePercent = audioVolumePercent,
            stepMs = stepMs,
            stepMode = stepMode,
            referenceFrameRate = referenceFrameRate,
            onStepModeChange = onStepModeChange,
            liveComparisonMode = liveComparisonMode,
            onLiveComparisonModeChange = onLiveComparisonModeChange,
            blinkIntervalMs = blinkIntervalMs,
            onBlinkIntervalChange = onBlinkIntervalChange,
            displayMode = displayMode,
            onDisplayModeChange = onDisplayModeChange,
            offsetsMs = offsetsMs,
            loopStartMs = loopStartMs,
            loopEndMs = loopEndMs,
            onSetLoopStart = onSetLoopStart,
            onSetLoopEnd = onSetLoopEnd,
            onClearLoop = onClearLoop,
            onAudioSourceChange = onAudioSourceChange,
            onAudioVolumeChange = onAudioVolumeChange,
            onStepChange = onStepChange,
            onReferenceSourceChange = onReferenceSourceChange,
            onOffsetChange = onOffsetChange,
            performanceStates = performanceStates,
            bufferingStats = bufferingStats,
            playbackTelemetry = playbackTelemetry,
            onResetPerformance = onResetPerformance,
            isVideoOverlayEnabled = isVideoOverlayEnabled,
            onVideoOverlayEnabledChange = onVideoOverlayEnabledChange,
            performanceOverlayEnabled = performanceOverlayEnabled,
            onPerformanceOverlayEnabledChange = onPerformanceOverlayEnabledChange,
            isFrameOperationRunning = isFrameOperationRunning,
            activeOperationMessage = activeOperationMessage,
        )
    }
    val controlDrawerContent: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("控制面板", fontSize = 17.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(9.dp)).clickable { onControlDrawerOpenChange(false) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Close, "关闭控制面板", modifier = Modifier.size(20.dp))
                }
            }
            controlPanelContent()
        }
    }
    if (layout == WorkspaceLayout.MOBILE && controlDrawerOpen) {
        ModalBottomSheet(
            onDismissRequest = { onControlDrawerOpenChange(false) },
            dragHandle = null,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
        ) {
            controlDrawerContent()
        }
    }

    var showDecoderSheet by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(snackbarHostState) { snackbarData ->
                Snackbar(
                    snackbarData = snackbarData,
                    shape = RoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    actionColor = MaterialTheme.colorScheme.primary,
                )
            }
        },
        bottomBar = {
            if (layout == WorkspaceLayout.MOBILE) {
                WorkspaceNavigationBar(
                    current = destination,
                    hasWorkspace = true,
                    onNavigate = onNavigate,
                )
            }
        },
        topBar = {
            ComparisonTopBar(
                page = page,
                isDesktop = layout == WorkspaceLayout.DESKTOP,
                sessionName = sessionName,
                routeCount = videos.size,
                inspectionPositionMs = inspectionPositionMs,
                decoderLabel = decoderMode.label,
                onOpenControl = { onControlDrawerOpenChange(true) },
                onOpenDecoder = { showDecoderSheet = true },
                onMoreActions = { showMoreActions = true },
            )
        },
    ) { padding ->
        Row(Modifier.fillMaxSize().padding(padding)) {
            if (layout == WorkspaceLayout.DESKTOP) {
                WorkspaceNavigationRail(
                    current = destination,
                    hasWorkspace = true,
                    onNavigate = onNavigate,
                    sessionName = sessionName,
                    sessionMeta = if (videos.size > 2) "${videos.size} 路 · 本地文件" else "${videos.size} 路 · 本地文件",
                )
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
            if (page == ComparePage.INSPECT) {
                InspectionPage(
                    modifier = Modifier.weight(1f),
                    videos = videos,
                    isPlaying = isPlaying,
                    isSeeking = isSeeking,
                    displayMode = displayMode,
                    inspectionMode = inspectionMode,
                    onInspectionModeChange = onInspectionModeChange,
                    blinkIntervalMs = blinkIntervalMs,
                    onBlinkIntervalChange = onBlinkIntervalChange,
                    wipePosition = wipePosition,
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
                    onAnalysisTargetChange = onAnalysisTargetChange,
                    roiRect = roiRect,
                    isRoiMode = isRoiMode,
                    onRoiModeChange = { isRoiMode = it; if (!it) onRoiChange(null) },
                    onRoiChange = onRoiChange,
                    onOpenFrameInspection = onOpenFrameInspection,
                    onAnalyzeFrame = onAnalyzeFrame,
                    analysisMessage = analysisMessage,
                    analysisMetricSnapshot = analysisMetricSnapshot,
                    inspectionPositionMs = inspectionPositionMs,
                    isFrameOperationRunning = isFrameOperationRunning,
                    markers = markers,
                    onDeleteMarker = onDeleteMarker,
                    onUpdateMarkerNote = onUpdateMarkerNote,
                    onSeekMarker = onSeekMarker,
                    onSaveObservation = onSaveObservation,
                )
            } else {
        val workspace: @Composable () -> Unit = {
            VideoWorkspace(
                videos = videos,
                isLandscape = isLandscape,
                isPlaying = isPlaying,
                isSeeking = isSeeking,
                isVideoOverlayEnabled = isVideoOverlayEnabled,
                displayMode = displayMode,
                liveComparisonMode = liveComparisonMode,
                inspectionMode = inspectionMode,
                onReferenceSourceChange = onReferenceSourceChange,
                onRoleChange = onRoleChange,
                offsetsMs = offsetsMs,
                onOffsetChange = onOffsetChange,
                roiRect = roiRect,
                onRoiChange = onRoiChange,
                isRoiMode = isRoiMode,
                blinkIntervalMs = blinkIntervalMs,
                playbackTelemetry = playbackTelemetry,
                performanceOverlayEnabled = performanceOverlayEnabled,
                analysisTargetSource = analysisTargetSource,
                performanceStates = performanceStates,
                readyStates = readyStates,
                syncTelemetry = syncTelemetry,
                blockedStates = blockedStates,
            )
        }
        val transport: @Composable () -> Unit = {
            TransportBar(
                logicalPositionMs = logicalPositionMs,
                durationMs = durationMs,
                isPlaying = isPlaying,
                isSeeking = isSeeking,
                isMuted = isMuted,
                stepMs = stepMs,
                stepMode = stepMode,
                referenceFrameRate = referenceFrameRate,
                playbackSpeed = playbackSpeed,
                onPlaybackSpeedChange = onPlaybackSpeedChange,
                onPlayPause = onPlayPause,
                onStep = onStep,
                onSeek = onSeek,
                onSeekStart = onSeekStart,
                onSeekPreview = onSeekPreview,
                onSeekCommit = onSeekCommit,
                onSeekEnd = onSeekEnd,
                onSeekCancel = onSeekCancel,
                loopStartMs = loopStartMs,
                loopEndMs = loopEndMs,
                seekPreview = seekPreview,
                showSeekPreview = showSeekPreview,
                seekPreviewPositionMs = seekPreviewPositionMs,
                onMuteChange = onMuteChange,
                onAddMarker = { onAddMarker("标记") },
                markers = markers,
                audioSource = audioSource,
                audioVolumePercent = audioVolumePercent,
                onAudioSourceChange = onAudioSourceChange,
                onAudioVolumeChange = onAudioVolumeChange,
                videos = videos,
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)
                .padding(bottom = 4.dp),
        ) {
            workspace()
            transport()
        }
            }
        }
        }
    }
    if (showMoreActions) {
        val density = LocalDensity.current
        Popup(
            alignment = Alignment.TopEnd,
            offset = IntOffset(with(density) { (-12).dp.roundToPx() }, with(density) { 64.dp.roundToPx() }),
            onDismissRequest = { showMoreActions = false },
        ) {
            Surface(
                modifier = Modifier.width(190.dp),
                shape = RoundedCornerShape(9.dp),
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 8.dp,
            ) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    TopMoreMenuItem(Icons.Default.PhotoCamera, "保存参考帧") {
                        showMoreActions = false
                        onCaptureReferenceFrame()
                    }
                    TopMoreMenuItem(Icons.Default.Analytics, "保存差异图") {
                        showMoreActions = false
                        onSaveDifferenceFrame()
                    }
                    TopMoreMenuItem(Icons.Default.FolderOpen, "重新选择视频") {
                        showMoreActions = false
                        onChooseVideos()
                    }
                }
            }
        }
    }
    if (layout == WorkspaceLayout.DESKTOP && controlDrawerOpen) {
        Dialog(
            onDismissRequest = { onControlDrawerOpenChange(false) },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(Modifier.fillMaxSize()) {
                Surface(
                    Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(380.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 12.dp,
                ) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        controlDrawerContent()
                    }
                }
            }
        }
    }
    if (showDecoderSheet) {
        ModalBottomSheet(onDismissRequest = { showDecoderSheet = false }) {
            Text("解码方式", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(24.dp, 8.dp))
            Text("切换后重建播放器并保留当前观察状态",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            com.example.videocompare.playback.DecoderMode.entries.forEach { mode ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        onDecoderModeChange(mode)
                        showDecoderSheet = false
                    }.padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                        Text(mode.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (mode == decoderMode) Text("已选", color = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}


@Composable
private fun ParamRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onRightBoxPosition: (Offset) -> Unit = {},
    onTap: (Offset) -> Unit,
) {
    Row(
        modifier.fillMaxWidth().padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        // 只有右侧选项区（当前值 + 箭头）可点击触发，label 区域不触发
        Box(
            Modifier
                .onGloballyPositioned { onRightBoxPosition(it.positionInParent()) }
                .clip(RoundedCornerShape(8.dp))
                .pointerInput(label) {
                    detectTapGestures { offset -> onTap(offset) }
                }
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(value, fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Icon(Icons.Default.ArrowDropDown, "切换", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** 参数行 + 点击位置弹出的下拉菜单（anchor 精确到点击点） */
@Composable
private fun ParamRowMenu(
    label: String,
    value: String,
    content: @Composable (dismiss: () -> Unit) -> Unit,
) {
    Box(Modifier.fillMaxWidth()) {
        var open by remember { mutableStateOf(false) }
        var tapOffset by remember { mutableStateOf(Offset.Zero) }
        var rightBoxPos by remember { mutableStateOf(Offset.Zero) }
        var rowHeightPx by remember { mutableStateOf(0f) }
        ParamRow(
            label,
            value,
            modifier = Modifier.onGloballyPositioned { rowHeightPx = it.size.height.toFloat() },
            onRightBoxPosition = { rightBoxPos = it },
        ) {
            tapOffset = it
            open = true
        }
        if (open) {
            val density = LocalDensity.current
            val cfg = LocalConfiguration.current
            val screenW = with(density) { cfg.screenWidthDp.dp.toPx() }
            val screenH = with(density) { cfg.screenHeightDp.dp.toPx() }
            // 估算菜单尺寸
            val estW = 240f
            val estH = 280f
            // 定位：统一弹在选项上方（不遮选项）；x 对齐点击处
            val clickX = rightBoxPos.x + tapOffset.x
            val offsetX = when {
                clickX + estW < screenW -> clickX
                clickX - estW > 0f -> clickX - estW
                else -> 0f
            }
            Popup(
                // BottomStart：Popup 底边贴整行底，再上移行高+8 → Popup 底在行顶上方 8px，向上展开不遮选项
                alignment = Alignment.BottomStart,
                offset = IntOffset(offsetX.roundToInt(), -(rowHeightPx.roundToInt() + 8)),
                onDismissRequest = { open = false },
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shadowElevation = 8.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    // 不设 IntrinsicSize.Min / 固定宽：内容自然撑开，永不截断
                    Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                        content { open = false }
                    }
                }
            }
        }
    }
}

/** 菜单项：宽度随内容自然撑开（去掉 wrapContentWidth/截断，不再出现 "..."） */
@Composable
private fun CompactMenuItem(text: String, onClick: () -> Unit, selected: Boolean = false) {
    Text(
        text,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        fontSize = 13.sp,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
    )
}

private fun stepValue(stepMode: StepMode, stepMs: Long, referenceFrameRate: Float?): String = when (stepMode) {
    StepMode.TIME -> "时间 · ${formatStep(stepMs)}"
    StepMode.FRAME -> "逐帧${referenceFrameRate?.let { " · ${it.toInt()}fps" } ?: ""}"
}

@Composable
private fun VideoWorkspace(
    videos: List<CompareVideo>,
    isLandscape: Boolean,
    isPlaying: Boolean,
    isSeeking: Boolean,
    isVideoOverlayEnabled: Boolean,
    displayMode: ComparisonDisplayMode,
    liveComparisonMode: LiveComparisonMode,
    inspectionMode: InspectionMode,
    onReferenceSourceChange: (String) -> Unit,
    onRoleChange: (String, SourceRole) -> Unit,
    offsetsMs: Map<String, Long>,
    onOffsetChange: (String, Long) -> Unit,
    roiRect: RectF?,
    onRoiChange: (RectF?) -> Unit,
    isRoiMode: Boolean,
    blinkIntervalMs: Long,
    playbackTelemetry: Map<String, com.example.videocompare.playback.PlaybackTelemetry>,
    performanceOverlayEnabled: Boolean,
    analysisTargetSource: String?,
    performanceStates: Map<String, com.example.videocompare.playback.PerformanceSessionState>,
    readyStates: Map<String, Boolean>,
    syncTelemetry: Map<String, com.example.videocompare.playback.SyncTelemetry>,
    blockedStates: Map<String, String>,
) {
    SharedComparisonSurface(
        videos = videos,
        isPlaying = isPlaying,
        isSeeking = isSeeking,
        displayMode = displayMode,
        inspectionMode = null,
        liveComparisonMode = liveComparisonMode,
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
    )
}

@Composable
private fun TransportBar(
    logicalPositionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isSeeking: Boolean,
    isMuted: Boolean,
    stepMs: Long,
    stepMode: StepMode,
    referenceFrameRate: Float?,
    playbackSpeed: Float,
    onPlaybackSpeedChange: (Float) -> Unit,
    onPlayPause: () -> Unit,
    onStep: (Long) -> Unit,
    onSeek: (Long) -> Unit,
    onSeekStart: () -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
    onSeekEnd: () -> Unit,
    onSeekCancel: () -> Unit,
    loopStartMs: Long,
    loopEndMs: Long,
    seekPreview: SeekPreviewFrames?,
    showSeekPreview: Boolean,
    seekPreviewPositionMs: Long,
    onMuteChange: (Boolean) -> Unit,
    onAddMarker: () -> Unit,
    markers: List<com.example.videocompare.session.ObservationMarker>,
    audioSource: String,
    audioVolumePercent: Long,
    onAudioSourceChange: (String) -> Unit,
    onAudioVolumeChange: (Long) -> Unit,
    videos: List<CompareVideo>,
) {
    var audioSourceMenuOpen by remember { mutableStateOf(false) }
    var volumeMenuOpen by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
            val displayPositionMs = if (isSeeking) seekPreviewPositionMs else logicalPositionMs
            Row(verticalAlignment = Alignment.Bottom) {
                Text(formatTime(displayPositionMs), fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                Text(" / ${formatTime(durationMs)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                Spacer(Modifier.weight(1f))
                Box(Modifier.clip(RoundedCornerShape(8.dp)).clickable { audioSourceMenuOpen = true }.padding(horizontal = 6.dp, vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(Icons.Default.Headphones, "监听音频源", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                        Icon(Icons.Default.ArrowDropDown, "切换音频源", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    }
                }
                if (audioSourceMenuOpen) {
                    Popup(
                        alignment = Alignment.TopEnd,
                        offset = IntOffset(0, 8),
                        onDismissRequest = { audioSourceMenuOpen = false },
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 6.dp,
                        ) {
                            Column(Modifier.padding(vertical = 4.dp)) {
                                videos.forEach { video ->
                                    val name = video.metadata?.displayName ?: "视频 ${video.id.substringAfterLast('-').toInt() + 1}"
                                    Text(
                                        name,
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable { onAudioSourceChange(video.id); audioSourceMenuOpen = false }.padding(horizontal = 14.dp, vertical = 8.dp),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (video.id == audioSource) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
                val effectiveStep = if (stepMode == StepMode.FRAME) FrameStepPolicy.stepMs(referenceFrameRate) else stepMs
                val frameText = referenceFrameRate?.let { " · 帧 ${FrameStepPolicy.frameIndex(displayPositionMs, it)}" }.orEmpty()
                Text("${InspectionSettings.stepLabel(stepMode, effectiveStep)}$frameText", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(Modifier.fillMaxWidth().height(28.dp)) {
                ProgressTrack(
                    displayPositionMs,
                    durationMs,
                    markers,
                    onSeekPreview,
                    onSeekCommit,
                    onSeekStart,
                    onSeekEnd,
                    onSeekCancel,
                    loopStartMs,
                    loopEndMs,
                    Modifier.fillMaxSize(),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                val effectiveStep = if (stepMode == StepMode.FRAME) FrameStepPolicy.stepMs(referenceFrameRate) else stepMs
                IconButton(onClick = { onStep(-1L) }, modifier = Modifier.size(42.dp)) { Icon(Icons.Default.SkipPrevious, "后退 $effectiveStep 毫秒", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                Box(
                    Modifier.size(46.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(onClick = onPlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, if (isPlaying) "暂停" else "播放", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(27.dp))
                }
                IconButton(onClick = { onStep(1L) }, modifier = Modifier.size(42.dp)) { Icon(Icons.Default.SkipNext, "前进 $effectiveStep 毫秒", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                Spacer(Modifier.weight(1f))
                Box {
                    var volBoxPos by remember { mutableStateOf(Offset.Zero) }
                    var volBoxHeight by remember { mutableStateOf(0f) }
                    Box(
                        Modifier
                            .onGloballyPositioned {
                                volBoxPos = it.positionInParent()
                                volBoxHeight = it.size.height.toFloat()
                            }
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { volumeMenuOpen = true }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (isMuted || audioVolumePercent == 0L) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            "音量",
                            tint = if (isMuted || audioVolumePercent == 0L) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    if (volumeMenuOpen) {
                        // BottomEnd：Popup 底边贴按钮底，再上移按钮高+8 → Popup 底在按钮顶上方 8px，向上展开不覆盖按钮
                        Popup(
                            alignment = Alignment.BottomEnd,
                            offset = IntOffset(0, -volBoxHeight.roundToInt() - 8),
                            onDismissRequest = { volumeMenuOpen = false },
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                shadowElevation = 6.dp,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
                                    Box(Modifier.clip(RoundedCornerShape(8.dp)).clickable { onMuteChange(!isMuted) }.padding(2.dp)) {
                                        Icon(
                                            if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                            if (isMuted) "取消静音" else "静音",
                                            tint = if (isMuted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    Slider(
                                        value = audioVolumePercent.toFloat(),
                                        onValueChange = { v ->
                                            onAudioVolumeChange(v.toLong())
                                            if (v > 0f && isMuted) onMuteChange(false)
                                        },
                                        valueRange = 0f..100f,
                                        modifier = Modifier.width(130.dp),
                                    )
                                    Text("$audioVolumePercent%", style = MaterialTheme.typography.labelSmall, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }
                    Box(
                        Modifier.clip(RoundedCornerShape(8.dp)).clickable { onPlaybackSpeedChange(PlaybackSpeedPolicy.next(playbackSpeed)) }.padding(horizontal = 8.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${playbackSpeed}x", style = MaterialTheme.typography.labelMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Box(
                        Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAddMarker).padding(horizontal = 8.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("M", style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                            Text("标记", style = MaterialTheme.typography.labelMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
            }
        }
        }
        if (showSeekPreview && seekPreview != null) {
            SeekPreviewStrip(
                seekPreview,
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-82).dp)
                    .zIndex(3f),
            )
        }
    }
}

@Composable
private fun ProgressTrack(
    positionMs: Long,
    durationMs: Long,
    markers: List<com.example.videocompare.session.ObservationMarker>,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
    onSeekStart: () -> Unit,
    onSeekEnd: () -> Unit,
    onSeekCancel: () -> Unit,
    loopStartMs: Long,
    loopEndMs: Long,
    modifier: Modifier = Modifier,
) {
    val fraction = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    BoxWithConstraints(
        modifier.padding(vertical = 6.dp).pointerInput(durationMs) {
            val dragSlopPx = 10.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                fun positionFor(x: Float): Long =
                    (durationMs * (x / size.width)).toLong().coerceIn(0L, durationMs)

                onSeekStart()
                var latestPosition = positionFor(down.position.x)
                // 位移超过阈值才算拖动：点击（无移动）不请求预览图，只直接 seek
                var previewRequested = false
                var finished = false
                while (!finished) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull() ?: break
                    when {
                        change.changedToUp() -> {
                            onSeekCommit(latestPosition)
                            onSeekEnd()
                            finished = true
                        }
                        change.pressed -> {
                            if (kotlin.math.abs(change.position.x - down.position.x) >= dragSlopPx) {
                                previewRequested = true
                            }
                            if (previewRequested) {
                                latestPosition = positionFor(change.position.x)
                                onSeekPreview(latestPosition)
                            }
                            change.consume()
                        }
                    }
                }
            }
        },
    ) {
        Box(Modifier.fillMaxWidth().height(5.dp).align(Alignment.Center).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(50)))
        Box(Modifier.fillMaxWidth(fraction).height(5.dp).align(Alignment.CenterStart).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50)))
        Box(
            Modifier.size(15.dp).align(Alignment.CenterStart).offset(x = maxWidth * fraction - 7.5.dp)
                .border(2.dp, MaterialTheme.colorScheme.surface, RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50)),
        )
        if (loopStartMs >= 0L && loopEndMs > loopStartMs && durationMs > 0L) {
            // A-B 循环区间：半透明高亮 + 起止边界竖线
            val startFraction = (loopStartMs.toFloat() / durationMs).coerceIn(0f, 1f)
            val endFraction = (loopEndMs.toFloat() / durationMs).coerceIn(startFraction, 1f)
            Box(
                Modifier.fillMaxHeight()
                    .align(Alignment.CenterStart)
                    .offset(x = maxWidth * startFraction)
                    .width(maxWidth * (endFraction - startFraction))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
            )
            Box(Modifier.size(2.dp, 12.dp).align(Alignment.CenterStart).offset(x = maxWidth * startFraction - 1.dp).background(MaterialTheme.colorScheme.primary))
            Box(Modifier.size(2.dp, 12.dp).align(Alignment.CenterStart).offset(x = maxWidth * endFraction - 1.dp).background(MaterialTheme.colorScheme.primary))
        }
        markers.filter { it.positionMs in 0L..durationMs && durationMs > 0L }.forEach { marker ->
            val markerFraction = marker.positionMs.toFloat() / durationMs.toFloat()
            Box(
                Modifier.size(8.dp)
                    .align(Alignment.CenterStart)
                    .offset(x = maxWidth * markerFraction - 4.dp)
                    .background(MaterialTheme.colorScheme.tertiary, RoundedCornerShape(50)),
            )
        }
    }
}

@Composable
private fun SeekPreviewStrip(preview: SeekPreviewFrames, modifier: Modifier = Modifier) {
    val frames = preview.frames
    Surface(
        modifier = modifier.height(78.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            frames.forEach { frame ->
                PreviewFrame(frame.bitmap, frame.label, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PreviewFrame(bitmap: android.graphics.Bitmap, label: String, modifier: Modifier) {
    Box(modifier.aspectRatio(16f / 9f).clip(MaterialTheme.shapes.small)) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "$label 预览帧",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Text(
            label,
            modifier = Modifier.padding(4.dp),
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun FocusPageBar(selected: ComparePage, onSelect: (ComparePage) -> Unit) {
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.fillMaxWidth().padding(5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ComparePage.entries.forEach { page ->
                Surface(
                    onClick = { onSelect(page) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected == page) MaterialTheme.colorScheme.primary else Color.Transparent,
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (page == ComparePage.WORKSPACE) Icons.Default.Compare else Icons.Default.Visibility,
                            page.label,
                            tint = if (selected == page) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            " ${page.label}",
                            fontSize = 12.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            color = if (selected == page) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)

private object PlaybackSpeedPolicy {
    private val speeds = listOf(0.25f, 0.5f, 1f, 1.5f, 2f)
    fun next(current: Float): Float {
        val index = speeds.indexOfFirst { it >= current }
        return speeds[(index + 1) % speeds.size]
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VideoPane(
    video: CompareVideo,
    modifier: Modifier,
    onReferenceSourceChange: (String) -> Unit,
    onRoleChange: (String, SourceRole) -> Unit,
    offsetMs: Long,
    onOffsetChange: (String, Long) -> Unit,
    isPlaying: Boolean,
    isSeeking: Boolean,
    isGrid: Boolean,
    isVideoOverlayEnabled: Boolean,
    roiRect: RectF?,
    onRoiChange: (RectF?) -> Unit,
    isRoiMode: Boolean,
    errorMessage: String? = null,
    performanceOverlayEnabled: Boolean = false,
    performanceState: com.example.videocompare.playback.PerformanceSessionState? = null,
    isReady: Boolean = false,
    blockedMessage: String? = null,
    telemetry: com.example.videocompare.playback.PlaybackTelemetry = com.example.videocompare.playback.PlaybackTelemetry(),
    syncTelemetry: com.example.videocompare.playback.SyncTelemetry = com.example.videocompare.playback.SyncTelemetry(),
    forceTextureView: Boolean = false,
    isInspectionTarget: Boolean = false,
    inspectionMode: InspectionMode? = null,
    wipePosition: Long = 50L,
) {
    var zoomScale by remember(video.id) { mutableStateOf(1f) }
    var zoomOffset by remember(video.id) { mutableStateOf(Offset.Zero) }
    var roiStart by remember(video.id) { mutableStateOf<Offset?>(null) }
    var roiEnd by remember(video.id) { mutableStateOf<Offset?>(null) }
    val transformableState = rememberTransformableState { zoomChange, panChange, _ ->
        zoomScale = VideoZoomPolicy.clampScale(zoomScale * zoomChange)
        if (zoomScale > 1f) zoomOffset += panChange else zoomOffset = Offset.Zero
    }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .then(if (isInspectionTarget) Modifier.border(2.dp, Color(0xFFFFD179), RoundedCornerShape(16.dp)) else Modifier)
            .then(if (isInspectionTarget && inspectionMode == InspectionMode.OVERLAY) Modifier.graphicsLayer(alpha = 0.55f) else Modifier),
        shape = RoundedCornerShape(16.dp),
         color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp,
    ) {
        Column {
            // Measure the frame height from the card width so every card gets the same stable slot.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val frameHeight = maxWidth * 0.5625f
                Box(
                    Modifier.fillMaxWidth().height(frameHeight)
                        .then(if (!isRoiMode) Modifier.transformable(transformableState) else Modifier)
                        .pointerInput(video.id, isRoiMode, roiRect) {
                            detectTapGestures(onDoubleTap = {
                                zoomScale = 1f
                                zoomOffset = Offset.Zero
                                onRoiChange(null)
                            })
                        }
                        .pointerInput(video.id, isRoiMode) {
                            if (isRoiMode) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        roiStart = offset
                                        roiEnd = offset
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        roiEnd = change.position
                                    },
                                    onDragEnd = {
                                        val start = roiStart
                                        val end = roiEnd
                                        if (start != null && end != null) {
                                            val left = minOf(start.x, end.x) / size.width
                                            val top = minOf(start.y, end.y) / size.height
                                            val right = maxOf(start.x, end.x) / size.width
                                            val bottom = maxOf(start.y, end.y) / size.height
                                            if (right - left > 0.02f && bottom - top > 0.02f) {
                                                onRoiChange(RectF(left, top, right, bottom))
                                            }
                                        }
                                        roiStart = null
                                        roiEnd = null
                                    },
                                )
                            }
                        },
                ) {
                    VideoPreview(
                        video,
                        Modifier.fillMaxSize().graphicsLayer(
                            scaleX = zoomScale,
                            scaleY = zoomScale,
                            translationX = zoomOffset.x,
                            translationY = zoomOffset.y,
                        ),
                        forceTextureView = forceTextureView,
                    )
                    if (VideoOverlayPolicy.shouldShow(isEnabled = isVideoOverlayEnabled)) {
                        VideoMetadataOverlay(video, onRoleChange)
                    }
                    if (blockedMessage != null || errorMessage != null) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = Color(0xCC000000),
                        ) {
                            Column(
                                Modifier.fillMaxSize().padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(if (blockedMessage != null) "无法播放" else "加载失败", color = Color.White, style = MaterialTheme.typography.titleMedium)
                                Text(blockedMessage ?: errorMessage.orEmpty(), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                                TextButton(
                                    onClick = { if (blockedMessage == null) video.player.prepare() },
                                    modifier = Modifier.padding(top = 12.dp),
                                ) {
                                    Text(if (blockedMessage == null) "重试" else "关闭", color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    } else if (BufferingIndicatorPolicy.shouldShow(isPlaying, isSeeking, video.player.playbackState)) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(32.dp).align(Alignment.Center),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 3.dp,
                        )
                    }
                    if (zoomScale > 1f) {
                        Text(
                            "${"%.1f".format(zoomScale)}x",
                            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    val currentRoi = roiRect
                    if (currentRoi != null) {
                        Canvas(Modifier.fillMaxSize()) {
                            drawRect(
                                color = Color(0x80FFFFFF),
                                topLeft = Offset(currentRoi.left * size.width, currentRoi.top * size.height),
                                size = androidx.compose.ui.geometry.Size(
                                    currentRoi.width() * size.width,
                                    currentRoi.height() * size.height,
                                ),
                                style = Stroke(2.dp.toPx()),
                            )
                        }
                    }
                    if (roiStart != null && roiEnd != null) {
                        Canvas(Modifier.fillMaxSize()) {
                            val start = roiStart!!
                            val end = roiEnd!!
                            drawRect(
                                color = Color(0x8000FF00),
                                topLeft = Offset(minOf(start.x, end.x), minOf(start.y, end.y)),
                                size = androidx.compose.ui.geometry.Size(
                                    kotlin.math.abs(end.x - start.x),
                                    kotlin.math.abs(end.y - start.y),
                                ),
                                style = Stroke(2.dp.toPx()),
                            )
                        }
                    }
                    if (isInspectionTarget && inspectionMode == InspectionMode.WIPE) {
                        val wipeX = wipePosition.coerceIn(0L, 100L) / 100f
                        Canvas(Modifier.fillMaxSize()) {
                            val x = size.width * wipeX
                            drawLine(
                                color = Color(0xFFFFD179),
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = 3.dp.toPx(),
                            )
                        }
                        Text(
                            "擦除对比 ${wipePosition}%",
                            modifier = Modifier.align(Alignment.TopCenter).padding(6.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    if (isInspectionTarget && inspectionMode == InspectionMode.HEATMAP) {
                        Canvas(Modifier.fillMaxSize()) {
                            drawRect(
                                brush = androidx.compose.ui.graphics.Brush.linearGradient(
                                    colors = listOf(
                                        Color(0x3300C8FF),
                                        Color(0x33FF8C00),
                                        Color(0x66FF3B30),
                                    ),
                                ),
                            )
                        }
                        Text(
                            "热力图 · 打开暂停帧检查查看像素级差异",
                            modifier = Modifier.align(Alignment.TopCenter).padding(6.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    if (performanceOverlayEnabled) {
                        PerformanceStrip(
                            performance = performanceState,
                            telemetry = telemetry.copy(errorMessage = errorMessage ?: telemetry.errorMessage),
                            sync = syncTelemetry,
                            sourceFrameRate = video.metadata?.frameRate,
                            isReady = isReady,
                            isPlaying = isPlaying,
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun VideoMetadataOverlay(video: CompareVideo, onRoleChange: (String, SourceRole) -> Unit) {
    var showRoleDialog by remember(video.id) { mutableStateOf(false) }
    val details = video.metadata?.let {
        VideoMetadataLabel.format(it.width, it.height, it.mimeType, it.frameRate, it.bitrateBps)
    }
        ?: video.player.videoSize.height.takeIf { it > 0 }?.let { "${it}p" }
        ?: ""
    // 参考路固定 REF；非参考路显示实际角色（超分/补帧），未设置时显示 CMP
    val roleLabel = if (video.isReference) "REF" else video.role.takeIf { it != SourceRole.REF }?.label ?: "CMP"
    Row(
        Modifier.fillMaxWidth().padding(start = 10.dp, top = 6.dp, end = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 左侧信息徽章：● 圆点 + 角色 + 参数；点击可分配角色（跟随角色变化，参考路青点）
        Surface(
            onClick = { showRoleDialog = true },
            shape = RoundedCornerShape(6.dp),
            color = Color.Black.copy(alpha = 0.55f),
        ) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("●", color = if (video.isReference) Color(0xFF7FC8FF) else Color(0xFFFFD28A), style = MaterialTheme.typography.labelSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text(" $roleLabel", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                if (details.isNotEmpty()) {
                    Text(" · $details", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    if (showRoleDialog) {
        AlertDialog(
            onDismissRequest = { showRoleDialog = false },
            title = { Text("选择角色") },
            text = {
                Column {
                    SourceRole.entries.forEach { role ->
                        TextButton(onClick = { onRoleChange(video.id, role); showRoleDialog = false }) {
                            Text(role.label)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showRoleDialog = false }) { Text("取消") } },
        )
    }
}

@Composable
internal fun PerformanceStrip(
    performance: com.example.videocompare.playback.PerformanceSessionState?,
    telemetry: com.example.videocompare.playback.PlaybackTelemetry,
    sync: com.example.videocompare.playback.SyncTelemetry,
    sourceFrameRate: Float?,
    isReady: Boolean,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val display = com.example.videocompare.playback.PerformanceDisplayPolicy.build(
        performance,
        telemetry,
        sync,
        sourceFrameRate,
        isReady,
        isPlaying,
    )
    val anomaly = display.state == "缓冲" || display.state == "错误" || display.state == "未就绪" || display.state == "异常" || display.state == "注意"
    val statusColor = when (performance?.status) {
            com.example.videocompare.playback.PerformanceStatus.ERROR -> Color(0xFFFF9C9C)
            com.example.videocompare.playback.PerformanceStatus.WARNING -> Color(0xFFFFD28A)
            else -> Color.White
        }
    Row(modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        PerfCapsule("${display.actualFps} fps", statusColor)
        if (display.droppedFrames != "--") PerfCapsule("掉帧 ${display.droppedFrames}", Color.White)
        if (display.drift != "--") PerfCapsule("漂移 ${display.drift}", if (anomaly) statusColor else Color(0xFF7EE2A8))
        val stateCapsule = buildList {
            // 状态异常（注意/缓冲/错误等）时不再并列显示纠偏状态：
            // “无纠偏”（同步维度）与“注意”（性能维度）并列读起来像自相矛盾
            if (anomaly) add(display.state) else if (display.correction != "--") add(display.correction)
        }
        stateCapsule.forEach { PerfCapsule(it, if (anomaly) statusColor else Color.White) }
    }
}

@Composable
private fun PerfCapsule(text: String, contentColor: Color) {
    Surface(shape = RoundedCornerShape(6.dp), color = Color.Black.copy(alpha = 0.55f)) {
        Text(
            text,
            Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
        )
    }
}

private fun statusLabel(status: com.example.videocompare.playback.PerformanceStatus): String = when (status) {
    com.example.videocompare.playback.PerformanceStatus.NORMAL -> "正常"
    com.example.videocompare.playback.PerformanceStatus.WARNING -> "注意"
    com.example.videocompare.playback.PerformanceStatus.ERROR -> "异常"
}

@Composable
internal fun VideoPreview(
    video: CompareVideo,
    modifier: Modifier,
    forceTextureView: Boolean = false,
) {
    Box(modifier.background(Color.Black, RectangleShape)) {
        AndroidView(
                factory = { context ->
                    val layout = when {
                        forceTextureView -> com.example.videocompare.R.layout.view_player_texture
                        video.metadata?.dynamicRange != com.example.videocompare.playback.VideoDynamicRange.SDR -> com.example.videocompare.R.layout.view_player_surface
                        else -> com.example.videocompare.R.layout.view_player_texture
                    }
                    android.view.LayoutInflater.from(context)
                        .inflate(layout, null, false)
                        .let { it as PlayerView }
                        .apply { player = video.player }
                },
            update = { it.player = video.player },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private fun formatTime(timeMs: Long): String {
    if (timeMs == Long.MAX_VALUE) return "--:--"
    val totalSeconds = timeMs / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%02d:%02d".format(minutes, seconds)
}

private fun formatStep(stepMs: Long): String = if (stepMs >= 1_000L) "${stepMs / 1_000L} 秒" else "$stepMs 毫秒"
