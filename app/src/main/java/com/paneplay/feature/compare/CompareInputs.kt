package com.paneplay.feature.compare

import androidx.compose.runtime.mutableStateOf
import com.paneplay.analysis.FramePair
import com.paneplay.navigation.AppDestination
import com.paneplay.playback.SourceRole
import com.paneplay.playback.StepMode
import com.paneplay.ui.glass.PanelGlassMode
import com.paneplay.ui.glass.SliderGlassMode
import com.paneplay.ui.glass.ToolbarGlassMode

/*
 * 对比页的入参分组（2026-12-03，对应 AGENTS「界面入参按概念收组」）。
 *
 * 原来 `CompareScreen` 有 129 个平铺形参、`CompareScreenArgs` 有 129 个同构字段：
 * 加一项要同时改签名、Args、转发三处，漏一处只在编译期事后才知道。
 * 分组解决的是「调用侧要列 129 个名字」，函数体仍按原名读（顶部本地别名）。
 */

@androidx.compose.runtime.Immutable
data class CompareShell(
    val destination: AppDestination,
    val predictiveBackProgress: androidx.compose.runtime.State<Float> = androidx.compose.runtime.mutableStateOf(0f),
    val predictiveFling: androidx.compose.runtime.State<Float> = androidx.compose.runtime.mutableStateOf(0f),
    val predictiveFlipOn: Boolean = false,
    val predictiveClosing: AppDestination = AppDestination.COMPARE,
    val entryProgress: androidx.compose.runtime.State<Float> = androidx.compose.runtime.mutableStateOf(0f),
    val entryActive: Boolean = false,
    val onNavigate: (AppDestination) -> Unit,
    val controlDrawerOpen: Boolean,
    val onControlDrawerOpenChange: (Boolean) -> Unit,
    val predictiveBackEnabled: Boolean,
    val settingsOpen: Boolean,
    val onOpenSettings: () -> Unit,
    val onReturnHome: () -> Unit,
    val sessionName: String = "",
)

@androidx.compose.runtime.Immutable
data class CompareSession(
    val videos: List<CompareVideo>,
    val orderListVideos: List<CompareVideo> = videos,
    val onMoveVideo: (fromSlot: Int, toSlot: Int) -> Unit = { _, _ -> },
    val onRenameVideo: (videoId: String, name: String) -> Unit = { _, _ -> },
    val canAddVideo: Boolean = false,
    val canHideVideo: Boolean = false,
    val canDeleteVideo: Boolean = false,
    val onToggleHidden: (videoId: String) -> Unit = {},
    val onDeleteVideo: (videoId: String) -> Unit = {},
    val pendingVideoDeletes: Set<String> = emptySet(),
    val onUndoVideoDelete: (videoId: String) -> Unit = {},
    val onAddVideos: () -> Unit = {},
    val onReplaceSource: (String) -> Unit,
    val onReloadSource: (String) -> Unit = {},
    val onReferenceSourceChange: (String) -> Unit,
    val offsetsMs: Map<String, Long>,
    val onOffsetChange: (String, Long) -> Unit,
    val onRoleChange: (String, SourceRole) -> Unit,
)

@androidx.compose.runtime.Immutable
data class CompareTransport(
    val anySourcePlaying: Boolean,
    val allEnded: Boolean,
    val isSeeking: Boolean,
    val isMuted: Boolean,
    val onPlayPause: () -> Unit,
    val playbackSpeed: Float,
    val onPlaybackSpeedChange: (Float) -> Unit,
    val holdSpeed: Float,
    val onHoldSpeedChange: (Float) -> Unit,
    val stepMs: Long,
    val stepMode: StepMode,
    val stepFrames: Int,
    val referenceFrameRate: Float?,
    val onStepModeChange: (StepMode) -> Unit,
    val onStepChange: (Long) -> Unit,
    val onStepFramesChange: (Int) -> Unit = {},
    val onMuteChange: (Boolean) -> Unit,
    val audioVolumePercent: Long,
    val onAudioVolumeChange: (Long) -> Unit,
    val onSyncRestore: () -> Unit,
    val allSourcesAsync: Boolean,
    val onScopeChange: (Boolean) -> Unit,
    val autoReplay: Boolean = false,
    val onAutoReplayChange: (Boolean) -> Unit = {},
    val resizeMode: Int,
    val onResizeModeChange: (Int) -> Unit = {},
    val onToggleScreenOrientation: () -> Unit = {},
    val screenOrientation: Int = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
    val onScreenOrientationChange: (Int) -> Unit = {},
    val controls: PerVideoControls,
)

@androidx.compose.runtime.Immutable
data class CompareAppearance(
    val toolbarConfig: ToolbarConfig,
    val toolbarGlassMode: ToolbarGlassMode,
    val panelGlassMode: PanelGlassMode?,
    val sliderGlassMode: SliderGlassMode,
    val displayMode: ComparisonDisplayMode,
    val onDisplayModeChange: (ComparisonDisplayMode) -> Unit,
    val overlayOpacity: Long,
    val onOverlayOpacityChange: (Long) -> Unit,
    val isVideoOverlayEnabled: Boolean,
    val onVideoOverlayEnabledChange: (Boolean) -> Unit,
    val performanceOverlayEnabled: Boolean,
    val onPerformanceOverlayEnabledChange: (Boolean) -> Unit,
    val blinkIntervalMs: Long,
    val onBlinkIntervalChange: (Long) -> Unit,
    val inspectionMode: InspectionMode,
    val onInspectionModeChange: (InspectionMode) -> Unit,
    val pairOrientation: PairOrientation,
    val onPairOrientationChange: (PairOrientation) -> Unit,
)

@androidx.compose.runtime.Immutable
data class CompareLoops(
    val loopDraftStartMs: Long,
    val loopDraftEndMs: Long,
    val loopRanges: List<com.paneplay.session.LoopRange>,
    val activeLoopIndex: Int,
    val onStartLoopRecording: () -> Unit,
    val loopRecordPhase: LoopRecordingPhase,
    val onLoopRecordStart: () -> Unit,
    val onLoopRecordEnd: () -> Unit,
    val onLoopRecordCommit: () -> Unit,
    val onToggleLoop: (Int) -> Unit,
    val onDeleteLoop: (Int) -> Unit,
    val onClearLoop: () -> Unit,
    val pendingLoopDeletes: List<com.paneplay.session.LoopRange> = emptyList(),
    val onUndoLoopDelete: (com.paneplay.session.LoopRange) -> Unit = {},
    val pendingLoopClearCount: Int,
    val onUndoLoopClear: () -> Unit,
    val onUpdateLoop: (Int, com.paneplay.session.LoopRange) -> Unit = { _, _ -> },
)

@androidx.compose.runtime.Immutable
data class CompareInspection(
    val inspectionPositionMs: Long,
    val analysisTargetSource: String?,
    val onAnalysisTargetChange: (String) -> Unit,
    val isFrameOperationRunning: Boolean,
    val frameInspectionPair: FramePair?,
    val onSaveObservation: () -> Unit,
    val markers: List<com.paneplay.session.ObservationMarker>,
    val onAddMarker: (String) -> Unit,
    val onAddMarkerAtPosition: (Long) -> Unit,
    val onDeleteMarker: (Int) -> Unit,
    val pendingMarkerDeletes: List<com.paneplay.session.ObservationMarker> = emptyList(),
    val onUndoMarkerDelete: (com.paneplay.session.ObservationMarker) -> Unit = {},
    val onUpdateMarkerNote: (Int, String) -> Unit,
    val onSeekMarker: (Long) -> Unit,
    val gestureSettings: com.paneplay.playback.GestureSettings,
    val onGestureSettingsChange: (com.paneplay.playback.GestureSettings) -> Unit,
    val activeOperationMessage: String?,
)

@androidx.compose.runtime.Immutable
data class CompareTelemetry(
    val playbackTelemetry: Map<String, com.paneplay.playback.PlaybackTelemetry>,
    val syncTelemetry: Map<String, com.paneplay.playback.SyncTelemetry>,
    val performanceStates: Map<String, com.paneplay.playback.PerformanceSessionState>,
    val readyStates: Map<String, Boolean>,
    val blockedStates: Map<String, String>,
)

@androidx.compose.runtime.Immutable
data class CompareNotices(
    val statusMessage: String?,
    val onDismissStatus: () -> Unit,
    val panelMessage: String?,
    val panelMessageAction: String?,
    val panelMessageSection: PanelMessageSection? = null,
    val onPanelMessageAction: () -> Unit,
    val resumeUndoSeconds: Int = 0,
    val onResumeUndo: () -> Unit = {},
    val onDismissResumeUndo: () -> Unit = {},
)
