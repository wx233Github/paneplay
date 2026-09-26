package com.guanlan.compare.feature.compare

import android.graphics.RectF
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu

import androidx.compose.material3.Badge
import androidx.compose.material3.Switch
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import com.guanlan.compare.navigation.PredictiveBackMotion
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlin.math.roundToInt
import com.guanlan.compare.analysis.AlignmentMode
import com.guanlan.compare.diagnostics.RuntimeLog
import com.guanlan.compare.diagnostics.RecompositionProbe
import com.guanlan.compare.BuildConfig
import com.guanlan.compare.navigation.AppDestination
import com.guanlan.compare.analysis.FramePair
import com.guanlan.compare.analysis.SeekPreviewFrames
import com.guanlan.compare.playback.BufferingIndicatorPolicy
import com.guanlan.compare.playback.FrameStepPolicy
import com.guanlan.compare.playback.GestureZone
import com.guanlan.compare.playback.GestureZonePolicy
import com.guanlan.compare.ui.theme.MediaTokens
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.guanlan.compare.ui.theme.rememberReducedMotion
import com.guanlan.compare.ui.theme.scrollFadeMask
import com.guanlan.compare.ui.theme.Spacing
import com.guanlan.compare.ui.theme.TopLevelSnackbarHost
import com.guanlan.compare.ui.theme.ThemeMode
import com.guanlan.compare.playback.InspectionSettings
import com.guanlan.compare.playback.StepMode
import com.guanlan.compare.playback.VideoDynamicRange
import com.guanlan.compare.media.VideoMetadata
import com.guanlan.compare.media.VideoMetadataLabel
import com.guanlan.compare.playback.OffsetInput
import com.guanlan.compare.playback.SourceRole
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 性能条上提量：视频标识条自带 bottom padding 10dp，性能条 Row 自带 vertical 5dp，
 * 两者叠加是 15dp 空档。上提 -(10 + 5 - 目标间隙 4) = -11dp 收敛到约 4dp 紧贴。
 * 原为 -6dp（只回收了徽章底 padding）→ 实测视觉间隙 9dp，用户报「两个条间距大」。
 */
internal val PerformanceStripOverlapOffset = (-11).dp

/**
 * 顶部两层 overlay 的水平内缩（**唯一真源**）。
 *
 * 真机报障「视频标识条和性能条左侧没有对齐」：标识条内容起点由它自己的外层
 * `padding(start = 10.dp)` 决定，而性能条起点 = 自身内层 `padding(horizontal = 8.dp)`
 * 再加外层补的 `padding(start = 10.dp)`——两条各算各的，于是永远差 2dp（徽章不在时差 8dp）。
 * 现在两条都读这一个常量，任何一条改内缩都会让 `VideoBadgeLayoutTest.leftEdgesAlign` 变红。
 */
internal val OverlayHorizontalInset = 10.dp

data class CompareVideo(
    val id: String,
    val uri: Uri,
    val player: Player,
    val isReference: Boolean,
    val metadata: VideoMetadata?,
    val role: SourceRole,
    /** 播放中平滑实际码率（覆盖元数据声明的不准值）；null=未稳定 */
    val liveBitrateBps: Long? = null,
    /**
     * 会话内**自定义名称**（可空 = 未命名，回落「视频 N」）。
     *
     * ⚠ 只用于显示。禁止拿它做容器 MIME 判定——`VideoMetadata.displayName` 参与
     * `VideoContainerMime.preferFor`/`isVideoUri`，被别名覆盖会让 MPEG-TS 预判失效
     * （每次白费约 2.2 秒扫描）。
     */
    val customName: String? = null,
)

/**
 * 显示用名称：自定义名优先，回落「视频 N」（N 是**身份**序号，不随显示顺序变）。
 *
 * 用身份序号而非格位序号：改顺序不该让某一格的默认名跟着换人，否则用户看到的
 * 「视频 3」会随拖动漂移，和别处（检查页、格上标签）的编号也对不上。
 */
internal fun CompareVideo.displayLabel(): String =
    customName?.takeIf { it.isNotBlank() }
        ?: "视频 ${id.substringAfterLast('-').toIntOrNull()?.plus(1) ?: 1}"

/** 同上，附角色后缀（「· 参考」等），用于格上标签与检查页。 */
internal fun CompareVideo.displayLabelWithRole(): String =
    displayLabel() + when (role) {
        SourceRole.REF -> " · 参考"
        SourceRole.UNASSIGNED -> ""
        else -> " · ${role.label}"
    }

private enum class ComparePage(val label: String) {
    WORKSPACE("对比工作区"),
    INSPECT("检查与分析"),
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComparisonTopBar(
    page: ComparePage,
    sessionName: String,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    moreMenuContent: (@Composable (close: () -> Unit) -> Unit)?,
) {
    var moreExpanded by remember { mutableStateOf(false) }
    val title = if (page == ComparePage.WORKSPACE) sessionName.ifBlank { "视频对比" } else "检查当前帧"
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            // 工作区顶栏返回按钮已删（2026-09-09，用户拍板）：回项目库走系统返回手势/返回键；
            // 检查页保留「返回播放器」
            if (page == ComparePage.INSPECT) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", modifier = Modifier.size(20.dp))
                }
            }
        },
        actions = {
            if (page == ComparePage.WORKSPACE) {
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, "设置", modifier = Modifier.size(20.dp))
                }
            }
            if (moreMenuContent != null) {
                Box {
                    IconButton(onClick = { moreExpanded = true }) {
                        Icon(Icons.Default.MoreVert, "更多操作", modifier = Modifier.size(20.dp))
                    }
                    DropdownMenu(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    expanded = moreExpanded, onDismissRequest = { moreExpanded = false }) {
                        moreMenuContent { moreExpanded = false }
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CompareScreen(
    destination: AppDestination,
    /** 逐帧进度：只在 graphicsLayer 绘制期读，不参与组合（每帧重组整页是不流畅的根源） */
    predictiveBackProgress: androidx.compose.runtime.State<Float> =
        androidx.compose.runtime.mutableStateOf(0f),
    /** 提交段 fling（0→1）：飞出+淡出，AOSP 两段式——换页发生在 alpha 清零后 */
    predictiveFling: androidx.compose.runtime.State<Float> =
        androidx.compose.runtime.mutableStateOf(0f),
    /** 粗粒度开关：手势是否进行中；只用于底层「由远及近」的启停门控，静止时底层恒 identity */
    predictiveFlipOn: Boolean = false,
    /** 本轮手势的离场页：变换只认它——导航完成后的残留 progress 不会错变换刚上台的页面 */
    predictiveClosing: AppDestination = AppDestination.COMPARE,
    /** 入场进度（1=完全在屏外右侧，0=完全就位）：照参考实现的 slideInHorizontally */
    entryProgress: androidx.compose.runtime.State<Float> = androidx.compose.runtime.mutableStateOf(0f),
    /**
     * 入场图层是否已挂（**组合期唯一读的入场量**）。
     *
     * ⚠ 不能在组合期读 [entryProgress]：那会让动画每帧重组整个 CompareScreen
     * （真机日志实测进入播放页 `frame ui=98fps p99=33 max=107 slow=24/246`）。
     * 浮点值只在 graphicsLayer 的绘制期读。
     */
    entryActive: Boolean = false,
    onNavigate: (AppDestination) -> Unit,
    controlDrawerOpen: Boolean,
    sessionName: String = "",
    onControlDrawerOpenChange: (Boolean) -> Unit,
    videos: List<CompareVideo>,
    /**
     * 调整视频显示顺序（拖拽排序）。
     *
     * 落点是**座位表**（`displayOrder[slot] = 身份序号`），不是重排 `videos`/`players`：
     * 身份 `"video-N"` 由下标派生，重排数组会让角色/偏移/音量/标记/循环全部错位；
     * 且格位换绑 player = 重绑视频表面 = 纯黑 80~150ms。`videos` 本身已按显示序装配。
     */
    onMoveVideo: (fromSlot: Int, toSlot: Int) -> Unit = { _, _ -> },
    /** 改名（会话内，按身份存；空串 = 恢复默认「视频 N」）。 */
    onRenameVideo: (videoId: String, name: String) -> Unit = { _, _ -> },
    /** 任一路在播（异步档下与「全局播放意图」不同）；工具条隐藏与图标读它，避免与逐路起播/暂停脱节 */
    anySourcePlaying: Boolean,
    /** 全部活动路已播完（工具栏左固定键切「重播全部」）；判据见 ReplayEntryPolicy.isGlobalReplay */
    allEnded: Boolean,
    /** 工具栏功能项的显示与顺序（用户可在「编辑工具栏」里改） */
    toolbarConfig: ToolbarConfig,
    /**
     * 工具栏观感档位（设置 → 外观：默认 / 毛玻璃 / 液态玻璃）。**不给默认值**：默认值会让
     * 调用点漏传时静默回落成「默认档」，与用户主动选择无法区分（同 `toolbarConfig` 的理由）。
     */
    toolbarGlassMode: ToolbarGlassMode,
    /**
     * 面板玻璃档位（**独立于工具栏**，null = 不使用），见 `PanelGlassMode`。
     *
     * ⚠ 三种布局**都生效**（竖屏 bottom sheet + 横屏右锚浮层）。横屏面板同样压在视频上，
     * 故录制层在横屏与竖屏都要挂——曾只在竖屏挂，导致横屏面板采样不到东西、
     * 只剩半透明表面色（真机 2026-09-26 报「横向的面板没有液态玻璃效果」）。
     * 与**工具栏胶囊**的判据不同：胶囊在横屏竖排于视频右侧、不重叠，横屏不启用玻璃。
     */
    panelGlassMode: PanelGlassMode?,
    isSeeking: Boolean,
    isMuted: Boolean,
    stepMs: Long,
    stepMode: StepMode,
    stepFrames: Int,
    referenceFrameRate: Float?,
    onStepModeChange: (StepMode) -> Unit,
    playbackSpeed: Float,
    onPlaybackSpeedChange: (Float) -> Unit,
    /** 长按快进速度（×）：前进=变速倍率，后退=回看跳幅 */
    holdSpeed: Float,
    onHoldSpeedChange: (Float) -> Unit,
    onChooseVideos: () -> Unit,
    /** 工具条方向键直接切换：竖↔横（ MainActivity 依据当前实际方向决定目标） */
    onToggleScreenOrientation: () -> Unit = {},
    /** 设置弹窗屏幕方向三选项（跟随设备/竖/横） */
    screenOrientation: Int = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
    onScreenOrientationChange: (Int) -> Unit = {},
    onReplaceSource: (String) -> Unit,
    resizeMode: Int,
    onResizeModeChange: (Int) -> Unit = {},
    onReloadSource: (String) -> Unit = {},
    controls: PerVideoControls,
    onReturnHome: () -> Unit,
    inspectionMode: InspectionMode,
    onInspectionModeChange: (InspectionMode) -> Unit,
    /** 工具条同步/异步作用域：同步档单路操作转发全局，异步档仅本路 */
    allSourcesAsync: Boolean,
    onScopeChange: (Boolean) -> Unit,
    /** 同步恢复：作用域回同步档 + 清单路速度 + 全体重对齐（工具栏唯一入口） */
    onSyncRestore: () -> Unit,
    blinkIntervalMs: Long,
    onBlinkIntervalChange: (Long) -> Unit,
    displayMode: ComparisonDisplayMode,
    onDisplayModeChange: (ComparisonDisplayMode) -> Unit,
    overlayOpacity: Long,
    onOverlayOpacityChange: (Long) -> Unit,
    wipePosition: Long,
    onWipePositionChange: (Long) -> Unit,
    onPlayPause: () -> Unit,
    /** 自动重播开关（autoReplay，播完回到片头） */
    autoReplay: Boolean = false,
    onAutoReplayChange: (Boolean) -> Unit = {},
    loopDraftStartMs: Long,
    /** 循环区面板内嵌反馈（Snackbar 被 Sheet 遮挡） */
    panelMessage: String?,
    panelMessageAction: String?,
    onPanelMessageAction: () -> Unit,
    loopDraftEndMs: Long,
    loopRanges: List<com.guanlan.compare.session.LoopRange>,
    activeLoopIndex: Int,
    onSetLoopStart: () -> Unit,
    onSetLoopEnd: () -> Unit,
    onAddLoop: () -> Unit,
    onToggleLoop: (Int) -> Unit,
    onDeleteLoop: (Int) -> Unit,
    onClearLoop: () -> Unit,
    onUpdateLoop: (Int, com.guanlan.compare.session.LoopRange) -> Unit = { _, _ -> },
    onReferenceSourceChange: (String) -> Unit,
    offsetsMs: Map<String, Long>,
    onOffsetChange: (String, Long) -> Unit,
    onStepChange: (Long) -> Unit,
    /** 逐帧模式步进帧数变化 */
    onStepFramesChange: (Int) -> Unit = {},
    onMuteChange: (Boolean) -> Unit,
    audioVolumePercent: Long,
    onAudioVolumeChange: (Long) -> Unit,
    activeOperationMessage: String?,
    analysisMessage: String?,
    analysisMetricSnapshot: com.guanlan.compare.export.ObservationMetricSnapshot?,
    inspectionPositionMs: Long,
    onAnalyzeFrame: () -> Unit,
    onDismissAnalysis: () -> Unit,
    statusMessage: String?,
    onDismissStatus: () -> Unit,
    /** 当前状态条是否带动作（D-08 标记撤销）；null 表示无动作。 */
    snackbarActionLabel: String? = null,
    /** Snackbar 结束回调：performed=true 表示用户点了动作（撤销）。 */
    onSnackbarResult: (Boolean) -> Unit = {},
    /** 回到上次播放状态撤销气泡：秒数倒计时，0 不显示 */
    resumeUndoSeconds: Int = 0,
    onResumeUndo: () -> Unit = {},
    /** 点气泡本体：只收起提示，不撤销（撤销仍走 onResumeUndo） */
    onDismissResumeUndo: () -> Unit = {},
    alignmentMode: AlignmentMode,
    onAlignmentModeChange: (AlignmentMode) -> Unit,
    isFrameOperationRunning: Boolean,
    analysisTargetSource: String?,
    onAnalysisTargetChange: (String) -> Unit,
    playbackTelemetry: Map<String, com.guanlan.compare.playback.PlaybackTelemetry>,
    syncTelemetry: Map<String, com.guanlan.compare.playback.SyncTelemetry>,
    frameInspectionPair: FramePair?,
    onSaveObservation: () -> Unit,
    onCaptureReferenceFrame: () -> Unit,
    onSaveDifferenceFrame: () -> Unit,
    isVideoOverlayEnabled: Boolean,
    onVideoOverlayEnabledChange: (Boolean) -> Unit,
    performanceOverlayEnabled: Boolean,
    onPerformanceOverlayEnabledChange: (Boolean) -> Unit,
    /** 手势开关；不可给默认值：漏传会静默拿默认配置（漏传必须编译失败） */
    performanceStates: Map<String, com.guanlan.compare.playback.PerformanceSessionState>,
    readyStates: Map<String, Boolean>,
    blockedStates: Map<String, String>,
    advancedMetricsExpanded: Boolean,
    onAdvancedMetricsExpandedChange: (Boolean) -> Unit,
    onRoleChange: (String, SourceRole) -> Unit,
    markers: List<com.guanlan.compare.session.ObservationMarker>,
    onAddMarker: (String) -> Unit,
    onDeleteMarker: (Int) -> Unit,
    onUpdateMarkerNote: (Int, String) -> Unit,
    onSeekMarker: (Long) -> Unit,
    roiRect: RectF?,
    onRoiChange: (RectF?) -> Unit,
    /** 手势开关；不可给默认值：漏传会静默拿默认配置（漏传必须编译失败）。视频表面仍在工作区里 */
    gestureSettings: com.guanlan.compare.playback.GestureSettings,
    onGestureSettingsChange: (com.guanlan.compare.playback.GestureSettings) -> Unit,
    /** 返回预测是否开启：面板返回键的拦截分支要读它 */
    predictiveBackEnabled: Boolean,
    /** 设置整屏页由 MainActivity 顶层覆盖层渲染；本页只把入口接到同一个开关。 */
    onOpenSettings: () -> Unit,
    /** 设置页是否开着（掉帧采样的界面归属标签）。 */
    settingsOpen: Boolean,
) {
    val configuration = LocalConfiguration.current
    val layout = WorkspaceLayout.resolve(configuration.screenWidthDp, configuration.screenHeightDp)
    val isLandscape = layout == WorkspaceLayout.SHORT_LANDSCAPE
    val snackbarHostState = remember { SnackbarHostState() }
    val page = if (destination == AppDestination.INSPECT) ComparePage.INSPECT else ComparePage.WORKSPACE
    var isRoiMode by remember { mutableStateOf(false) }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            val result = snackbarHostState.showSnackbar(it, actionLabel = snackbarActionLabel)
            onSnackbarResult(result == SnackbarResult.ActionPerformed)
            onDismissStatus()
        }
    }
    if (analysisMessage != null) {
        AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            onDismissRequest = onDismissAnalysis,
            confirmButton = { TextButton(onClick = onDismissAnalysis) { Text("关闭") } },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Analytics, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text(" 当前帧分析")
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
    val controlPanelContent: @Composable (Modifier) -> Unit = { modifier ->
        ControlDrawerPanel(
            modifier = modifier,
            videos = videos,
            onMoveVideo = onMoveVideo,
            onRenameVideo = onRenameVideo,
            stepMs = stepMs,
            stepMode = stepMode,
            stepFrames = stepFrames,
            referenceFrameRate = referenceFrameRate,
            playbackSpeed = playbackSpeed,
            onPlaybackSpeedChange = onPlaybackSpeedChange,
            holdSpeed = holdSpeed,
            onHoldSpeedChange = onHoldSpeedChange,
            onStepModeChange = onStepModeChange,
            displayMode = displayMode,
            onDisplayModeChange = onDisplayModeChange,
            resizeMode = resizeMode,
            onResizeModeChange = onResizeModeChange,
            offsetsMs = offsetsMs,
            loopDraftStartMs = loopDraftStartMs,
            loopDraftEndMs = loopDraftEndMs,
            loopRanges = loopRanges,
            activeLoopIndex = activeLoopIndex,
            onSetLoopStart = onSetLoopStart,
            onSetLoopEnd = onSetLoopEnd,
            onAddLoop = onAddLoop,
            onToggleLoop = onToggleLoop,
            onDeleteLoop = onDeleteLoop,
            onClearLoop = onClearLoop,
            onUpdateLoop = onUpdateLoop,
            panelMessage = panelMessage,
            panelMessageAction = panelMessageAction,
            onPanelMessageAction = onPanelMessageAction,
            onStepChange = onStepChange,
            onStepFramesChange = onStepFramesChange,
            onOffsetChange = onOffsetChange,
            onClose = { onControlDrawerOpenChange(false) },
            isVideoOverlayEnabled = isVideoOverlayEnabled,
            onVideoOverlayEnabledChange = onVideoOverlayEnabledChange,
            performanceOverlayEnabled = performanceOverlayEnabled,
            onPerformanceOverlayEnabledChange = onPerformanceOverlayEnabledChange,
            isFrameOperationRunning = isFrameOperationRunning,
            activeOperationMessage = activeOperationMessage,
        )
    }
    val controlDrawerContent: @Composable () -> Unit = {
        // 面板滚动改由 ControlDrawerPanel 内部 LazyColumn 承担（惰性组合+绘制）
        // 标题也并入滚动列表（拍板：标题随内容滚动，回到旧行为）
        controlPanelContent(Modifier.fillMaxSize())
    }
    // 掉帧采样界面 tag：区分面板/设置页/工作区（含工具条滑动的掉帧归属）
    androidx.compose.runtime.LaunchedEffect(controlDrawerOpen, settingsOpen) {
        com.guanlan.compare.diagnostics.FrameJankSampler.currentSurface = when {
            controlDrawerOpen -> "panel"
            settingsOpen -> "settings"
            else -> "workspace"
        }
    }
    val workspace: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { bottomInset ->
        VideoWorkspace(
            gestures = gestureSettings,
            overlayOpacity = overlayOpacity,
            videos = videos,
            contentBottomInset = bottomInset,
            isLandscape = isLandscape,
            isSeeking = isSeeking,
            isVideoOverlayEnabled = isVideoOverlayEnabled,
            displayMode = displayMode,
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
            onReplaceSource = onReplaceSource,
            controls = controls,
            onOpenInspect = { onNavigate(AppDestination.INSPECT) },
            resizeMode = resizeMode,
            onResizeModeChange = onResizeModeChange,
            onReloadSource = onReloadSource,
        )
    }
    // 工具条内两条滚动位置**提升到页面层**：面板打开时胶囊整个离开组合
    // （`if (... && !controlDrawerOpen)`），而 `rememberScrollState()` 定义在 WorkspaceToolbar
    // 内部 → 关闭面板后重新 remember 就回 0（用户反馈：退出控制面板会重置工具栏滚动位置）
    val toolbarHScroll = rememberScrollState()
    val toolbarVScroll = rememberScrollState()
    // 液态玻璃采样源：视频区挂 layerBackdrop 录制、工具栏胶囊采样它做折射。
    // 默认档**不挂录制**（toolbarGlassLayer 的门），回到零开销的现状外壳。
    val toolbarGlassBackdrop = rememberToolbarGlassBackdrop(toolbarGlassMode)
    // 面板玻璃：`panelGlassMode` 为 null = 不使用（不挂录制层、不画玻璃，零开销）。
    // 非空即表示「面板要画玻璃且档位已定」，录制层挂载与绘制都用它。
    val panelGlassShapeSpec = if (layout == WorkspaceLayout.MOBILE) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
    } else {
        RoundedCornerShape(16.dp)
    }
    val toolbar: @Composable (Boolean) -> Unit = { vert ->
        WorkspaceToolbar(
            vertical = vert,
            displayMode = displayMode,
            onDisplayModeChange = onDisplayModeChange,
            anySourcePlaying = anySourcePlaying,
            allEnded = allEnded,
                toolbarConfig = toolbarConfig,
            onPlayPause = onPlayPause,
            allSourcesAsync = allSourcesAsync,
            onScopeChange = onScopeChange,
            onSyncRestore = onSyncRestore,
            autoReplay = autoReplay,
            onAutoReplayChange = onAutoReplayChange,
            audioVolumePercent = audioVolumePercent,
            onAudioVolumeChange = onAudioVolumeChange,
            isMuted = isMuted,
            onMuteChange = onMuteChange,
            onToggleScreenOrientation = onToggleScreenOrientation,
            controls = controls,
            hScroll = toolbarHScroll,
            vScroll = toolbarVScroll,
            onOpenControl = {
                controls.onSourceVolumeOpenChange(null)
                onControlDrawerOpenChange(true)
            },
            onOpenInspect = { onNavigate(AppDestination.INSPECT) },
            onOpenSettings = onOpenSettings,
            onPopoverOpen = { controls.onSourceVolumeOpenChange(null) },
        )
    }
    Box(Modifier.fillMaxSize()) {
    // 工具条自动隐藏（参考实现 HideOnScroll 同语义：手指反向拖动隐藏、正向拖动/到顶显示）。
    // 滚动布局可滚：由滚动方向驱动；同屏/裁剪/整帧/横屏是有界填满、无滚动可挂，改由播放态驱动
    // （播放中让出画面，暂停后回来——与 tile 控件自动隐藏同一套语言）。
    val scrollDrivenToolbar = !isLandscape && displayMode == ComparisonDisplayMode.SPLIT
    var toolbarScrollHidden by remember { mutableStateOf(false) }
    // 判据用「任一路在播」而非 `isPlaying` 意图位：异步档可以逐路起播，意图位仍是 false，
    // 工具条会永远不隐藏；全部逐路暂停后意图位也不变，图标不联动（用户报障）。
    val toolbarHidden = if (scrollDrivenToolbar) toolbarScrollHidden else anySourcePlaying
    val toolbarScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // 只认手指拖动：甩动惯性不是「用户在要」
                if (source == NestedScrollSource.UserInput && kotlin.math.abs(available.y) > 0.5f) {
                    toolbarScrollHidden = available.y < 0
                }
                return Offset.Zero
            }
        }
    }
    // 设备真实窗口圆角（AOSP 离场页圆角 = 设备圆角；API 31+ 经 WindowInsets 读取，取不到用回退值）
    val rootView = LocalView.current
    val rootDensity = LocalDensity.current
    val deviceCornerRadiusDp = remember(rootView) {
        rootView.rootWindowInsets
            ?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)
            ?.radius?.let { with(rootDensity) { it.toDp() } }?.value
            ?: PredictiveBackMotion.CORNER_RADIUS_DP
    }
    // 工作区页变换（单一 graphicsLayer 不换块，换块会重建 RenderNode 闪帧）：
    // WORKSPACE=离场页（缩到 0.9+圆角，提交段飞出+淡出）；INSPECT=工作区作底层带视差
    //
    // 条件化：返回预测默认关、手势未开始时这三个分支全落在 identity——但 graphicsLayer
    // 一旦挂上就是**真图层**：整屏内容先画进一个离屏 RenderNode，且任何跨图层坐标查询
    // （localBoundingBoxOf / touchBoundsInRoot / boundsInWindow）走到这里都要重算一次矩阵
    // （reset + translate + rotateX/Y/Z + scale + timesAssign，每次 new 两个 float[16]）。
    // 真机日志里 "updateMatrix ← rectInParent" 只出现在滑动段（静置 0.0%），可见这笔钱是按
    // 「一次查询」计费的；根节点上白付的一层会影响全树的每一次查询。
    // 只在手势确实可能变换时挂：predictiveFlipOn（底层视差/检查页离场）或工作区确实是本赛季离场页。
    val flipActive = predictiveFlipOn ||
        (page == ComparePage.WORKSPACE && predictiveClosing == AppDestination.COMPARE) ||
        entryActive
    val flipModifier = if (flipActive) Modifier.graphicsLayer {
        // 控制面板打开时页面不参与预测返回（跟手与提交段都要屏蔽）：
        // 只屏蔽 p 会让提交段照旧把整页飞出，露出底层项目库
        val p = if (controlDrawerOpen) 0f else predictiveBackProgress.value
        val f = if (controlDrawerOpen) 0f else predictiveFling.value
        if (entryActive && page == ComparePage.WORKSPACE) {
            // 入场：从右缘整屏滑入（参考实现 `slideInHorizontally(initialOffsetX = { it })`）。
            // 复用返回动效同一套位移定义，只是方向相反——`foregroundShiftPx(1f)` 恰是「整屏」。
            val e = entryProgress.value
            translationX = PredictiveBackMotion.foregroundShiftPx(e, size.width)
            scaleX = 1f
            scaleY = 1f
            alpha = 1f
            clip = false
            shadowElevation = 0f
        } else if (page == ComparePage.WORKSPACE && predictiveClosing == AppDestination.COMPARE) {
            val scale = PredictiveBackMotion.foregroundScale(p)
            scaleX = scale
            scaleY = scale
            // 推进模型：位移是 progress 的纯函数（提交段只是把 progress 补到 1），
            // 所以这里有 fling 就不再叠加任何额外位移/淡出——多位移或淡出都会破坏
            // 「顶层刚走完、底层刚好补满」那一刻。
            val shift = PredictiveBackMotion.foregroundShiftPx(p, size.width)
            translationX = shift + f * (PredictiveBackMotion.flingTargetPx(size.width) - shift)
            alpha = 1f
            shape = RoundedCornerShape(PredictiveBackMotion.foregroundCornerRadiusDp(p, deviceCornerRadiusDp).dp)
            clip = true
            shadowElevation = 0f
        } else {
            // 底层反向平移（左移 8%，与顶层右移 25% 构成相对平移）。提交段把 progress
            // 连续补到 1 → 位移跟着走到底，不在落地帧突跳
            // （progress 直接归 0 会让底层一帧弹回原位 = 落地闪机理之一）
            // 传「顶层当前的实际位移」（含 fling 补完量），不要传裸进度
            val fgShift = PredictiveBackMotion.foregroundShiftPx(p, size.width) +
                f * (PredictiveBackMotion.flingTargetPx(size.width) -
                    PredictiveBackMotion.foregroundShiftPx(p, size.width))
            translationX = PredictiveBackMotion.backgroundShiftPx(fgShift, size.width)
            scaleX = 1f; scaleY = 1f; alpha = 1f
            clip = false
            shadowElevation = 0f
        }
    } else {
        Modifier
    }
    // 检查页覆盖层专用滑出变换：它只在检查页存在，无条件走离场分支——
    // 复用按 page 分支的 flipModifier 会落进底层分支（叠加效果的根源）
    val inspectSlideModifier = Modifier.graphicsLayer {
        val p = if (controlDrawerOpen) 0f else predictiveBackProgress.value
        val f = predictiveFling.value
        // 只有检查页确实是本轮离场页时才变换；否则（如导航后残留 progress）恒 identity
        val q = if (predictiveClosing == AppDestination.INSPECT) p else 0f
        val g = if (predictiveClosing == AppDestination.INSPECT) f else 0f
        // 与工作区同一套：不缩放（foregroundScale 现恒 1.0）、只平移
        val scale = PredictiveBackMotion.foregroundScale(q)
        scaleX = scale
        scaleY = scale
        val shift = PredictiveBackMotion.foregroundShiftPx(q, size.width)
        translationX = shift + g * (PredictiveBackMotion.flingTargetPx(size.width) - shift)
        alpha = 1f
        shape = RoundedCornerShape(PredictiveBackMotion.foregroundCornerRadiusDp(q, deviceCornerRadiusDp).dp)
        clip = true
        shadowElevation = 0f
    }
    Scaffold(
        modifier = flipModifier,
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {},
        topBar = {
            // 底层固定为工作区顶栏（横屏无顶栏行）；检查页顶栏随检查页覆盖层一起滑走
            if (!isLandscape) {
                ComparisonTopBar(
                    page = ComparePage.WORKSPACE,
                    sessionName = sessionName,
                    onBack = onReturnHome,
                    onOpenSettings = onOpenSettings,
                    moreMenuContent = null,
                )
            }
        },
    ) { padding ->
        // 胶囊放在 Scaffold 内容里（不是页面根 Box 的兄弟节点）：这样它随整页的 flipModifier
        // 一起缩放/右移/淡出；放在外面时页面飞走了它仍停在原地，要等换页才消失
        Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
        if (isLandscape) {
            // Option A：横屏无顶栏（返回/设置入工具条固定区，全布局统一）——视频区高度 +44dp
            Row(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = Spacing.page)
                    .padding(bottom = 4.dp),
            ) {
                // 录制层也挂在横屏的视频区 Box 上（**不能只挂竖屏**）：横屏的控制面板是
                // 右锚浮层、确实压在视频上，只挂竖屏会让横屏面板采样不到任何东西
                // ⇒ 面板只剩半透明表面色、液态玻璃的折射与模糊全无（真机 2026-09-26 报「横向的面板没有液态玻璃效果」）。
                // ⚠ 横屏**工具栏胶囊**依旧不启用玻璃：它竖排在视频区**右侧、不重叠**，
                // 采样范围内没有可折射的下层内容，只会退化成无折射的半透明块还白付每帧录制开销。
                // 即：录制层挂载看「面板要不要玻璃」，胶囊档位单独判（两者合流见 toolbarGlassLayer）。
                Box(
                    Modifier.weight(1f)
                        .toolbarGlassLayer(toolbarGlassMode, panelGlassMode != null, toolbarGlassBackdrop),
                ) { workspace(0.dp) }
                // 横屏保持右置竖列（横屏卡的是高度，底部横条会把每格压扁），只把列做成胶囊。
                // 胶囊宽 = 列宽 48，**不能加内边距**：面板与 scrim 的 end=60 让位（48+页边距 12）
                // 是按这个数算死的，加到 56 会让面板压住胶囊 8dp。
                // 高度不加外边距：两端与视频区 Box 齐平（实测原差 16dp = 上下各 8dp）
                //
                // 液态玻璃在横屏对**胶囊**不启用，理由见上一条注释。
                ToolbarCapsule(glassMode = ToolbarGlassMode.DEFAULT, glassBackdrop = null) { toolbar(true) }
            }
        } else {
            // 竖屏：工具条搬到屏幕底部浮层（见下方胶囊），视频区独占剩余高度（有界），
            // 同屏依赖此约束做一屏看全；滚动布局内容底部内缩 = 胶囊脚位
            //
            // 液态玻璃采样层挂在这里：把视频区内容录进 GraphicsLayer 供胶囊折射。
            // 仅竖屏有意义（横屏竖列与视频区并列不重叠）；默认档 mode=DEFAULT 时完全不挂。
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = Spacing.page)
                    .toolbarGlassLayer(toolbarGlassMode, panelGlassMode != null, toolbarGlassBackdrop)
                    .nestedScroll(toolbarScrollConnection)
            ) { workspace(ToolbarScrollInset) }
        }
        }
        }
        // 工具条胶囊：浮在工作区之上（参考实现 Stack + Positioned(bottom:0) 同构）。
        // 竖屏专用；检查页/控制面板打开时让位（面板本来就盖住它）。
        if (page == ComparePage.WORKSPACE && !isLandscape && !controlDrawerOpen) {
            // 隐藏位移要从**窗口底边**算起：胶囊本身还垫着导航栏 inset 与下外边距，
            // 只移脚位会露出小半截
            val navBottomPx = with(LocalDensity.current) {
                WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().toPx()
            }
            val hiddenPx = navBottomPx + with(LocalDensity.current) { ToolbarFootprint.toPx() }
            val offsetY by animateFloatAsState(
                targetValue = if (toolbarHidden) hiddenPx else 0f,
                animationSpec = tween(220, easing = FastOutSlowInEasing),
                label = "toolbarCapsule",
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = Spacing.page, vertical = ToolbarCapsuleMargin)
                    .widthIn(max = ToolbarCapsuleMaxWidth)
                    .graphicsLayer {
                        translationY = offsetY
                        alpha = (1f - offsetY / hiddenPx).coerceIn(0f, 1f)
                    }
            ) {
                ToolbarCapsule(
                    glassMode = toolbarGlassMode,
                    glassBackdrop = toolbarGlassBackdrop,
                ) { Box(Modifier.padding(horizontal = 6.dp)) { toolbar(false) } }
            }
        }
        }
    }
    // 底层暗化 scrim（参考图）：盖在工作区上、检查页下，随手势加深
    if (page == ComparePage.INSPECT && predictiveFlipOn) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                // 入参是「跟手进度 + fling 补完量」的合成进度：暗化随跟手渐亮、提交段继续亮到 0
                alpha = PredictiveBackMotion.backgroundScrimAlpha(
                    PredictiveBackMotion.mergedProgress(predictiveBackProgress.value, predictiveFling.value)
                )
            }.background(Color.Black),
        )
    }
    // 检查页＝盖在工作区之上的整页覆盖层（自带顶栏与更多菜单）。
    // 工作区全程只有一份 VideoWorkspace/PlayerView：翻页时直接露出它，不再另挂第二份
    // （第二份缺 Scaffold padding→画面偏大，卸载时清表面→落地闪烁）。
    if (page == ComparePage.INSPECT) {
        Column(
            Modifier.fillMaxSize()
                // 背景色必须写在 graphicsLayer 之后：写在前面就不受变换影响，
                // 检查页滑走时白底矩形留在原地盖住底层（白色返回预览的根源）
                .then(inspectSlideModifier)
                .background(MaterialTheme.colorScheme.background)
                // 原先由 Scaffold contentWindowInsets 垫的导航栏/挖孔区，覆盖层自己补回
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            ComparisonTopBar(
                page = ComparePage.INSPECT,
                sessionName = sessionName,
                onBack = { onNavigate(AppDestination.COMPARE) },
                onOpenSettings = onOpenSettings,
                moreMenuContent = { closeMore ->
                    DropdownMenuItem(
                        text = { Text("保存参考帧") },
                        leadingIcon = { Icon(Icons.Default.PhotoCamera, null) },
                        onClick = { closeMore(); onCaptureReferenceFrame() },
                    )
                    DropdownMenuItem(
                        text = { Text("保存差异图") },
                        leadingIcon = { Icon(Icons.Default.Analytics, null) },
                        onClick = { closeMore(); onSaveDifferenceFrame() },
                    )
                    DropdownMenuItem(
                        text = { Text("重新选择视频") },
                        leadingIcon = { Icon(Icons.Default.FolderOpen, null) },
                        onClick = { closeMore(); onChooseVideos() },
                    )
                },
            )
                InspectionPage(
                    modifier = Modifier.weight(1f),
                    videos = videos,
                    isSeeking = isSeeking,
                    displayMode = displayMode,
                    inspectionMode = inspectionMode,
                    onInspectionModeChange = onInspectionModeChange,
                    blinkIntervalMs = blinkIntervalMs,
                    onBlinkIntervalChange = onBlinkIntervalChange,
                    wipePosition = wipePosition,
                    overlayOpacity = overlayOpacity,
                    inspectionPair = frameInspectionPair,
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
                    onOverlayOpacityChange = onOverlayOpacityChange,
                    onWipePositionChange = onWipePositionChange,
                    roiRect = roiRect,
                    isRoiMode = isRoiMode,
                    onRoiModeChange = { isRoiMode = it },
                    onRoiChange = onRoiChange,
                    alignmentMode = alignmentMode,
                    onAlignmentModeChange = onAlignmentModeChange,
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
        }
    }
    }
    // UI-21：窗口级顶层通知，浮在弹窗之上（基准 z-index 40）
    TopLevelSnackbarHost(snackbarHostState, bottomOffset = ToolbarFootprint + 8.dp)
    // 回到上次播放状态的撤销气泡：5 秒倒计时自动消失（专用气泡，不挤 statusMessage 链）。
    // 底部避让同样只能走 Popup 自身的 offset：写成内容 padding 会把胶囊那片也圈进窗口，
    // 提示在屏时工具条既不能滑也不能点（真机已复现）。
    if (resumeUndoSeconds > 0) {
        val liftPx = with(LocalDensity.current) { (ToolbarFootprint + 8.dp).roundToPx() }
        Popup(alignment = Alignment.BottomCenter, offset = IntOffset(0, -liftPx)) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.96f),
                modifier = Modifier.clickable { onDismissResumeUndo() },
            ) {
                Row(
                    Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "已恢复上次播放状态",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                    )
                    Text(
                        " ${resumeUndoSeconds}s",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.7f),
                    )
                    TextButton(onClick = onResumeUndo) {
                        Text("撤销", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
    // 控制面板浮层（三 layout 统一主窗口浮层，不用 Dialog：面板与工具条分属两个窗口
    // 坐标/inset 不可对齐（真机缝隙）、Dialog 自带 dim 变暗——同树后 padding 语义一致、
    // 背景不暗）：SHORT/DESKTOP 右锚贴合工具条列；MOBILE 底部贴边为 bottom sheet
    // （面板打开时底部工具条胶囊已隐藏，不再需要让位）
    // 进出动画：AnimatedVisibility 置于 if 之外（visible 驱动），否则关闭时组合直接
    // 移除、退出动画永远不播
    if (controlDrawerOpen && !predictiveBackEnabled) {
        BackHandler { onControlDrawerOpenChange(false) }
    }
    // scrim 淡入淡出：桌面/短横屏让开右锚工具条列；竖屏工具条在底部胶囊且面板打开时已隐藏，
    // 全屏接收点击即可（不再需要按工具条实测底边让位）
    val scrimModifier = when (layout) {
        WorkspaceLayout.DESKTOP ->
            Modifier.fillMaxSize().padding(top = 124.dp, end = 16.dp, bottom = 16.dp)
        WorkspaceLayout.SHORT_LANDSCAPE ->
            Modifier.fillMaxSize().padding(end = 60.dp)
        else -> Modifier.fillMaxSize()
    }
    AnimatedVisibility(
        visible = controlDrawerOpen,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        Box(
            scrimModifier
                .clickable(remember { MutableInteractionSource() }, indication = null) { onControlDrawerOpenChange(false) },
        )
    }
    if (layout == WorkspaceLayout.MOBILE) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = controlDrawerOpen,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = androidx.compose.animation.core.tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                ),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = androidx.compose.animation.core.tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                ),
            ) {
                if (panelGlassMode == null) {
                    Surface(
                        Modifier
                            .fillMaxWidth()
                            // 高度封顶 66% 屏：内容多时面板最多占 2/3 屏，视频上半部分常驻可见；
                            // 面板底延伸到屏底（视觉一体的标准 bottom sheet），手势条区不再露出页面背景色
                            // （内容少时 heightIn 不生效，面板自然缩到内容高）
                            .heightIn(max = maxHeight * 0.66f)
                            .clickable(remember { MutableInteractionSource() }, indication = null) {},
                        shape = panelGlassShapeSpec,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    ) {
                        // 手势条让位改由内容底部 padding 承担（面板本体盖到屏底），最后一行距手势条 2dp
                        Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 2.dp)) {
                            PanelCardMaterial(1f) { controlDrawerContent() }
                        }
                    }
                } else {
                    // 玻璃档：不再套 Surface（Surface 是**实色**壳，透不出下层）。
                    // 形状与圆角同默认档；库在测量阶段自带 clip(shape)，无需再 clip。
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = maxHeight * 0.66f)
                            .panelGlass(
                                mode = panelGlassMode,
                                backdrop = toolbarGlassBackdrop,
                                shape = panelGlassShapeSpec,
                                surfaceColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            )
                            .clickable(remember { MutableInteractionSource() }, indication = null) {},
                    ) {
                        Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 2.dp)) {
                            PanelCardMaterial(panelCardAlpha) { controlDrawerContent() }
                        }
                    }
                }
            }
        }
    } else {
            // 几何按 layout 分支：DESKTOP 工具条横排在顶栏下，面板从其下方起；
            // SHORT_LANDSCAPE 工具条右置纵向 48dp，面板右侧让位 60dp（列宽48+页边距12，
            // 与工具条同树同语义，结构上贴合）。统一悬浮卡片式：四周留白、四角 24dp 圆角
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val desktop = layout == WorkspaceLayout.DESKTOP
                AnimatedVisibility(
                    visible = controlDrawerOpen,
                    modifier = Modifier.align(Alignment.CenterEnd),
                    enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                    exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
                ) {
                if (panelGlassMode == null) {
                    Surface(
                        Modifier
                            .align(Alignment.CenterEnd)
                            // 先吃 displayCutout（横屏挖孔侧耳朵把工具条推离屏缘，
                            // 面板同步吃 inset 才能贴齐工具条列）
                            .windowInsetsPadding(WindowInsets.displayCutout)
                            .padding(
                                top = if (desktop) 124.dp else 64.dp,
                                // 贴合工具条列左缘：列宽 48 + 横屏分支页边距 Spacing.page 12
                                end = if (desktop) 16.dp else 60.dp,
                                bottom = 16.dp,
                            )
                            .width((maxWidth - 96.dp).coerceAtMost(480.dp))
                            .fillMaxHeight()
                            .clickable(remember { MutableInteractionSource() }, indication = null) {},
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = panelGlassShapeSpec,
                        shadowElevation = 12.dp,
                    ) {
                        // 滚动在 controlDrawerContent 内部（与手机弹层共享），这里不能包 verticalScroll
                        PanelCardMaterial(1f) { controlDrawerContent() }
                    }
                } else {
                    // 玻璃档：形状/几何与默认档逐项一致，只换外壳与卡面不透明度。
                    // ⚠ 现有 `shadowElevation = 12.dp` 在玻璃档由库的 `GlassShadow`（radius 24dp）代替，
                    // 两者不等价 ⇒ 列入真机确认项（悬浮感是否偏心）。
                    Box(
                        Modifier
                            .align(Alignment.CenterEnd)
                            .windowInsetsPadding(WindowInsets.displayCutout)
                            .padding(
                                top = if (desktop) 124.dp else 64.dp,
                                end = if (desktop) 16.dp else 60.dp,
                                bottom = 16.dp,
                            )
                            .width((maxWidth - 96.dp).coerceAtMost(480.dp))
                            .fillMaxHeight()
                            .panelGlass(
                                mode = panelGlassMode,
                                backdrop = toolbarGlassBackdrop,
                                shape = panelGlassShapeSpec,
                                surfaceColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            )
                            .clickable(remember { MutableInteractionSource() }, indication = null) {},
                    ) {
                        PanelCardMaterial(panelCardAlpha) { controlDrawerContent() }
                    }
                }
                }
            }
    }
}

@Composable
private fun VideoWorkspace(
    videos: List<CompareVideo>,
    isLandscape: Boolean,
    isSeeking: Boolean,
    isVideoOverlayEnabled: Boolean,
    gestures: com.guanlan.compare.playback.GestureSettings,
    /** 检查页叠层透明度；不可给默认值：漏传必须编译失败 */
    overlayOpacity: Long,
    displayMode: ComparisonDisplayMode,
    inspectionMode: InspectionMode,
    onReferenceSourceChange: (String) -> Unit,
    onRoleChange: (String, SourceRole) -> Unit,
    offsetsMs: Map<String, Long>,
    onOffsetChange: (String, Long) -> Unit,
    roiRect: RectF?,
    onRoiChange: (RectF?) -> Unit,
    isRoiMode: Boolean,
    blinkIntervalMs: Long,
    playbackTelemetry: Map<String, com.guanlan.compare.playback.PlaybackTelemetry>,
    performanceOverlayEnabled: Boolean,
    analysisTargetSource: String?,
    performanceStates: Map<String, com.guanlan.compare.playback.PerformanceSessionState>,
    readyStates: Map<String, Boolean>,
    syncTelemetry: Map<String, com.guanlan.compare.playback.SyncTelemetry>,
    blockedStates: Map<String, String>,
    onReplaceSource: (String) -> Unit,
    controls: PerVideoControls,
    onOpenInspect: () -> Unit = {},
    resizeMode: Int,
    onResizeModeChange: (Int) -> Unit = {},
    onReloadSource: (String) -> Unit = {},
    /** 滚动布局内容的底部内缩（工具条胶囊脚位） */
    contentBottomInset: androidx.compose.ui.unit.Dp = 0.dp,
) {
    RecompositionProbe.hit("ws")
    SharedComparisonSurface(
        videos = videos,
        isSeeking = isSeeking,
        displayMode = displayMode,
        inspectionMode = null,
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
        // 手势开关必须一路传到 VideoPane。原先 VideoWorkspace 收了 gestures 却没往下传，
        // SharedComparisonSurface → VideoPane 全部落到默认 GestureSettings()（volume/seek/
        // pinch/双击 = true、brightness = false）→ 症状：设置页把其他手势全关了依旧能用
        // （下游根本没读设置），而亮度手势无论开关都不生效（下游恒为 false）。
        gestures = gestures,
        resizeMode = resizeMode,
        onResizeModeChange = onResizeModeChange,
        onReloadSource = onReloadSource,
        contentBottomInset = contentBottomInset,
        // 检查页叠层透明度：原先这条也没进 SharedComparisonSurface，值停在默认 50L，
        // 与检查页 host（CompareScreen 直传 overlayOpacity）不同源。
        overlayOpacity = overlayOpacity,
    )
}

/** 基准 `.popover` 定位：固定屏幕右上角（top:64 right:12）。 */
private class FixedTopEndPopoverPositionProvider(
    private val marginPx: Int,
    private val topPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset(
        (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx),
        topPx,
    )
}

private class ToolbarPopoverPositionProvider(
    private val vertical: Boolean,
    private val gapPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = if (vertical) {
            (anchorBounds.left - popupContentSize.width - gapPx).coerceAtLeast(gapPx)
        } else {
            ((windowSize.width - popupContentSize.width) / 2).coerceAtLeast(gapPx)
        }
        // 竖屏工具条胶囊在屏幕底部：弹层必须在按钮**上方**，往下弹会出屏
        val y = if (vertical) {
            anchorBounds.top + gapPx
        } else {
            (anchorBounds.top - popupContentSize.height - gapPx).coerceAtLeast(gapPx)
        }
        return IntOffset(x, y)
    }
}

/** 工具条胶囊（账本：胶囊化）：高 48dp + 上下外边距 8dp，脚位 64dp。 */
internal val ToolbarCapsuleMargin = 8.dp
internal val ToolbarCapsuleHeight = 48.dp
internal val ToolbarFootprint = ToolbarCapsuleHeight + ToolbarCapsuleMargin * 2

/** 胶囊宽度上限：宽屏（≥600dp）下收成居中一条，不要变成横跨页面的带子（参考实现两侧各留 50dp 的同一意图） */
private val ToolbarCapsuleMaxWidth = 560.dp

/** 滚动布局内容底部内缩：脚位 + 一点余量，滚到底时胶囊落进空档而非压住内容。 */
internal val ToolbarScrollInset = ToolbarFootprint + 16.dp

/**
 * 胶囊外壳：`DEFAULT` 档 = 现状不透明 surfaceContainerHigh + 圆角 + 轻阴影。
 *
 * `FROSTED`/`LIQUID` 档改画玻璃（采样 [glassBackdrop] 做模糊 / 折射 / 高光 / 阴影 + 半透明表面色）。
 * **不给默认值**：默认值会让调用点漏传时静默回落成「默认档」，与用户主动选择无法区分
 * （同 `controls`/`anySourcePlaying` 的理由）。
 */
@Composable
internal fun ToolbarCapsule(
    modifier: Modifier = Modifier,
    glassMode: ToolbarGlassMode,
    glassBackdrop: LayerBackdrop?,
    content: @Composable () -> Unit,
) {
    if (!glassMode.isGlass || glassBackdrop == null) {
        Surface(
            modifier = modifier,
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 0.dp,
            shadowElevation = 3.dp,
        ) {
            content()
        }
    } else {
        // 玻璃分支：形状与默认档同一个 shapes.large（透镜要求 CornerBasedShape，RoundedCornerShape 满足）。
        // 库在测量阶段自带 clip(shape)，内容不会越出圆角，无需再套 Surface。
        Box(
            modifier = modifier.toolbarGlass(
                mode = glassMode,
                backdrop = glassBackdrop,
                shape = MaterialTheme.shapes.large,
                surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
        ) {
            content()
        }
    }
}

@Composable
internal fun WorkspaceToolbar(
    vertical: Boolean,
    displayMode: ComparisonDisplayMode,
    onDisplayModeChange: (ComparisonDisplayMode) -> Unit,
    /** 任一路在播。**不带默认值**：带默认值会让中间层漏传时静默回落到错误值（本项目 gestures 漏传六轮） */
    anySourcePlaying: Boolean,
    /**
     * 全部活动路已播完（`players.take(selectedUris.size)` 全 `STATE_ENDED`，与 `togglePlayback`
     * 全播完分支同判据）。左固定键据此从「播放全部」切到「重播全部」——原先全播完时它仍显示
     * `PlayArrow` +「播放全部」，用户看不出点下去是从头重播。**不带默认值**，理由同上。
     */
    allEnded: Boolean,
    /** 工具栏功能项的显示与顺序（用户可在「编辑工具栏」里改） */
    toolbarConfig: ToolbarConfig,
    onPlayPause: () -> Unit,
    /** 工具条同步/异步作用域：同步档单路操作转发全局，异步档仅本路 */
    allSourcesAsync: Boolean,
    onScopeChange: (Boolean) -> Unit,
    /** 同步恢复（复位：回同步档 + 清单路速度 + 全体重对齐） */
    onSyncRestore: () -> Unit,
    /** 自动重播（autoReplay，播完回到片头；与面板的「区间循环」A-B 无关） */
    autoReplay: Boolean = false,
    onAutoReplayChange: (Boolean) -> Unit = {},
    audioVolumePercent: Long,
    onAudioVolumeChange: (Long) -> Unit,
    isMuted: Boolean,
    onMuteChange: (Boolean) -> Unit,
    /**
     * 屏幕亮度 0f~1f。**传 lambda 不传值**：手势的 pointerInput 闭包键不含 `controls`，
     * 按值捕获的数值永远停在创建那一刻（亮度手势「摆动后弹回 100%」的真根因）。
     * 传 `{ screenBrightness }` 时每次调用都读委托属性的当前值，与 `isSourcePlaying` 同构。
     */
    onToggleScreenOrientation: () -> Unit,
    /**
     * 单路控件集：亮度弹层与视频表面手势读同一份 brightness（避免两份状态漂移）。
     * **不带默认值**：带默认值会让中间层漏传时静默回落成「全惰性空控件」（本项目 gestures 漏传六轮）。
     */
    controls: PerVideoControls,
    /** 提升自页面层的滚动位置：面板开关会让胶囊离开组合，状态必须活在它之上 */
    hScroll: ScrollState,
    vScroll: ScrollState,
    onOpenControl: () -> Unit,
    onOpenInspect: () -> Unit,
    /** 横屏：打开设置弹窗（顶栏已撤，设置键在工具条顶部固定区） */
    onOpenSettings: () -> Unit = {},
    /** 任一弹层（音量/亮度 popover）打开时回调：用于页面级互斥（关单路音量条等）。 */
    onPopoverOpen: () -> Unit = {},
) {
    var brightnessMenuOpen by remember { mutableStateOf(false) }
    var volumeMenuOpen by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val popoverPositionProvider = remember(vertical, density) {
        ToolbarPopoverPositionProvider(vertical, with(density) { 4.dp.roundToPx() })
    }
    // 左固定：播放全部。底色用 primaryContainer 而非 primary：胶囊底是 surfaceContainerHigh
    // （淡紫），实心 primary 在这条胶囊里是唯一高饱和色块，画面抢眼
    val playButton: @Composable () -> Unit = {
        FilledIconButton(
            onClick = onPlayPause,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
        ) {
            Icon(
                when {
                    // 全播完 = 点下去是从头重播，图标/文案都必须说清楚（原先恒 PlayArrow+「播放全部」）
                    ReplayEntryPolicy.isGlobalReplay(allEnded, autoReplay, anySourcePlaying) -> Icons.Default.Replay
                    anySourcePlaying -> Icons.Default.Pause
                    else -> Icons.Default.PlayArrow
                },
                ReplayEntryPolicy.globalPlayLabel(allEnded, autoReplay, anySourcePlaying),
                modifier = Modifier.size(20.dp),
            )
        }
    }
    // 右固定：切换布局（点一下到下一档，四档循环）
    val nextDisplayMode = when (displayMode) {
        ComparisonDisplayMode.SPLIT -> ComparisonDisplayMode.COMPACT
        ComparisonDisplayMode.COMPACT -> ComparisonDisplayMode.SAME_CANVAS
        ComparisonDisplayMode.SAME_CANVAS -> ComparisonDisplayMode.SAME_CANVAS_FULL
        ComparisonDisplayMode.SAME_CANVAS_FULL -> ComparisonDisplayMode.SPLIT
    }
    val layoutButton: @Composable () -> Unit = {
        FilledTonalIconButton(onClick = { onDisplayModeChange(nextDisplayMode) }) {
            val icon = when (displayMode) {
                ComparisonDisplayMode.SPLIT -> Icons.Default.ViewColumn
                ComparisonDisplayMode.COMPACT -> Icons.Default.ViewAgenda
                ComparisonDisplayMode.SAME_CANVAS -> Icons.Default.GridView
                ComparisonDisplayMode.SAME_CANVAS_FULL -> Icons.Default.Dashboard
            }
            // 读屏必须说清"点下去会变成哪种"：原先四种模式恒读「切换布局」，
            // 读屏用户既不知道当前是哪种、也不知道点下去会到哪种。
            Icon(icon, "切换到${nextDisplayMode.label}", modifier = Modifier.size(20.dp))
        }
    }
    // 中间滑动区：作用域开关（合流/分流，浅底圆钮强调模式键）→ 同步恢复 → 音量 → 亮度 → 屏幕方向 → 控制 → 检查
    val midScope: @Composable () -> Unit = {
        FilledTonalIconButton(onClick = { onScopeChange(!allSourcesAsync) }) {
            Icon(
                if (allSourcesAsync) Icons.AutoMirrored.Filled.CallSplit else Icons.AutoMirrored.Filled.CallMerge,
                if (allSourcesAsync) "分流：单路操作仅本路" else "合流：单路操作带动全局",
                modifier = Modifier.size(20.dp),
                tint = if (allSourcesAsync) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

        // 同步恢复：复位动作（回同步档 + 清单路速度覆盖 + 全体重新对齐）
    val midSyncRestore: @Composable () -> Unit = {
        IconButton(onClick = onSyncRestore) {
            Icon(Icons.Default.Sync, "恢复对齐：全部路重新对齐", modifier = Modifier.size(20.dp))
        }
    }

        // 自动重播（autoReplay）：播完回到片头（Replay 图标；关闭无背景、开启容器色底）。
        // 与面板里的「区间循环」（A-B）不是一件事，两者不能都叫「视频循环」
    val midAutoReplay: @Composable () -> Unit = {
        FilledTonalIconButton(
            onClick = { onAutoReplayChange(!autoReplay) },
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                // 关闭=透明无背景（同 IconButton），开启=容器色底 + 容器图标色。
                // 不能用 primary 实心：胶囊底是 surfaceContainerHigh，纯主色在这条淡底上是唯一
                // 高饱和块，画面抢眼（播放键同一处根因）
                containerColor = if (autoReplay) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                contentColor = if (autoReplay) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        ) {
            Icon(
                Icons.Default.Replay,
                if (autoReplay) "关闭自动重播" else "开启自动重播（播完回到片头）",
                modifier = Modifier.size(20.dp),
            )
        }
    }

    val midVolume: @Composable () -> Unit = {
        Box {
            IconButton(onClick = {
                volumeMenuOpen = !volumeMenuOpen
                brightnessMenuOpen = false
                if (volumeMenuOpen) onPopoverOpen()
            }) {
                Icon(
                    if (isMuted || audioVolumePercent == 0L) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    "音量",
                    modifier = Modifier.size(20.dp),
                )
            }
            if (volumeMenuOpen) {
                Popup(
                    popupPositionProvider = popoverPositionProvider,
                    onDismissRequest = { volumeMenuOpen = false },
                    // focusable：外点/返回键触发 dismiss（基准 document click 关闭语义）
                    properties = PopupProperties(focusable = true),
                ) {
                    PopoverEnterAnimation {
                    BoxWithConstraints {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.width(320.dp.coerceAtMost(maxWidth - 16.dp)),
                        ) {
                            PopoverSliderBar(
                                icon = {
                                    // 裸 Icon 只有 20dp：默认涟漪按这个方形铺开 → 点一下闪一块方角暗色，
                                    // 而工具栏其余按钮都是 IconButton（圆形裁剪）所以看不出问题。
                                    // 外套 40dp 圆形触控区 + 关掉默认反馈（与视频表面控件同规矩）
                                    Box(
                                        Modifier.size(40.dp).clip(CircleShape)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) { onMuteChange(!(isMuted || audioVolumePercent == 0L)) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            if (isMuted || audioVolumePercent == 0L) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                            if (isMuted || audioVolumePercent == 0L) "取消静音" else "静音",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                },
                                value = audioVolumePercent.toFloat().coerceIn(0f, 100f),
                                // 拖动滑杆就在改音量 = 用户想听到声音：顺带解除静音。
                                // 静音不再禁用滑杆（原 `enabled = !isMuted` 会让静音后整条滑杆
                                // 不可交互，而静音会经长按变速与会话存档持久化 → 用户被锁死
                                // 在静音里，只能靠点 40dp 的小喇叭解除：用户报「静音条没有
                                // 点击/滑动了」。静音只影响出声，不该冻结控件。
                                onValueChange = {
                                    if (isMuted) onMuteChange(false)
                                    onAudioVolumeChange(it.toLong())
                                },
                                valueRange = 0f..100f,
                                valueLabel = if (isMuted) "静音" else "$audioVolumePercent%",
                            )
                        }
                    }
                    }
                }
            }
        }
    }

    val midBrightness: @Composable () -> Unit = {
        Box {
            IconButton(onClick = {
                brightnessMenuOpen = !brightnessMenuOpen
                volumeMenuOpen = false
                if (brightnessMenuOpen) onPopoverOpen()
            }) {
                Icon(Icons.Default.BrightnessMedium, "屏幕亮度", modifier = Modifier.size(20.dp))
            }
            if (brightnessMenuOpen) {
                Popup(
                    popupPositionProvider = popoverPositionProvider,
                    onDismissRequest = { brightnessMenuOpen = false },
                    properties = PopupProperties(focusable = true),
                ) {
                    PopoverEnterAnimation {
                    BoxWithConstraints {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.width(320.dp.coerceAtMost(maxWidth - 16.dp)),
                        ) {
                            PopoverSliderBar(
                                icon = { Icon(Icons.Default.BrightnessMedium, "屏幕亮度", tint = MaterialTheme.colorScheme.primary) },
                                value = controls.brightness,
                                onValueChange = { controls.onBrightnessChange(it) },
                                valueRange = 0.1f..1f,
                                valueLabel = "${(controls.brightness * 100).roundToInt()}%",
                            )
                        }
                    }
                    }
                }
            }
        }
    }

    val midOrientation: @Composable () -> Unit = {
        IconButton(onClick = onToggleScreenOrientation) {
            Icon(Icons.Default.ScreenRotation, "切换屏幕方向", modifier = Modifier.size(20.dp))
        }
    }

    val midControl: @Composable () -> Unit = {
        IconButton(onClick = onOpenControl) {
            Icon(Icons.Default.Tune, "打开控制面板", modifier = Modifier.size(20.dp))
        }
    }

    val midInspect: @Composable () -> Unit = {
        IconButton(onClick = onOpenInspect) {
            Icon(Icons.Default.Visibility, "检查当前帧", modifier = Modifier.size(20.dp))
        }
    }
    // 不能 fillMaxWidth：横屏工具条在 Row 中位于视频区（weight）之后，非 weight 子项先测，
    // 单个功能项的渲染入口。**位置与出现与否完全由 toolbarConfig 决定**——这里只管"长什么样"，
    // 不再像原先那样写死「左播放 / 中八项 / 右布局」，所以用户可以自行增删与排序。
    val renderItem: @Composable (ToolbarItem) -> Unit = { item ->
        when (item) {
            ToolbarItem.PLAY_ALL -> playButton()
            ToolbarItem.LAYOUT -> layoutButton()
            ToolbarItem.SCOPE -> midScope()
            ToolbarItem.SYNC_RESTORE -> midSyncRestore()
            ToolbarItem.AUTO_REPLAY -> midAutoReplay()
            ToolbarItem.VOLUME -> midVolume()
            ToolbarItem.BRIGHTNESS -> midBrightness()
            ToolbarItem.ORIENTATION -> midOrientation()
            ToolbarItem.CONTROL -> midControl()
            ToolbarItem.INSPECT -> midInspect()
        }
    }
    // fillMaxWidth 会抢光整行宽 → 视频区 weight 分到 0 宽（横屏画面全空真机回归根因）
    if (vertical) {
        // 横屏右置纵向：上固定设置+播放，中间滑动，下固定布局（高度跟随可用空间，键多时可滑）。
        // 横屏无顶栏、无返回键（系统返回手势回项目库），设置键在顶部固定区，全布局模式一致
        Column(Modifier.fillMaxHeight().padding(top = 8.dp).width(48.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Default.Settings, "设置", modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            toolbarConfig.pinnedLeft?.let { renderItem(it) }
            Box(
                Modifier.weight(1f).graphicsLayer {
                    // 渐隐走 DstOut 擦除：必须让「图标 + 掩码」同处一个离屏图层，
                    // 擦除才只作用于这一层的内容，露出下面的玻璃/胶囊底色。
                    // 挂在掩码自己身上没用（那层里只有渐变矩形，等于自己擦自己）。
                    compositingStrategy = CompositingStrategy.Offscreen
                },
            ) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(vScroll),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    toolbarConfig.scrolling.forEach { renderItem(it) }
                }
                // 可滑动提示：滑动方向边缘渐隐（有未显示内容时才出现）。
                // 渐隐层必须 matchParentSize——不参与父测量，否则 fillMaxHeight 会把工具条撑到全屏高
                Box(Modifier.matchParentSize()) {
                    if (vScroll.canScrollForward) {
                        Box(
                            Modifier.fillMaxWidth().height(14.dp).align(Alignment.BottomCenter)
                                .scrollFadeMask(Brush.verticalGradient(listOf(Color.Transparent, Color.Black))),
                        )
                    }
                    if (vScroll.canScrollBackward) {
                        Box(
                            Modifier.fillMaxWidth().height(14.dp).align(Alignment.TopCenter)
                                .scrollFadeMask(Brush.verticalGradient(listOf(Color.Black, Color.Transparent))),
                        )
                    }
                }
            }
            toolbarConfig.pinnedRight?.let { renderItem(it) }
        }
        } else {
        // 竖屏顶部横向：左固定播放，中间滑动，右固定布局
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            toolbarConfig.pinnedLeft?.let { renderItem(it) }
            Box(
                Modifier.weight(1f).padding(horizontal = 2.dp).graphicsLayer {
                    // 同横屏：渐隐走 DstOut，必须让「图标 + 掩码」同处一个离屏图层，
                    // 擦除才只作用于这一层内容、露出下面胶囊的玻璃背景。
                    compositingStrategy = CompositingStrategy.Offscreen
                },
            ) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(hScroll),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    toolbarConfig.scrolling.forEach { renderItem(it) }
                }
                // 渐隐层 matchParentSize 不参与父测量：fillMaxHeight 会把工具条 Row 撑到全屏高，
                // 播放/布局键被垂直居中推走、视频区被挤出屏幕（真机已复现）
                Box(Modifier.matchParentSize()) {
                    if (hScroll.canScrollForward) {
                        Box(
                            Modifier.fillMaxHeight().width(18.dp).align(Alignment.CenterEnd)
                                .scrollFadeMask(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black))),
                        )
                    }
                    if (hScroll.canScrollBackward) {
                        Box(
                            Modifier.fillMaxHeight().width(12.dp).align(Alignment.CenterStart)
                                .scrollFadeMask(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent))),
                        )
                    }
                }
            }
            toolbarConfig.pinnedRight?.let { renderItem(it) }
        }
    }
}

/** 横滑 seek 的换算基准：滑满屏幕宽度 = 这个时长。 */
private const val SWIPE_SEEK_FULL_WIDTH_MS = 120_000L

/**
 * 竖滑换算基准：滑满「短边 × 这个系数」= 100% 音量/亮度。
 *
 * 调研：VLC `-(Δy/yRange)*1.25` → 0.8×短边到满；mpv `height/1.5` → 0.667；
 * CloudStream `Δy*2.0/height` → 0.5。取 VLC 的 0.8（最不灵敏、最容易精确停在某档）。
 */
private const val GESTURE_VERTICAL_FULL_SWEEP = 0.8f

@Composable
internal fun RepeatStepButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onStep: () -> Unit,
    /** 着手(down)即刻抑制自动隐藏：hold 生效前 350ms 内控制层不被 2s 倒计时收走 */
    onPressStart: (() -> Unit)? = null,
    onPressEnd: (() -> Unit)? = null,
) {
    val latestOnStep by rememberUpdatedState(onStep)
    val latestPressStart by rememberUpdatedState(onPressStart)
    val latestPressEnd by rememberUpdatedState(onPressEnd)

    // 长按反馈（B 站式倍率徽章）**不画在按钮上**，画在视频区居中顶部（见 VideoPane 里的
    // HoldSpeedBadge 调用）。放按钮上时徽章比按钮宽，会把这一行的按钮间距推开；
    // 而且参考图里它本来就在画面顶部的正中。
    //
    // 弃进度环的理由：环表达「还要按多久才生效」（倒计时），长按语义是「按住期间一直处于
    // 快进态」（状态）——两者不是一回事。

    Box(
        Modifier
            .size(34.dp)
            .background(Color.Black.copy(alpha = 0.22f), androidx.compose.foundation.shape.CircleShape)
            .semantics {
                this.contentDescription = contentDescription
                role = Role.Button
                onClick { latestOnStep(); true }
            }
            .pointerInput(Unit) {
                // **只做轻点单步**——长按已移除（用户拍板）：长按反馈的入口统一改为
                // 「长按视频画面任意位置 = 变速快进」，步进键不再承担长按（它只有 34dp，
                // 且长按时的进度环/徽章会把这一行按钮间距推开）。
                //
                // 随之移除的还有「暂停态长按逐跳前进/回看」：同一条长按路径，语义上
                // 应与视频区长按一致（变速），不再保留一套只服务暂停态的隐藏行为。
                detectTapGestures(
                    onPress = {
                        latestPressStart?.invoke()
                        tryAwaitRelease()
                        latestPressEnd?.invoke()
                    },
                    onTap = { latestOnStep() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

/**
 * 长按提示徽章（B 站「▶▶ 倍速播放中」的形态）：深色胶囊 + 白色三角符号 + 倍率文字。
 *
 * 只服务「长按＝变速快进」这一条路径（长按入口已收拢到视频画面一处，后退回看与
 * 暂停态降级逐跳均已删除），所以不再有「回看中」分支。
 */
@Composable
internal fun HoldSpeedBadge(speed: Float) {
    Row(
        Modifier
            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // ▸▸ 用两个小三角画，避免为这一个图标引入新依赖；白色，跟随文字色
        repeat(2) {
            Canvas(Modifier.size(7.dp)) {
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width, size.height / 2f)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(path, Color.White)
            }
        }
        Text(
            text = "倍速播放中 ${"%.1f".format(speed)}x",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
        )
    }
}

@Composable
private fun ProgressTrack(
    positionMs: Long,
    durationMs: Long,
    markers: List<com.guanlan.compare.session.ObservationMarker>,
    /** 拖动中的位置回传给控制条时间文本；null=未拖动 */
    onDisplayPositionChange: (Long?) -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
    onSeekStart: () -> Unit,
    onSeekEnd: () -> Unit,
    onSeekCancel: () -> Unit,
    loopStartMs: Long,
    loopEndMs: Long,
    modifier: Modifier = Modifier,
) {
    val dragPositionMs = remember { mutableStateOf<Long?>(null) }
    // 拖动中拇指跟手（预览不即时 commit），未拖动时显示实际播放位置
    val displayPositionMs = dragPositionMs.value ?: positionMs
    val fraction = if (durationMs > 0) (displayPositionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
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
                var completed = false
                try {
                    var finished = false
                    while (!finished) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        when {
                            change.changedToUp() -> {
                                onSeekCommit(latestPosition)
                                onSeekEnd()
                                completed = true
                                finished = true
                            }
                            change.pressed -> {
                                if (kotlin.math.abs(change.position.x - down.position.x) >= dragSlopPx) {
                                    previewRequested = true
                                }
                                if (previewRequested) {
                                    latestPosition = positionFor(change.position.x)
                                    dragPositionMs.value = latestPosition
                                    onDisplayPositionChange(latestPosition)
                                    onSeekPreview(latestPosition)
                                }
                                change.consume()
                            }
                            else -> finished = true
                        }
                    }
                } finally {
                    dragPositionMs.value = null
                    onDisplayPositionChange(null)
                    if (!completed) onSeekCancel()
                }
            }
        },
    ) {
        Box(Modifier.fillMaxWidth().height(3.dp).align(Alignment.Center).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(50)))
        Box(Modifier.fillMaxWidth(fraction).height(3.dp).align(Alignment.CenterStart).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50)))
        Box(
            Modifier.size(12.dp).align(Alignment.CenterStart).offset(x = maxWidth * fraction - 6.dp)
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

data class PerVideoControls(
    val enabled: Boolean,
    val isMuted: Boolean,
    /** 长按快进目标倍率（仅用于长按提示徽章显示） */
    val holdSpeed: Float,
    /** 正在长按快进（全局任一 tile 长按前进） */
    val holdActive: Boolean,
    /** 当前长按目标路（只在该路画徽章，多路同框时不会同时出现多个） */
    val holdSourceId: String?,
    /** 屏幕亮度 0f~1f（手势闭包经 `latestControls` 读，见 VideoPane 里的说明） */
    val brightness: Float,
    val onBrightnessChange: (Float) -> Unit,
    val markers: List<com.guanlan.compare.session.ObservationMarker>,
    val loopStartMs: Long,
    val loopEndMs: Long,
    val onPlayPause: () -> Unit,
    val isSourcePlaying: (String) -> Boolean,
    val onToggleSourcePlay: (String) -> Unit,
    val isEnded: (String) -> Boolean,
    /**
     * 工具栏「自动重播」开关（autoReplay）。放进本控件集而不是另开参数：它只被 VideoPane 的
     * 「播完露出重播」判据读，走既有 `controls` 透传链路最省且不会漏传——本项目为
     * 「gestures 漏传六轮」付过代价，透传链越长越危险（见本文件里相关注释）。
     */
    val autoReplay: Boolean,
    val onSourceSeekCommit: (String, Long) -> Unit,
    val onSourceSeekPreview: (String, Long) -> Unit,
    val onSourceSeekStart: (String) -> Unit,
    val onSourceSeekEnd: (String) -> Unit,
    val onSourceSeekCancel: (String) -> Unit,
    /** 当前拖动预览归属的路；null=无拖动。 */
    val sourceSeekPreviewFor: String?,
    /** 拖动中已提取的预览帧（单路）；null=尚未提取完成。 */
    val sourceSeekPreview: SeekPreviewFrames?,
    val sourcePositionMs: (String) -> Long,
    val sourceDurationMs: (String) -> Long,
    val onToggleMute: (String) -> Unit,
    val isSourceMuted: (String) -> Boolean,
    val sourceVolume: (String) -> Int,
    val onSourceVolumeChange: (String, Int) -> Unit,
    /** 单路音量条页面级互斥：同一时间最多一个 tile 展开（null=全收起）。 */
    val sourceVolumeOpenFor: String?,
    val onSourceVolumeOpenChange: (String?) -> Unit,
    val onAddMarker: () -> Unit,
    val onStep: (String, Long) -> Unit,
    /** 步进键点按后的反馈文案（如「10 秒」「3 帧」），由上游按当前模式/步长算好 */
    val stepFeedbackLabel: () -> String,
    /** 长按开始（forward=前进变速快进 / 后退临时暂停），松手回调恢复原状 */
    /** 长按视频 = 变速快进（仅此一种；回看走双击左半屏） */
    val onHoldStart: (String) -> Unit,
    val onHoldEnd: (String) -> Unit,
    val sourceSpeed: (String) -> Float,
    val onSourceSpeedChange: (String, Float) -> Unit,
    /** 该路是否处于异步（独立）态：控制进度条取自身位置、徽章「·独立」、菜单切换文案 */
    val isSourceDetached: (String) -> Boolean,
    /** 显式转入异步（位置保持当前，不 seek） */
    val onSourceDetach: (String) -> Unit,
    /** 回归同步：清速度覆盖、对齐到逻辑位置并恢复播放状态 */
    val onSourceReattach: (String) -> Unit,
) {
    companion object {
        /**
         * 「全惰性」控件集：只读冻结帧场景（检查页）用，逐路交互全部失效。
         *
         * 为什么收成工厂而不是让调用点只传 `enabled = false`：本类全部字段**不带默认值**
         * （漏传必须编译失败，门见 [GesturePlumbingTest.perVideoControlsWiresEveryDeclaredField]），
         * 调用点必须写满 40 个字段。检查页的取值是固定的（不播放、不回调、数值取中性值），
         * 收在一处定义，避免调用点各抄一份易漂移的默认值。
         */
        fun disabled(): PerVideoControls = PerVideoControls(
            enabled = false,
            isMuted = false,
            holdSpeed = 1f,
            holdActive = false,
            holdSourceId = null,
            brightness = 1f,
            onBrightnessChange = {},
            markers = emptyList(),
            loopStartMs = -1L,
            loopEndMs = -1L,
            onPlayPause = {},
            isSourcePlaying = { false },
            onToggleSourcePlay = {},
            isEnded = { false },
            autoReplay = false,
            onSourceSeekCommit = { _, _ -> },
            onSourceSeekPreview = { _, _ -> },
            onSourceSeekStart = {},
            onSourceSeekEnd = {},
            onSourceSeekCancel = {},
            sourceSeekPreviewFor = null,
            sourceSeekPreview = null,
            sourcePositionMs = { 0L },
            sourceDurationMs = { 0L },
            onToggleMute = {},
            isSourceMuted = { false },
            sourceVolume = { 100 },
            onSourceVolumeChange = { _, _ -> },
            sourceVolumeOpenFor = null,
            onSourceVolumeOpenChange = {},
            onAddMarker = {},
            onStep = { _, _ -> },
            stepFeedbackLabel = { "" },
            onHoldStart = {},
            onHoldEnd = {},
            sourceSpeed = { 1f },
            onSourceSpeedChange = { _, _ -> },
            isSourceDetached = { false },
            onSourceDetach = {},
            onSourceReattach = {},
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun VideoPane(
    video: CompareVideo,
    modifier: Modifier,
    onReferenceSourceChange: (String) -> Unit,
    onRoleChange: (String, SourceRole) -> Unit,
    offsetMs: Long,
    onOffsetChange: (String, Long) -> Unit,
    isSeeking: Boolean,
    isGrid: Boolean,
    onReplaceSource: (String) -> Unit,
    controls: PerVideoControls,
    /** 视频表面手势开关（设置页「手势」分组，默认全开） */
    gestures: com.guanlan.compare.playback.GestureSettings,
    isVideoOverlayEnabled: Boolean,
    roiRect: RectF?,
    onRoiChange: (RectF?) -> Unit,
    isRoiMode: Boolean,
    errorMessage: String? = null,
    performanceOverlayEnabled: Boolean = false,
    performanceState: com.guanlan.compare.playback.PerformanceSessionState? = null,
    isReady: Boolean = false,
    blockedMessage: String? = null,
    telemetry: com.guanlan.compare.playback.PlaybackTelemetry = com.guanlan.compare.playback.PlaybackTelemetry(),
    syncTelemetry: com.guanlan.compare.playback.SyncTelemetry = com.guanlan.compare.playback.SyncTelemetry(),
    forceTextureView: Boolean = false,
    isInspectionTarget: Boolean = false,
    /** 检查页瞬态表面：拆除时把 player 归还给工作区（防落地闪） */
    transientSurface: Boolean = false,
    inspectionMode: InspectionMode? = null,
    /** 检查页 pair：非空且模式非「并排」时，在冻结目标 tile 上渲染帧对比层 */
    inspectionPair: com.guanlan.compare.analysis.FramePair? = null,
    inspectionOverlayOpacity: Long,
    inspectionBlinkIntervalMs: Long,
    wipePosition: Long = 50L,
    stretch: Boolean = false,
    resizeMode: Int,
    onResizeModeChange: (Int) -> Unit = {},
    onReloadSource: (String) -> Unit = {},
) {
    com.guanlan.compare.diagnostics.RecompositionProbe.hit("pane")
    var zoomScale by remember(video.id) { mutableStateOf(1f) }
    // 手势状态：单指拖动要分「竖滑（音量/亮度）」与「横滑（seek）」，靠首个有效位移
    // 锁定轴向（touchSlop 级），锁定后本次手势不再改判——否则斜着滑会两条路都触发。
    var dragStartPos by remember(video.id) { mutableStateOf<Offset?>(null) }
    // 平台触摸抖动阈值（AOSP TOUCH_SLOP = 8dp；3x 屏约 24px）。不在 pointerInput 闭包里
    // 读 LocalViewConfiguration（那里不是 @Composable 上下文）。
    val axisLockSlopPx = androidx.compose.ui.platform.LocalViewConfiguration.current.touchSlop
    /**
     * 手势闭包必须读**最新**的 `controls`。
     *
     * 闭包挂在下述 `pointerInput` 里，而那些块的 key 只有 `video.id/isRoiMode/gestures`——
     * **没有 `controls`**（它每拍都重建，若当 key 会让手势在拖动中被反复重启）。
     * 于是闭包按值捕获的是创建那一刻的整个 `controls` 快照：
     *  · `brightness`（值型）永远停在初始值 → 亮度手势「摆动后弹回 100%」
     *  · `sourceVolumeOpenFor`（值型）永远为 null → 点画面时无法收起音量浮层
     *  · `sourceVolume`/`isSourcePlaying` 是 lambda，每次调用读实时 state，所以一直正常
     * 这正是「音量手势好、亮度手势坏」不对称的来源。
     *
     * 用 `rememberUpdatedState` 是这类问题的通行解法（Compose 官方推荐用法），
     * 一处覆盖全部值型字段，不必逐个把字段改成 lambda。
     */
    val latestControls by rememberUpdatedState(controls)
    // 多指监视：`transformable` 与单指拖动是两条独立手势通道，两个手指落下时
    // 单指拖动仍会继续跟踪第一根手指——两指张开/并拢天然带横向分量，就被判成「滑动进退」。
    // 调研里 Accepted 的解法是按 pointer 数量分流（SO 79795135）：两指及以上时单指分支放弃。
    var multiTouchActive by remember(video.id) { mutableStateOf(false) }
    /** null=未锁定，true=竖滑（音量/亮度），false=横滑（seek） */
    var dragVerticalAxis by remember(video.id) { mutableStateOf<Boolean?>(null) }
    var gestureSeekAccumMs by remember(video.id) { mutableStateOf(0L) }
    /**
     * 竖滑用「**手势起始值 + 浮点累计比例**」，不能每帧从「当前值 + 本帧位移」重算。
     *
     * 两个坑都出在这个重算上：
     *  · 音量是 Int 百分比，`(当前 + 0.2).toInt()` **截断向零** → 上滑时每帧都回到原整数
     *    （正增量永不进位），下滑时每帧都能减 1。真机现象正是「下滑流畅、上滑丢失/停顿」。
     *  · 亮度每帧读「当前亮度」，而写盘值被去重过，基准与显示值会互相追不上。
     *
     * 累计用浮点、只在最后取整，两侧就对称了。
     */
    var gestureAccumFraction by remember(video.id) { mutableStateOf(0f) }
    var gestureStartVolume by remember(video.id) { mutableStateOf(0f) }
    var gestureStartBrightness by remember(video.id) { mutableStateOf(1f) }
    // 竖滑/双击的瞬时提示（音量百分比、亮度百分比、进退秒数）
    /** 视频区长按（变速快进）进行中：抬手时用它触发 hold-end */
    var gestureHoldActive by remember { mutableStateOf(false) }
    /**
     * 提示生命周期由 [GestureFlashLifetime] 管：**手势中常显、松手后延时收**。
     *
     * 不能用「每帧重开计时」近似——手指按住不动就不再刷新，计时反而先到
     * （真机报障：上滑亮度持续久一点，提示先被收了）。
     */
    val flashLifetime = remember { GestureFlashLifetime() }
    /** 每次内容变化递增，驱动重组与计时 effect */
    var gestureFlashTick by remember { mutableIntStateOf(0) }
    /** 手势进行中的提示（音量/亮度/横滑）：跟着手势走，抬手才起收尾计时 */
    val flashDuringGesture: (String) -> Unit = { text ->
        flashLifetime.showDuringGesture(text)
        gestureFlashTick++
    }
    /** 一次性提示（双击进退）：立刻起短计时 */
    val flashOnce: (String) -> Unit = { text ->
        flashLifetime.showOnce(text, android.os.SystemClock.elapsedRealtime())
        gestureFlashTick++
    }
    val latestFlashLifetime by rememberUpdatedState(flashLifetime)
    // 计时只认 deadline：手势进行中 deadline 为 null（不回收、无限等），
    // 抬手/双击时才设置截止时间。因此「手指按住不动」不会让提示先消失。
    LaunchedEffect(gestureFlashTick) {
        while (true) {
            val delayMs = latestFlashLifetime.remainingDelayMs(android.os.SystemClock.elapsedRealtime())
                ?: break // 手势进行中：不回收，退出等待（下次 tick 会重进）
            if (delayMs > 0L) delay(delayMs)
            if (latestFlashLifetime.tick(android.os.SystemClock.elapsedRealtime())) {
                gestureFlashTick++ // 触发重组隐藏提示
                break
            }
        }
    }
    var zoomOffset by remember(video.id) { mutableStateOf(Offset.Zero) }
    var roiStart by remember(video.id) { mutableStateOf<Offset?>(null) }
    var roiEnd by remember(video.id) { mutableStateOf<Offset?>(null) }
    var fullscreen by remember(video.id) { mutableStateOf(false) }
    var controlsVisible by remember(video.id) { mutableStateOf(false) }
    var hideControlsImmediately by remember(video.id) { mutableStateOf(false) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    // 进度条容器窗口坐标：窗口级 Popup 预览跟随拖动拇指定位，且不被视频 clip 限制
    var trackBounds by remember(video.id) { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    // 帧 Box 窗口原点：预览 Popup 用 TopStart + 相对 offset，锚在帧 Box（稳定，不随轨道宽度变化）
    var paneOrigin by remember(video.id) { mutableStateOf(androidx.compose.ui.unit.IntOffset.Zero) }
    // 单路音量条页面级互斥：状态提升到 Activity，同一时间最多一个 tile 展开
    val sourceVolOpen = controls.sourceVolumeOpenFor == video.id
    var moreMenuOpen by remember(video.id) { mutableStateOf(false) }
    var speedMenuOpen by remember(video.id) { mutableStateOf(false) }
    var dragTimeMs by remember(video.id) { mutableStateOf<Long?>(null) }
    // 步进（含长按重复）刷新自动隐藏计时：长按期间控制层不消失
    var stepTick by remember(video.id) { mutableStateOf(0) }
    // 长按进行中（变速不触发 stepTick，需单独抑制自动隐藏，否则控制层隐身→手势取消→变速中断）
    var holdActive by remember(video.id) { mutableStateOf(false) }
    // 着手(down→up)期间抑制自动隐藏：早于 350ms hold 生效，持按全程控制层常驻
    var pressingActive by remember(video.id) { mutableStateOf(false) }
    var tileFocused by remember(video.id) { mutableStateOf(false) }
    val tileInteractionSource = remember(video.id) { MutableInteractionSource() }
    val tileHovered by tileInteractionSource.collectIsHoveredAsState()
    val showSurfaceControls = controls.enabled && (
        controlsVisible || tileFocused || tileHovered ||
            // 播完强制露出：否则控制层已自动隐藏时，中央那枚重播键（isEnded -> Replay）
            // 根本不在屏幕上 —— 用户看不到任何重播入口。判据见 ReplayEntryPolicy。
            ReplayEntryPolicy.shouldRevealControlsOnEnded(controls.isEnded(video.id), controls.autoReplay)
        )
    val reducedMotion = rememberReducedMotion()
    LaunchedEffect(video.id, controls.isSourcePlaying(video.id), stepTick, controlsVisible, holdActive, pressingActive, isSeeking, controls.sourceSeekPreviewFor) {
        // 拖动进度条（本路是 seek 预览目标）期间不自动隐藏——否则拖到一半控制条被收走
        if (controls.isSourcePlaying(video.id) && !holdActive && !pressingActive && !isSeeking && controls.sourceSeekPreviewFor != video.id) {
            delay(2000)
            controlsVisible = false
        }
    }
    val transformableState = rememberTransformableState { zoomChange, panChange, _ ->
        zoomScale = VideoZoomPolicy.clampScale(zoomScale * zoomChange)
        if (zoomScale > 1f) zoomOffset += panChange else zoomOffset = Offset.Zero
    }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .then(if (isInspectionTarget) Modifier.border(2.dp, MediaTokens.roiBorder, RoundedCornerShape(16.dp)) else Modifier)
            .then(if (isInspectionTarget && inspectionMode == InspectionMode.OVERLAY) Modifier.graphicsLayer(alpha = 0.55f) else Modifier)
            .onFocusChanged { tileFocused = it.isFocused }
            .hoverable(tileInteractionSource, enabled = controls.enabled)
            .focusable(enabled = controls.enabled)
            .onPreviewKeyEvent { event ->
                when {
                    event.key == Key.Spacebar && event.type == KeyEventType.KeyDown -> {
                        controls.onToggleSourcePlay(video.id)
                        true
                    }
                    event.key == Key.Escape && event.type == KeyEventType.KeyDown -> {
                        latestControls.onSourceVolumeOpenChange(null)
                        moreMenuOpen = false
                        speedMenuOpen = false
                        true
                    }
                    else -> false
                }
            },
        shape = RoundedCornerShape(16.dp),
         color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp,
    ) {
        Column(Modifier.fillMaxWidth().then(if (stretch) Modifier.fillMaxHeight() else Modifier)) {
            // Measure the frame height from the card width so every card gets the same stable slot.
            BoxWithConstraints(Modifier.fillMaxWidth().then(if (stretch) Modifier.fillMaxHeight() else Modifier)) {
                val frameHeight = if (stretch) maxHeight else maxWidth * 0.5625f
                Box(
                    Modifier.fillMaxWidth().height(frameHeight)
                        .onGloballyPositioned {
                            paneOrigin = timedCoords {
                                androidx.compose.ui.unit.IntOffset(
                                    it.positionInWindow().x.toInt(),
                                    it.positionInWindow().y.toInt(),
                                )
                            }
                        }
                        .then(
                            if (!isRoiMode && gestures.pinchZoomEnabled) {
                                Modifier.transformable(transformableState, canPan = { zoomScale > 1f })
                            } else {
                                Modifier
                            },
                        )
                        .pointerInput(video.id, isRoiMode, roiRect, gestures) {
                            detectTapGestures(
                                onTap = {
                                    if (latestControls.sourceVolumeOpenFor != null) latestControls.onSourceVolumeOpenChange(null)
                                    else if (!isRoiMode) {
                                        hideControlsImmediately = controlsVisible
                                        controlsVisible = !controlsVisible
                                    }
                                },
                                onLongPress = { offset ->
                                    // 长按视频任意位置 = 变速快进（用户拍板：替代原先只有步进键才有的长按）。
                                    // 回看走双击左半屏（见 onDoubleTap）。
                                    //
                                    // **暂停态不进入**：暂停时长按没有任何可感知效果（不改位置、不播放），
                                    // 只会在画面上留一个假的「倍速播放中」徽章（用户报障）。
                                    // YouTube 的长按快进同样只在播放态有意义。
                                    if (isRoiMode || !latestControls.isSourcePlaying(video.id)) {
                                        return@detectTapGestures
                                    }
                                    latestControls.onHoldStart(video.id)
                                    holdActive = true
                                    gestureHoldActive = true
                                    flashLifetime.endGesture(android.os.SystemClock.elapsedRealtime())
                                    gestureFlashTick++
                                },
                                onDoubleTap = { offset ->
                                    // 双击语义照主流播放器的分区做法（左 1/3 退、右 1/3 进、中 1/3 播放暂停），
                                    // 由设置页手势分组控制。原先双击=复位捏合缩放，现在改由
                                    // 「长按一拍后自动复位」与设置项承担，避免与进退/播放暂停抢同一手势。
                                    if (isRoiMode) return@detectTapGestures
                                    when (GestureZonePolicy.zoneOf(offset.x, size.width.toFloat())) {
                                        GestureZone.LEFT -> if (gestures.doubleTapSeekEnabled) {
                                            // 原先只闪提示、不真的跳——用户报「有提示但不生效」。
                                            val base = latestControls.sourcePositionMs(video.id)
                                            latestControls.onSourceSeekCommit(
                                                video.id,
                                                (base - gestures.doubleTapSeekMs).coerceAtLeast(0L),
                                            )
                                            flashOnce("◂◂ ${gestures.doubleTapSeekMs / 1000} 秒")
                                        }
                                        GestureZone.RIGHT -> if (gestures.doubleTapSeekEnabled) {
                                            val base = latestControls.sourcePositionMs(video.id)
                                            val duration = latestControls.sourceDurationMs(video.id)
                                            latestControls.onSourceSeekCommit(
                                                video.id,
                                                (base + gestures.doubleTapSeekMs).coerceIn(0L, duration.coerceAtLeast(1L)),
                                            )
                                            flashOnce("${gestures.doubleTapSeekMs / 1000} 秒 ▸▸")
                                        }
                                        GestureZone.CENTER ->
                                            if (gestures.doubleTapPlayEnabled) latestControls.onToggleSourcePlay(video.id)
                                    }
                                },
                            )
                        }
                        .pointerInput(video.id) {
                            // 只做一件事：实时维护「当前是否多指」。不消费事件，不参与判定。
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.count { it.pressed }
                                    multiTouchActive = pressed > 1
                                }
                            }
                        }
                        .pointerInput(video.id, isRoiMode, gestureHoldActive) {
                            // 长按收尾：`detectTapGestures` 的 onLongPress 触发后不会再有回调，
                            // 必须另挂一个 pointerInput 等抬手/取消来发 hold-end（否则速度永久停在
                            // holdSpeed、音频永久静音——项目里踩过这个漏发 hold-end 的坑）。
                            if (!gestureHoldActive) return@pointerInput
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.changes.all { !it.pressed }) {
                                        latestControls.onHoldEnd(video.id)
                                        holdActive = false
                                        gestureHoldActive = false
                                        break
                                    }
                                }
                            }
                        }
                        .pointerInput(video.id, isRoiMode, gestures) {
                            // 竖滑=音量（右半）/亮度（左半），横滑=seek。竖滑必须限定纵向为主轴，
                            // 否则与横滑抢手势（两者都是单指拖动）。
                            if (isRoiMode) return@pointerInput
                            detectDragGestures(
                                onDragStart = { offset ->
                                    dragStartPos = offset
                                    dragVerticalAxis = null
                                    gestureSeekAccumMs = 0L
                                    gestureAccumFraction = 0f
                                    gestureStartVolume = latestControls.sourceVolume(video.id).toFloat()
                                    gestureStartBrightness = latestControls.brightness
                                },
                                onDragEnd = {
                                    // 横滑结束才提交 seek：拖动中只更新提示，避免每次位移都下一次 seek
                                    if (dragStartPos != null && gestureSeekAccumMs != 0L) {
                                        val base = latestControls.sourcePositionMs(video.id)
                                        val duration = latestControls.sourceDurationMs(video.id)
                                        val target = (base + gestureSeekAccumMs).coerceIn(0L, duration.coerceAtLeast(1L))
                                        latestControls.onSourceSeekCommit(video.id, target)
                                    }
                                    latestControls.onSourceSeekEnd(video.id)
                                    // 抬手：开始收尾计时（手势中一直是常显）
                                    flashLifetime.endGesture(android.os.SystemClock.elapsedRealtime())
                                    gestureFlashTick++
                                    dragStartPos = null
                                    dragVerticalAxis = null
                                    gestureSeekAccumMs = 0L
                                    gestureAccumFraction = 0f
                                },
                                onDragCancel = {
                                    flashLifetime.endGesture(android.os.SystemClock.elapsedRealtime())
                                    gestureFlashTick++
                                    dragStartPos = null
                                    dragVerticalAxis = null
                                    gestureSeekAccumMs = 0L
                                    gestureAccumFraction = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    val start = dragStartPos ?: return@detectDragGestures
                                    // 两指落下的那一刻起，本次手势交给捏合缩放，单指分支不再动作
                                    // （否则放大/缩小会顺带把进度拖走）
                                    if (multiTouchActive) return@detectDragGestures
                                    if (dragVerticalAxis == null) {
                                        val dx = kotlin.math.abs(change.position.x - start.x)
                                        val dy = kotlin.math.abs(change.position.y - start.y)
                                        // 位移太小还判不出方向：不锁、也不动作（touchSlop 由父层保证）
                                        if (dx < axisLockSlopPx && dy < axisLockSlopPx) {
                                            return@detectDragGestures
                                        }
                                        dragVerticalAxis = dy > dx
                                        // 锁定为横滑即开 seek 会话（与进度条拖动同一条链路：
                                        // onSeekStart → Preview → Commit → End），使预览帧有归属的 gestureId
                                        if (dragVerticalAxis == false) latestControls.onSourceSeekStart(video.id)
                                    }
                                    if (dragVerticalAxis == false) {
                                        if (gestures.seekEnabled && size.width > 0) {
                                            gestureSeekAccumMs += ((dragAmount.x / size.width.toFloat()) * SWIPE_SEEK_FULL_WIDTH_MS).toLong()
                                            val seconds = gestureSeekAccumMs / 1000L
                                            flashDuringGesture(
                                                if (seconds >= 0) "+${seconds}s" else "${seconds}s",
                                            )
                                            // 拖动中让画面跟着走：发 seek 预览（现有链路会抽帧显示，
                                            // 拖动期间不真正 seek，抬手才提交——VLC/CloudStream 同）
                                            val start = dragStartPos
                                            if (start != null) {
                                                val base = latestControls.sourcePositionMs(video.id)
                                                val duration = latestControls.sourceDurationMs(video.id)
                                                latestControls.onSourceSeekPreview(
                                                    video.id,
                                                    (base + gestureSeekAccumMs).coerceIn(0L, duration.coerceAtLeast(1L)),
                                                )
                                            }
                                        }
                                    } else if (size.height > 0) {
                                        // 上滑增大：屏幕 y 向下为正，故取负。
                                        // 基准用**短边**：竖屏 tíle 是 16:9，用 height 会让灵敏度随
                                        // 布局模式变化；VLC/mpv 也都用短边（`yRange`=短边 + 系数）。
                                        // 上滑增大：屏幕 y 向下为正，故取负。
                                        // 基准用**短边**：tile 是 16:9 宽扁容器，用 height 会让灵敏度
                                        // 随布局模式变化；VLC/mpv 也都用短边（`yRange` + 系数）。
                                        val verticalBasis = minOf(size.width, size.height).toFloat() * GESTURE_VERTICAL_FULL_SWEEP
                                        gestureAccumFraction += -dragAmount.y / verticalBasis
                                        // 音量为右半屏、亮度为左半屏——用**手势起点**判定，不能在拖动中按
                                        // 当前位置重判：手指从右半滑到左半会让「音量」中途变成「亮度」。
                                        if (start.x > size.width / 2f) {
                                            if (gestures.volumeEnabled) {
                                                // 从起始值 + 累计比例取整（不要从「当前 Int + 本帧位移」重算：
                                                // 正的小增量会被 toInt() 截断吞掉，上滑就不动）
                                                val next = (gestureStartVolume + gestureAccumFraction * 100f)
                                                    .roundToInt().coerceIn(0, 100)
                                                latestControls.onSourceVolumeChange(video.id, next)
                                                flashDuringGesture("音量 $next%")
                                            }
                                        } else {
                                            if (gestures.brightnessEnabled) {
                                                val next = (gestureStartBrightness + gestureAccumFraction)
                                                    .coerceIn(0.01f, 1f)
                                                latestControls.onBrightnessChange(next)
                                                flashDuringGesture("亮度 ${(next * 100).roundToInt()}%")
                                            }
                                        }
                                    }
                                },
                            )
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
                    if (!fullscreen) {
                        VideoPreview(
                            video,
                            // 捏合缩放层的条件化：identity（未缩放）时不挂 graphicsLayer。
                            // 真机主线程采样实测：滑动时 60~70% 的时间花在
                            // GraphicsLayerOwnerLayer.mapBounds→updateMatrix（图层变换矩阵重算），
                            // 而它正比于「命中测试路径上带 graphicsLayer 的节点数」。
                            // 每路 tile 常驻一个 identity layer 只是白付这笔钱，无缩放时视觉完全一致。
                            Modifier.fillMaxSize().then(
                                if (zoomScale != 1f || zoomOffset != Offset.Zero) {
                                    Modifier.graphicsLayer(
                                        scaleX = zoomScale,
                                        scaleY = zoomScale,
                                        translationX = zoomOffset.x,
                                        translationY = zoomOffset.y,
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                            forceTextureView = forceTextureView,
                            resizeMode = resizeMode,
                            transientSurface = transientSurface,
                        )
                    }
                    if (!isInspectionTarget && showSurfaceControls) {
                        IconButton(
                            onClick = { onReplaceSource(video.id) },
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(44.dp),
                        ) {
                            Box(
                                Modifier.size(40.dp).background(Color.Black.copy(alpha = 0.4f), androidx.compose.foundation.shape.CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Default.FolderOpen, "更换该路视频", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    // 中央大播放键 + 两侧进退（Box+clickable 突破 IconButton 48dp 最小触控，中央大、两侧明显小）
                    if (!fullscreen) {
                        Box(
                            Modifier.align(Alignment.Center),
                            contentAlignment = Alignment.Center,
                        ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showSurfaceControls,
                            enter = if (reducedMotion) androidx.compose.animation.EnterTransition.None else fadeIn(tween(400)),
                            exit = if (reducedMotion || hideControlsImmediately) androidx.compose.animation.ExitTransition.None else fadeOut(tween(400)),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RepeatStepButton(
                                    icon = Icons.Default.FastRewind,
                                    contentDescription = "后退",
                                    onStep = {
                                        controlsVisible = true
                                        stepTick++
                                        controls.onStep(video.id, -1L)
                                        // 与手势同款反馈：点按步进也浮出「−10 秒」提示，
                                        // 否则按键点击与双击/横滑是两套观感（用户要求统一）
                                        val label = latestControls.stepFeedbackLabel()
                                        if (label.isNotEmpty()) flashOnce("◂◂ $label")
                                    },
                                    onPressStart = { pressingActive = true },
                                    onPressEnd = { pressingActive = false },
                                )
                                Spacer(Modifier.width(16.dp))
                                Box(
                                    Modifier.size(50.dp).background(Color.Black.copy(alpha = 0.28f), androidx.compose.foundation.shape.CircleShape)
                                        // 无涟漪：圆形按钮上的默认方形涟漪与这一层的观感不符（同静音键）
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) { controls.onToggleSourcePlay(video.id) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val icon = when {
                                        controls.isEnded(video.id) -> Icons.Default.Replay
                                        controls.isSourcePlaying(video.id) -> Icons.Default.Pause
                                        else -> Icons.Default.PlayArrow
                                    }
                                    // 读屏随状态：播完读「重播」、在播读「暂停」、否则读「播放」。
                                    // 原先恒读「播放/暂停」，播完那一刻读屏说的动作与实际相反。
                                    Icon(
                                        icon,
                                        when {
                                            controls.isEnded(video.id) -> "重播"
                                            controls.isSourcePlaying(video.id) -> "暂停"
                                            else -> "播放"
                                        },
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp),
                                    )
                                }
                                Spacer(Modifier.width(16.dp))
                                RepeatStepButton(
                                    icon = Icons.Default.FastForward,
                                    contentDescription = "前进",
                                    onStep = {
                                        controlsVisible = true
                                        stepTick++
                                        controls.onStep(video.id, 1L)
                                        val label = latestControls.stepFeedbackLabel()
                                        if (label.isNotEmpty()) flashOnce("$label ▸▸")
                                    },
                                    onPressStart = { pressingActive = true },
                                    onPressEnd = { pressingActive = false },
                                )
                            }
                        }
                        }
                    }
                    // 内嵌单路音量横条（基准 source-volume-inline：控制条上方浅色横条）
                    if (sourceVolOpen) {
                        // 全 tile 透明点击层：本视频任意位置点击即关闭（中部/控制条/徽章全覆盖，不靠点击穿透）
                        Box(
                            Modifier.matchParentSize()
                                .pointerInput(video.id) {
                                    detectTapGestures { controls.onSourceVolumeOpenChange(null) }
                                },
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            // 点音量条自身即关闭（此前只有点其他视频/其他区域才能关）
                            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 8.dp, vertical = 0.dp).offset(y = (-56).dp)
                                // 无涟漪：点击面是「点空白处收起」，不该闪一整条（未裁剪 → 矩形涟漪）
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { controls.onSourceVolumeOpenChange(null) },
                        ) {
                            val muted = controls.isSourceMuted(video.id)
                            PopoverSliderBar(
                                icon = {
                                    // 该图标原本是纯装饰：外层 Surface 挂着「点任意处收起」，
                                    // 点图标只会关掉音量条，观感是「点了没用」。与工具栏音量弹层对齐，补静音切换。
                                    Box(
                                        Modifier.size(40.dp).clip(CircleShape)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) { controls.onToggleMute(video.id) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                            if (muted) "取消静音" else "静音",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                },
                                value = controls.sourceVolume(video.id).toFloat().coerceIn(0f, 100f),
                                onValueChange = { controls.onSourceVolumeChange(video.id, it.toInt()) },
                                valueRange = 0f..100f,
                                valueLabel = if (muted) "静音" else "${controls.sourceVolume(video.id)}%",
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    Box(Modifier.align(Alignment.BottomCenter).then(if (!isRoiMode) Modifier.pointerInput(video.id) {
                        detectTapGestures {
                            if (controls.sourceVolumeOpenFor != null) controls.onSourceVolumeOpenChange(null)
                            else {
                                hideControlsImmediately = controlsVisible
                                controlsVisible = !controlsVisible
                            }
                        }
                    } else Modifier)) {
                    Crossfade(
                        targetState = showSurfaceControls,
                        animationSpec = if (reducedMotion || hideControlsImmediately) snap() else tween(400),
                    ) { vis ->
                        if (vis) {
                        // 底部控制条：速度 | 进度条 | 时间 | 静音 | 更多
                        Row(
                            Modifier.fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        0.32f to Color.Black.copy(alpha = 0.6f),
                                        1f to Color.Black.copy(alpha = 0.9f),
                                    )
                                )
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ){
                            Box {
                                TextButton(
                                    onClick = { speedMenuOpen = true; controls.onSourceVolumeOpenChange(null) },
                                    contentPadding = PaddingValues(horizontal = 4.dp),
                                    modifier = Modifier.height(20.dp),
                                ) {
                                    Text("${formatSpeed(controls.sourceSpeed(video.id))}", color = Color.White.copy(alpha = 0.92f), style = MaterialTheme.typography.labelSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace))
                                }
                                DropdownMenu(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                expanded = speedMenuOpen, onDismissRequest = { speedMenuOpen = false }) {
                                    listOf(0.5f, 1f, 1.5f, 2f).forEach { s ->
                                        DropdownMenuItem(text = { Text(formatSpeed(s)) }, onClick = { speedMenuOpen = false; controls.onSourceSpeedChange(video.id, s) })
                                    }
                                }
                            }
                            Box(Modifier.weight(1f).height(48.dp).onGloballyPositioned { trackBounds = timedCoords { it.boundsInWindow() } }) {
                                ProgressTrack(
                                    controls.sourcePositionMs(video.id),
                                    controls.sourceDurationMs(video.id).coerceAtLeast(1L),
                                    controls.markers,
                                    { dragTimeMs = it },
                                    { controls.onSourceSeekPreview(video.id, it) },
                                    { controls.onSourceSeekCommit(video.id, it) },
                                    { controls.onSourceSeekStart(video.id) },
                                    { controls.onSourceSeekEnd(video.id) },
                                    { controls.onSourceSeekCancel(video.id) },
                                    controls.loopStartMs,
                                    controls.loopEndMs,
                                    Modifier.fillMaxSize(),
                                )
                            }
                            Text(
                                "${formatTime(dragTimeMs ?: controls.sourcePositionMs(video.id))}/${formatDuration(controls.sourceDurationMs(video.id))}",
                                color = Color.White, style = MaterialTheme.typography.labelMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                            )
                            Box {
                                Box(
                                    Modifier.size(44.dp)
                                        // 反馈形态照视频表面上的其他控件：无涟漪、无背景块。
                                        // 原先用 combinedClickable 默认参数 → 点一下会闪一块圆角矩形
                                        // （indication 默认 LocalIndication；此处在深色视频上呈方形暗色块，
                                        // 与播放/步进/更多等控件观感不一致）
                                        .combinedClickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = { controls.onToggleMute(video.id) },
                                            onLongClick = {
                                                controls.onSourceVolumeOpenChange(video.id)
                                                moreMenuOpen = false
                                                speedMenuOpen = false
                                            },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    // 描述随静音态：已静音时点它是「取消静音」。原先恒读「静音」，
                                    // 读屏播报的动作与实际相反（同文件下方的 PopoverSliderBar 已写对）。
                                    Icon(
                                        if (controls.isSourceMuted(video.id)) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                        if (controls.isSourceMuted(video.id)) "取消静音" else "静音",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Box {
                                IconButton(onClick = { moreMenuOpen = true; controls.onSourceVolumeOpenChange(null) }, modifier = Modifier.size(44.dp)) {
                                    Icon(Icons.Default.MoreVert, "更多", tint = Color.White, modifier = Modifier.size(22.dp))
                                }
                                DropdownMenu(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                expanded = moreMenuOpen, onDismissRequest = { moreMenuOpen = false }) {
                                    // 同步/异步显式切换（拍板：状态只由开关决定，不再隐式）
                                    if (controls.isSourceDetached(video.id)) {
                                        DropdownMenuItem(text = { Text("回到同步") }, onClick = { moreMenuOpen = false; controls.onSourceReattach(video.id) })
                                    } else {
                                        DropdownMenuItem(text = { Text("独立播放") }, onClick = { moreMenuOpen = false; controls.onSourceDetach(video.id) })
                                    }
                                    DropdownMenuItem(text = { Text("添加标记") }, onClick = { moreMenuOpen = false; controls.onAddMarker() })
                                    DropdownMenuItem(text = { Text("重新加载") }, onClick = { moreMenuOpen = false; onReloadSource(video.id) })
                                    DropdownMenuItem(text = { Text("全屏播放") }, onClick = { moreMenuOpen = false; fullscreen = true })
                                }
                            }
                        }
                        if (fullscreen) {
                            Dialog(
                                onDismissRequest = { fullscreen = false },
                                properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
                            ) {
                                Box(Modifier.fillMaxSize().background(Color.Black)) {
                                    VideoPreview(
                                        video,
                                        Modifier.fillMaxSize().then(
                                            if (zoomScale != 1f || zoomOffset != Offset.Zero) {
                                                Modifier.graphicsLayer(
                                                    scaleX = zoomScale,
                                                    scaleY = zoomScale,
                                                    translationX = zoomOffset.x,
                                                    translationY = zoomOffset.y,
                                                )
                                            } else {
                                                Modifier
                                            },
                                        ),
                                        forceTextureView = forceTextureView,
                                        resizeMode = resizeMode,
                                        transientSurface = true,
                                    )
                                    IconButton(
                                        onClick = { fullscreen = false },
                                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color.Black.copy(alpha = 0.5f)),
                                    ) {
                                        Icon(Icons.Default.FullscreenExit, "退出全屏", tint = Color.White)
                                    }
                                }
                            }
                        }
                        }
                    }
                    }
                    // 徽章与性能条同处顶部 Column：性能条天然贴徽章底流动（弃硬编码 top=30 对位，
                    // 徽章显隐/高度变化都能自动跟随；单开性能条时紧贴顶部）
                    val badgeShown = VideoOverlayPolicy.shouldShow(isEnabled = isVideoOverlayEnabled)
                    // 独立路单独一枚（标识关时跟控件显隐，与徽章同一条淡入淡出）：见 VideoOverlayPolicy
                    // 安全网：无论宿主是否透传，交互/显隐一律按「标识开 或 独立标记在」判定
                    val overlayActive = badgeShown || VideoOverlayPolicy.shouldShowDetachedBadge(
                        isEnabled = false,
                        detached = controls.isSourceDetached(video.id),
                        controlsVisible = showSurfaceControls,
                    )
                    // 「只显独立（不铺开参数）」= 上面那条判定成立但完整标识没开
                    val detachedOnlyShown = overlayActive && !badgeShown
                    val overlayAlpha by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (overlayActive) 1f else 0f,
                        animationSpec = if (reducedMotion) androidx.compose.animation.core.snap()
                        else androidx.compose.animation.core.tween(180),
                        label = "detachedBadgeAlpha",
                    )
                    // 标识条与性能条**同处一个顶部 Column**：这样性能条自然贴着标识条底边流动
                    // （不需要硬编码 top 对位，标识条显隐/高度变化都能自动跟随）。
                    //
                    // 但 alpha **只加在标识条自己身上**，不能加在这个 Column 上：
                    // `overlayAlpha` 的判据是「视频标识开 或 该路是独立路」，加在 Column 上会把
                    // 性能条也一起隐掉（真机报障「视频标识关掉后性能标识打不开」）。
                    //
                    // 独立徽章的渲染条件（真机报障：只开性能条时独立徽章不见了）：
                    //  - `overlayActive` = 视频标识开 **或** 该路独立 → 覆盖「标识开」「标识关但独立且控件可见」
                    //  - 或 `performanceOverlayEnabled` → 覆盖「标识关、控件不可见、但性能条开着」
                    //    这一档：此时列里只有性能条，独立徽章必须挨着它一起出现，否则用户
                    //    开了性能条却看不到独立状态。
                    val isDetachedSource = latestControls.isSourceDetached(video.id)
                    // 顶部标识层的显隐/形态判定收进 VideoOverlayPolicy（可单测）：
                    // 三个开关独立，且「只开性能条」这一档也必须画出独立徽章。
                    val overlayVisibility = VideoOverlayPolicy.resolve(
                        videoOverlayEnabled = isVideoOverlayEnabled,
                        performanceOverlayEnabled = performanceOverlayEnabled,
                        detached = isDetachedSource,
                        controlsVisible = showSurfaceControls,
                    )
                    Column(Modifier.align(Alignment.TopStart)) {
                        // markOnly 档（只有性能条陪同）不渲染本行：「独立」并入性能条首枚，见下面 trailingDetached
                        if (overlayVisibility.badgeRowRendered) {
                            // 只在「完全靠 overlayActive 撑起」时套 alpha；只开性能条那一档要实心显示
                            Box(
                                Modifier.graphicsLayer {
                                    alpha = if (overlayActive) overlayAlpha else 1f
                                },
                            ) {
                                VideoMetadataOverlay(
                                    video,
                                    onRoleChange,
                                    // 淡出中不让点击穿透到角色弹窗
                                    interactive = latestControls.enabled && overlayAlpha > 0.5f,
                                    // 标识条开着时并入同一行；只显独立时该行只剩「● · 独立」
                                    // （「只有性能条」这一档也只显示独立标记，不铺开参数）
                                    detached = isDetachedSource,
                                    hideDetails = detachedOnlyShown || !badgeShown,
                                    markOnly = overlayVisibility.markOnly,
                                )
                            }
                        }
                        if (performanceOverlayEnabled) {
                            PerformanceStrip(
                                performance = performanceState,
                                telemetry = telemetry.copy(errorMessage = errorMessage ?: telemetry.errorMessage),
                                sync = syncTelemetry,
                                sourceFrameRate = video.metadata?.frameRate,
                                isReady = isReady,
                                // 本路是否真在播，不是全局意图位：异步档单路在播时全局位=false，
                                // 该路性能条会错显「暂停」（用户报「图标不联动」同类）
                                isPlaying = latestControls.isSourcePlaying(video.id),
                                // 标识条在时上提叠住其底边（重叠量见 PerformanceStripOverlapOffset）；
                                // 标识条不在时性能条自己就是顶部，不需上提
                                trailingDetached = overlayVisibility.markOnly,
                                modifier = Modifier.then(
                                    // 只补**垂直**上提（叠加量见 PerformanceStripOverlapOffset）。
                                    // 水平内缩由 PerformanceStrip 自己按 OverlayHorizontalInset 管理，
                                    // 这里再补一次会加两次（真机报障过「左侧没对齐」+ 位置随显隐跳）。
                                    // 判定键只看「上方那行徽章**实际有没有占位**」：
                                    // 不能用含 controlsVisible 的量（控件一显隐性能条就上下跳），
                                    // 也不能用 badgeShown（markOnly 档不渲染徽章行，上提会悬空）。
                                    if (overlayVisibility.badgeRowRendered) {
                                        Modifier.offset(y = PerformanceStripOverlapOffset)
                                    } else {
                                        Modifier
                                    },
                                ),
                            )
                        }
                    }
                    // 长按反馈：**视频区居中顶部**（参考图位置），不是按钮上方。
                    // 由 controls.holdActive 驱动（全局长按状态实时下发），只在本路是该长按的
                    // 目标时才显示——多路同框时长按只作用于一路，画在每一路上会同时出现多个。
                    androidx.compose.animation.AnimatedVisibility(
                        visible = controls.holdActive && controls.holdSourceId == video.id,
                        enter = if (reducedMotion) {
                            androidx.compose.animation.EnterTransition.None
                        } else {
                            fadeIn(tween(140)) + androidx.compose.animation.expandVertically()
                        },
                        exit = if (reducedMotion) {
                            androidx.compose.animation.ExitTransition.None
                        } else {
                            fadeOut(tween(140)) + androidx.compose.animation.shrinkVertically()
                        },
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
                    ) {
                        HoldSpeedBadge(speed = controls.holdSpeed)
                    }
                    // 手势瞬时提示（音量/亮度百分比、横滑进退秒数）：主流播放器的做法是
                    // 在屏幕中央浮一条小胶囊，滑到哪显示到哪，700ms 淡出。
                    flashLifetime.text?.let { text ->
                        Surface(
                            modifier = Modifier.align(Alignment.Center),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                            color = Color.Black.copy(alpha = 0.62f),
                        ) {
                            Text(
                                text,
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            )
                        }
                    }
                    if (blockedMessage != null || errorMessage != null) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MediaTokens.mediaFullScrim,
                        ) {
                            Column(
                                Modifier.fillMaxSize().padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(if (blockedMessage != null) "无法播放" else "加载失败", color = Color.White, style = MaterialTheme.typography.titleMedium)
                                Text(blockedMessage ?: errorMessage.orEmpty(), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                                TextButton(
                                    onClick = {
                                        if (blockedMessage == null) {
                                            onReloadSource(video.id)
                                        } else {
                                            // 设备不解码（如 Dolby Vision）：重载无效，真实动作是换源
                                            onReplaceSource(video.id)
                                        }
                                    },
                                    modifier = Modifier.padding(top = 12.dp),
                                ) {
                                    Text(if (blockedMessage == null) "重试" else "更换视频", color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    } else if (BufferingIndicatorPolicy.shouldShow(latestControls.isSourcePlaying(video.id), isSeeking, video.player.playbackState)) {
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
                                color = MediaTokens.mediaOn,
                                topLeft = Offset(currentRoi.left * size.width, currentRoi.top * size.height),
                                size = androidx.compose.ui.geometry.Size(
                                    currentRoi.width() * size.width,
                                    currentRoi.height() * size.height,
                                ),
                                style = Stroke(2.dp.toPx()),
                            )
                        }
                    }
                    val start = roiStart
                    val end = roiEnd
                    if (start != null && end != null) {
                        Canvas(Modifier.fillMaxSize()) {
                            drawRect(
                                color = MediaTokens.telemetryDot,
                                topLeft = Offset(minOf(start.x, end.x), minOf(start.y, end.y)),
                                size = androidx.compose.ui.geometry.Size(
                                    kotlin.math.abs(end.x - start.x),
                                    kotlin.math.abs(end.y - start.y),
                                ),
                                style = Stroke(2.dp.toPx()),
                            )
                        }
                    }
                    // 检查页帧对比层：五种方式（含并排=参考帧/目标帧双帧并排）都渲染 pair
                    if (isInspectionTarget && inspectionPair != null && inspectionMode != null) {
                        FrameInspectionImage(
                            reference = inspectionPair.reference,
                            target = inspectionPair.target,
                            mode = inspectionMode,
                            overlayOpacity = inspectionOverlayOpacity,
                            wipePosition = wipePosition,
                            roi = roiRect?.let { com.guanlan.compare.analysis.NormalizedRoi(it.left, it.top, it.right, it.bottom) },
                            blinkIntervalMs = inspectionBlinkIntervalMs,
                        )
                    }
                    else if (isInspectionTarget && inspectionPair == null && inspectionMode != null) {
                        Text(
                            "正在提取对比帧…",
                            modifier = Modifier.align(Alignment.TopCenter).padding(6.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    // 单路 seek 预览：锚在帧 Box（TopStart + 相对 offset）。帧 Box 尺寸/位置拖动期间不变，
                    // 右侧时间文本宽度变化不再带动弹窗左右抖动；屏顶放不下时等比缩小；
                    // 帧未提取完成前不渲染占位框（用户拍板：不要先占位），缓存命中秒出、未命中提取完再出
                    if (controls.sourceSeekPreviewFor == video.id) {
                        val previewFrame = controls.sourceSeekPreview?.frames?.firstOrNull()
                        val tr = trackBounds
                        if (tr != null && previewFrame != null) {
                            val gapPx = with(density) { 10.dp.toPx() }
                            // 尺寸按拖动起始冻结：remember(dragKey) 拖动期间不重算
                            val cfg = androidx.compose.ui.platform.LocalConfiguration.current
                            val geo = remember(controls.sourceSeekPreviewFor, video.id, cfg) {
                                val availAbove = (tr.top - gapPx).coerceAtLeast(0f)
                                val fitWdp = availAbove / density.density * (200f / 112f)
                                val pw = minOf(340f, fitWdp).toInt().dp.coerceIn(120.dp, 340.dp)
                                val sw = with(density) { cfg.screenWidthDp.dp.toPx() }
                                val pxW = with(density) { pw.toPx() }
                                val pxH = pxW * 112f / 200f
                                // 窗口绝对位：水平屏幕居中；预览底贴轨道顶上方 gap
                                val winX = (sw / 2f - pxW / 2f).coerceIn(0f, (sw - pxW).coerceAtLeast(0f))
                                val winY = (tr.top - pxH - gapPx).coerceAtLeast(0f)
                                Triple(pw, winX.toInt() - paneOrigin.x, winY.toInt() - paneOrigin.y)
                            }
                            val (previewW, ox, oy) = geo
                            androidx.compose.ui.window.Popup(
                                alignment = Alignment.TopStart,
                                offset = androidx.compose.ui.unit.IntOffset(ox, oy),
                                properties = androidx.compose.ui.window.PopupProperties(focusable = false),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    PreviewFrame(previewFrame.bitmap, previewFrame.label, Modifier.width(previewW))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun VideoMetadataOverlay(
    video: CompareVideo,
    onRoleChange: (String, SourceRole) -> Unit,
    interactive: Boolean = true,
    detached: Boolean = false,
    /** 只显示「独立」标记（视频标识关闭时）：省略参数详情，徽章只占角色点+独立 */
    hideDetails: Boolean = false,
    /** 连角色圆点也省掉（只有性能条陪同的那一档不需要角色信息，只报独立状态） */
    markOnly: Boolean = false,
) {
    var showRoleDialog by remember(video.id) { mutableStateOf(false) }
    val allDetails = video.metadata?.let { m ->
        val base = VideoMetadataLabel.format(
            m.width, m.height, m.mimeType, m.frameRate,
            // 只用容器元数据声明码率（用户拍板：不做实时/平均覆盖）
            m.bitrateBps,
        )
        // 动态范围标注：非 SDR/UNKNOWN 时显式标出（观察工具对信号档位敏感）
        val rangeLabel = when (m.dynamicRange) {
            VideoDynamicRange.DOLBY_VISION -> " · 杜比视界"
            VideoDynamicRange.HDR10 -> " · HDR10"
            VideoDynamicRange.HLG -> " · HLG"
            else -> ""
        }
        (base + rangeLabel)
    }
        ?: video.player.videoSize.height.takeIf { it > 0 }?.let { "${it}p" }
        ?: ""
    val details = if (hideDetails) "" else allDetails
    // 徽标统一●；色系区分角色：参考青/超分橙/补帧粉/未分配灰（参考不再有文字，靠色系+固定位呈现）
    Row(
        Modifier.fillMaxWidth().padding(
            start = OverlayHorizontalInset,
            top = 6.dp,
            end = OverlayHorizontalInset,
            bottom = 10.dp,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 左侧信息徽章：● 圆点 + 角色 + 参数；点击可分配角色
        Surface(
            modifier = Modifier
                .then(if (interactive) Modifier.clickable { showRoleDialog = true } else Modifier),
            shape = RoundedCornerShape(6.dp),
            color = MediaTokens.mediaBadge,
        ) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!markOnly) {
                    Text("●", color = MediaTokens.roleColor(video.role), style = MaterialTheme.typography.labelSmall)
                }
                if (details.isNotEmpty()) {
                    Text(" · $details", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                }
                // 独立标记并入标识条同一行；淡入淡出避免整条徽章跳（开关/控件显隐时）
                androidx.compose.animation.AnimatedVisibility(
                    visible = detached,
                    enter = androidx.compose.animation.fadeIn(
                        animationSpec = androidx.compose.animation.core.tween(180),
                    ) + androidx.compose.animation.expandHorizontally(
                        animationSpec = androidx.compose.animation.core.tween(180),
                    ),
                    exit = androidx.compose.animation.fadeOut(
                        animationSpec = androidx.compose.animation.core.tween(140),
                    ) + androidx.compose.animation.shrinkHorizontally(
                        animationSpec = androidx.compose.animation.core.tween(140),
                    ),
                ) {
                    Text(
                        // markOnly（只开性能条那一档）时省掉前置的分隔点
                        if (markOnly) "独立" else " · 独立",
                        color = Color.White.copy(alpha = 0.9f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
    if (showRoleDialog) {
        AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            onDismissRequest = { showRoleDialog = false },
            title = { Text("选择角色") },
            text = {
                Column {
                    SourceRole.entries.forEach { role ->
                        // REF 路不可清除（锚恒定）；非 REF 可选"未分配"清除已分配角色
                        val disabled = video.isReference && role == SourceRole.UNASSIGNED
                        TextButton(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !disabled,
                            onClick = { onRoleChange(video.id, role); showRoleDialog = false },
                        ) {
                            Text(
                                role.label,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                            )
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
    performance: com.guanlan.compare.playback.PerformanceSessionState?,
    telemetry: com.guanlan.compare.playback.PlaybackTelemetry,
    sync: com.guanlan.compare.playback.SyncTelemetry,
    sourceFrameRate: Float?,
    isReady: Boolean,
    isPlaying: Boolean,
    /** 独立标记并入本行（「只开性能条」那一档；独立路且视频标识关时），落在**末位** */
    trailingDetached: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val display = com.guanlan.compare.playback.PerformanceDisplayPolicy.build(
        performance,
        telemetry,
        sync,
        sourceFrameRate,
        isReady,
        isPlaying,
    )
    // 长按导航有明确动作标签（快进/回看/前进）时整行冻结为单胶囊，免 fps/漂移每 350ms 横跳（「徽章横跳」真身）；
    // 纯 seek/步进/纠偏这类无动作标签的短导航不冻结——直接显示实时徽章（很快，不引入「定位中」僵停观感）
    // 长按提示已统一由**视频居中的倍率徽章**承担（HoldSpeedBadge）；性能条不再重复显示
    // 同一件事——原先前者把 fps/掉帧/漂移整行顶掉，等于一条提示换掉三条读数。
    val liveDriftMs = kotlin.math.abs(sync?.driftMs ?: 0L)
    val statusColor = when {
        telemetry.errorMessage != null -> MediaTokens.statusError
        liveDriftMs >= 100L -> MediaTokens.statusWarning
        else -> Color.White
    }
    // 漂移/状态色平滑过渡：播放中颜色瞬跳刺眼（300ms 标准过渡；减动效用 snap 直切）
    val colorSpec: androidx.compose.animation.core.FiniteAnimationSpec<Color> =
        if (rememberReducedMotion()) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(300)
    val animatedFpsColor by androidx.compose.animation.animateColorAsState(statusColor, colorSpec, label = "perfFps")
    // 左内缩取共享常量，使首枚胶囊与标识条左边缘齐平（改前是 8dp，比标识条少 2dp）
    Row(
        modifier = modifier.fillMaxWidth().padding(
            start = OverlayHorizontalInset,
            top = 5.dp,
            end = 8.dp,
            bottom = 5.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PerfCapsule("${display.actualFps} fps", animatedFpsColor)
        if (display.droppedFrames != "--") PerfCapsule("掉帧 ${display.droppedFrames}", Color.White)
        // seek/缓冲期间 liveSync 断开会让漂移与 "--" 互切：保留最后已知字串和
        // 稳定不透明度；缓冲只是状态胶囊的职责，不再驱动漂移文字/颜色闪烁
        val lastDriftText = remember { mutableStateOf("--") }
        if (display.drift != "--") lastDriftText.value = display.drift
        val stableDriftColor by androidx.compose.animation.animateColorAsState(
            targetValue = when {
                telemetry.errorMessage != null -> MediaTokens.statusError
                liveDriftMs >= 100L -> MediaTokens.statusWarning
                else -> MediaTokens.statusNormal
            },
            animationSpec = colorSpec,
            label = "stableDrift",
        )
        PerfCapsule("漂移 ${lastDriftText.value}", stableDriftColor)
        // 「独立」并入本行**末位**（用户拍板：只在性能条陪同那一档出现）：
        // 与「视频标识开」时那枚同样走淡入淡出/水平展开，形态一致。
        androidx.compose.animation.AnimatedVisibility(
            visible = trailingDetached,
            enter = androidx.compose.animation.fadeIn(
                animationSpec = androidx.compose.animation.core.tween(180),
            ) + androidx.compose.animation.expandHorizontally(
                animationSpec = androidx.compose.animation.core.tween(180),
            ),
            exit = androidx.compose.animation.fadeOut(
                animationSpec = androidx.compose.animation.core.tween(140),
            ) + androidx.compose.animation.shrinkHorizontally(
                animationSpec = androidx.compose.animation.core.tween(140),
            ),
        ) {
            PerfCapsule("独立", Color.White.copy(alpha = 0.9f))
        }
    }
}

@Composable
private fun PerfCapsule(
    text: String,
    contentColor: Color,
) {
    Surface(shape = RoundedCornerShape(6.dp), color = MediaTokens.mediaBadge) {
        Text(
            text,
            Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
        )
    }
}

/** 工作区 PlayerView 登记表（videoId→view，主线程访问）：瞬态表面拆除时把 player 归还给它 */
internal object WorkspaceSurfaceRegistry {
    val views = mutableMapOf<String, androidx.media3.ui.PlayerView>()

    /** 瞬态表面（检查页/全屏预览）登记表：用于在返回手势提交时提前收回表面所有权 */
    val transientViews = mutableMapOf<String, androidx.media3.ui.PlayerView>()

    /**
     * 把 player 从瞬态表面收回工作区表面。**必须在提交滑出一开始调用**：
     * 等到瞬态 View 自己销毁时（真机日志实锤比换页晚 69ms）工作区已经露出，
     * 那一下「清 surface + 重绑」就是检查页返回的闪。
     * 收回后瞬态 View 的 player 字段已是 null，其 onRelease 与迟到的表面销毁回调
     * 都被 PlayerView.setPlayer 的同实例守卫早退（1.11.0 字节码 this.player == player → return，升级后已复核），
     * 不会再二次清 surface。
     */
    /** 已提前收回工作区的瞬态路（取消手势时要还回去，否则检查页画面空白） */
    private val reclaimed = mutableSetOf<String>()

    /**
     * 预热记录：重绑之后解码器要重新出帧（真机抽帧实测约 150ms，暂停态亦然，
     * 因为换 surface 会 flush 解码器并从关键帧重解）。这段时间工作区格子是**纯黑**，
     * 所以滑出动画必须等这些路真的画出新帧才能起跳，否则露出来的就是黑块。
     */
    var warmSinceMs = 0L
        private set
    var warmIds: List<String> = emptyList()
        private set

    /** 把检查页瞬态表面的 player 收回工作区 View（幂等：已收回的路直接跳过） */
    fun reclaimToWorkspace() {
        val queue = ArrayDeque<String>()
        for ((videoId, transientView) in transientViews.entries) {
            if (videoId in reclaimed) continue
            val player = transientView.player ?: views[videoId]?.player ?: continue
            transientView.player = null // 断绑瞬态表面（同实例守卫使后续拆除回调早退）
            reclaimed.add(videoId)
            queue.addLast(videoId)
            RuntimeLog.log("pv:$videoId reclaim")
        }
        if (queue.isEmpty()) return
        // 重绑**按帧分摊**：4 路在同一帧内 clear+rebind 会让提交动画开头掉 2~4 帧
        // （真机日志实锤：reclaim 后 300ms 内 jank 33/33/82ms）。瞬态表面已先全部断绑，
        // 工作区 SurfaceView 仍显示各自最后一帧，且此刻被检查页盖着 → 逐帧重绑不可见
        val choreographer = android.view.Choreographer.getInstance()
        object : android.view.Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                val videoId = queue.removeFirstOrNull() ?: return
                views[videoId]?.let { workspaceView ->
                    val player = workspaceView.player
                    if (player != null) {
                        workspaceView.player = null // 绕开同实例早退，强制走完整 setPlayer 重绑
                        workspaceView.player = player
                    }
                }
                if (!queue.isEmpty()) choreographer.postFrameCallback(this)
            }
        }.also { choreographer.postFrameCallback(it) }
        warmSinceMs = android.os.SystemClock.elapsedRealtime()
        warmIds = queue.toList()
    }

    /** 该路是否已提前收回（true=已收回，拆除时不必再归还一次） */
    fun takeReclaimed(videoId: String): Boolean = reclaimed.remove(videoId)

    /** 提交滑出被新手势取消：检查页还要继续显示，把表面还给瞬态 View */
    fun reacquireTransient() {
        warmSinceMs = 0L
        warmIds = emptyList()
        for (videoId in reclaimed.toList()) {
            reclaimed.remove(videoId)
            val transientView = transientViews[videoId]
            val player = views[videoId]?.player
            // 两个前置条件任一不满足，表面就还不回去——检查页会停在旧帧/空白，
            // 而这是「取消返回手势」才走到的路径（难复现）。原先 continue 无声，
            // 现场只剩「画面黑了」这一个观测；补一行日志让这条分支可取证。
            if (transientView == null || player == null) {
                RuntimeLog.log(
                    "pv:$videoId reacquire-skip transient=${transientView != null} player=${player != null}",
                )
                continue
            }
            transientView.player = null
            transientView.player = player
            RuntimeLog.log("pv:$videoId reacquire")
        }
    }
}

@Composable
internal fun VideoPreview(
    video: CompareVideo,
    modifier: Modifier,
    forceTextureView: Boolean = false,
    resizeMode: Int,
    cropRegion: com.guanlan.compare.analysis.NormalizedRoi? = null,
    /**
     * 瞬态表面（检查页/全屏 Dialog）：不登记进 WorkspaceSurfaceRegistry。
     * 检查页与工作区两套 PlayerView 同时绑同一批 player，检查页拆除时
     * onRelease 清 surface 曾把工作区画面清黑一帧（落地闪实测根因）——
     * 现拆绑后立刻把 player 归还给登记的工作区 PlayerView，工作区不丢帧。
     */
    transientSurface: Boolean = false,
) {
    val rm = resizeMode
    // 方向变化作强制重绑信号：反复切方向时 TextureView 的 SurfaceTexture 销毁重建，
    // 同一 player 实例再赋值会被 PlayerView.setPlayer 早退、不重绑 surface → 黑屏
    val orientationKey = LocalConfiguration.current.orientation
    var boundKey by remember { mutableStateOf(Int.MIN_VALUE) }
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    var paneSize by remember { mutableStateOf(androidx.compose.ui.geometry.Size.Zero) }
    var lastCropSig by remember { mutableStateOf("") }
    // 反复切方向后部分路黑屏（进度推进但无帧）：TextureView 的 SurfaceTexture 销毁重建后，
    // 同实例 setPlayer 被 PlayerView 早退不重绑。方向变化后延迟强制走 surface API 重绑
    Box(
        modifier.background(Color.Black, RectangleShape).onSizeChanged { paneSize = androidx.compose.ui.geometry.Size(it.width.toFloat(), it.height.toFloat()) },
    ) {
        // 表面类型必须在 metadata 就绪后才定，且 metadata 到达时要能重选：
        // loadVideos 里 selectedUris 是同步填充的，元数据却在 IO 协程之后才写回 videoMetadata，
        // 所以首帧组合时 video.metadata 恒为 null；原条件 `metadata?.dynamicRange != SDR` 在 null 时
        // 算出 true → 给 SDR 视频建了 SurfaceView，而 AndroidView 的 factory 不会重跑 →
        // 整场会话都用错表面（真机日志 pv:…factory surfaceClass=SurfaceView × 4 路 SDR 即此）。
        // 未知时先按 TextureView 回退（同 forceTextureView 路径）；metadata 到达后仅非 SDR 会切换一次，
        // 此时播放器尚未 setMediaItem，无画面可闪。
        val useSurfaceView = video.metadata?.dynamicRange?.let { it != VideoDynamicRange.SDR } == true
        key(useSurfaceView) {
        AndroidView(
                factory = { context ->
                    val layout = when {
                        forceTextureView -> com.guanlan.compare.R.layout.view_player_texture
                        useSurfaceView -> com.guanlan.compare.R.layout.view_player_surface
                        else -> com.guanlan.compare.R.layout.view_player_texture
                    }
                    android.view.LayoutInflater.from(context)
                        .inflate(layout, null, false)
                        .let { it as PlayerView }
                        .also { playerViewRef = it }
                        .apply {
                            player = video.player
                            // 裁剪模式走 FILL：视频铺满表面（无黑边），便于 TextureView 矩阵按区域缩放
                            setResizeMode(if (cropRegion != null) AspectRatioFrameLayout.RESIZE_MODE_FILL else rm)
                            // Media3 1.5.1 官方开关：Compose 中 SurfaceView 旋转/布局变化的
                            // surface 同步 bug（用户日志实锤：非 SDR 路走 SurfaceView，
                            // 转向后黑屏、playerState 正常）。用 API 34 SurfaceSyncGroup 协调切换
                            setEnableComposeSurfaceSyncWorkaround(true)
                            if (transientSurface) {
                                WorkspaceSurfaceRegistry.transientViews[video.id] = this
                            } else {
                                WorkspaceSurfaceRegistry.views[video.id] = this
                            }
                            RuntimeLog.log(
                                "pv:${video.id} factory playerState=${player?.playbackState} orient=$orientationKey " +
                                    "dyn=${video.metadata?.dynamicRange} surfaceClass=${videoSurfaceView?.javaClass?.simpleName}",
                            )
                        }
                },
                onRelease = { pv ->
                    // 销毁时先与 player 断绑：旧 view 的 SurfaceTexture 销毁回调若在新 view
                    // 绑定后才到达，会把 player 的 surface 清成 null（反复转向黑屏真因）。
                    // 断绑后回调进来时 PlayerView.player==null，不再触碰 player 的 surface
                    RuntimeLog.log(
                        "pv:${video.id} release playerState=${video.player?.playbackState} transient=$transientSurface",
                    )
                    pv.player = null
                    if (playerViewRef == pv) playerViewRef = null
                    if (WorkspaceSurfaceRegistry.views[video.id] === pv) {
                        WorkspaceSurfaceRegistry.views.remove(video.id)
                    } else if (transientSurface &&
                        WorkspaceSurfaceRegistry.transientViews.remove(video.id) === pv &&
                        !WorkspaceSurfaceRegistry.takeReclaimed(video.id)
                    ) {
                        // 瞬态表面（检查页）拆除：把 player 归还给工作区 PlayerView。
                        // 必须先置 null 再赋值——PlayerView.setPlayer 对同一实例直接早退
                        // （1.10.1 字节码：this.player == player → return），
                        // 早退就不走 setVideoSurfaceView/TextureView，player 的 surface 停在
                        // 上面断绑时被清成 null 的状态 → 落地后工作区黑一帧（=用户看到的闪，
                        // 与本文件 orientationKey 注释记录的同款「重绑早退」坑）
                        WorkspaceSurfaceRegistry.views[video.id]?.let { workspaceView ->
                            val target = workspaceView.player ?: video.player
                            workspaceView.player = null
                            workspaceView.player = target
                            RuntimeLog.log("pv:${video.id} handback rebound=$target")
                        }
                    }
                },
                update = { it.player = video.player; it.resizeMode = if (cropRegion != null) AspectRatioFrameLayout.RESIZE_MODE_FILL else resizeMode },
            modifier = Modifier.fillMaxSize()
                // 布局期兑底：onGloballyPositioned 在每次布局后触发（尺寸保证有效），确保切片矩阵始终被应用
                .onGloballyPositioned {
                    val cr = cropRegion ?: return@onGloballyPositioned
                    val tv = (playerViewRef?.videoSurfaceView as? android.view.TextureView) ?: return@onGloballyPositioned
                    applyCropMatrix(tv, cr)
                    val sig = "${video.id} w=${tv.width} h=${tv.height} l=${cr.left} t=${cr.top}"
                    if (sig != lastCropSig) {
                        lastCropSig = sig
                        RuntimeLog.log("crop:$sig")
                    }
                },
        )
        }
        // 裁剪模式：用 TextureView.setTransform 硬件矩阵做对齐切片裁剪（替代父 clip／叠层）
        if (cropRegion != null) {
            val cr = cropRegion
            LaunchedEffect(paneSize, cr, boundKey, orientationKey, video.id) {
                // 等一帧确保布局未定、TextureView 尺寸有效后再设矩阵（反复切布局时旧时序会漏设驱动左上角）
                androidx.compose.runtime.withFrameNanos { }
                val tv = (playerViewRef?.videoSurfaceView as? android.view.TextureView) ?: return@LaunchedEffect
                applyCropMatrix(tv, cr)
            }
        }
    }
}

/** 把归一化区域映射到 TextureView：矩阵平移单位是像素（此前传归一化值≈-1px 等于没平移 → 四块全显左上区域） */
private fun applyCropMatrix(tv: android.view.TextureView, cr: com.guanlan.compare.analysis.NormalizedRoi) {
    val w = tv.width
    val h = tv.height
    if (w <= 0 || h <= 0) return
    val m = android.graphics.Matrix()
    m.setValues(cropMatrixValues(cr, w, h))
    tv.setTransform(m)
}

/** 区域→视图映射矩阵：view = scale×buffer + translate；translate 单位像素 = -region起点×view尺寸/区域尺寸 */
internal fun cropMatrixValues(
    cr: com.guanlan.compare.analysis.NormalizedRoi,
    viewW: Int,
    viewH: Int,
): FloatArray {
    val dw = cr.right - cr.left
    val dh = cr.bottom - cr.top
    if (dw <= 0f || dh <= 0f || viewW <= 0 || viewH <= 0) return FloatArray(9)
    return floatArrayOf(
        1f / dw, 0f, -cr.left * viewW / dw,
        0f, 1f / dh, -cr.top * viewH / dh,
        0f, 0f, 1f,
    )
}

/** 倍速显示：面板与进度条共用同一份（原先两文件各写一份，改一处就会两边显示不一致）。 */
internal fun formatSpeed(value: Float): String = "%.1fx".format(value)

/** popover 进入动画：淡入+轻缩放（150ms；退出随 Popup 移除瞬时，平台同类行为） */
@Composable
private fun PopoverEnterAnimation(content: @Composable () -> Unit) {
    val reducedMotion = rememberReducedMotion()
    AnimatedVisibility(
        visible = true,
        enter = if (reducedMotion) androidx.compose.animation.EnterTransition.None
        else fadeIn(tween(150)) + scaleIn(initialScale = 0.92f, animationSpec = tween(180)),
        exit = androidx.compose.animation.ExitTransition.None,
    ) { content() }
}

/** 共享横条（单路音量/全局音量/信息亮度的内联 slider 条）：圆角12、高40、padding 12、间距10，对齐 md3-live source-volume-inline/compact-slider-popover */
@Composable
private fun PopoverSliderBar(
    icon: @Composable () -> Unit,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(horizontal = 12.dp).height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        icon()
        SlimSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            modifier = Modifier.weight(1f),
        )
        Text(
            valueLabel,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            modifier = Modifier.width(42.dp),
            maxLines = 1,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}

/** 细轨道 Slider，对齐基准 tile-range/--range-value：3dp 渐变轨道 + 14dp 主色 thumb */
@Composable
private fun SlimSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val fraction = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
    BoxWithConstraints(
        // 自绘滑杆原先零语义：TalkBack 看不见它，自动化测试也拿不到可拖动的节点
        // （只能量到旁边的文案，拖文案不触发任何手势）。补 ProgressBarRangeInfo 后
        // 可访问性与可测性一并解决。不可用时用 disabled() 如实告知。
        modifier = modifier
            .height(24.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange)
                if (!enabled) disabled()
            }
            .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            val slop = 6.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = true)
                val startX = down.position.x
                fun posFor(x: Float): Float {
                    val f = (x / size.width).coerceIn(0f, 1f)
                    return valueRange.start + (valueRange.endInclusive - valueRange.start) * f
                }
                onValueChange(posFor(startX))
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull() ?: break
                    if (change.changedToUp()) break
                    if (change.pressed && kotlin.math.abs(change.position.x - startX) >= slop) {
                        onValueChange(posFor(change.position.x))
                        change.consume()
                    }
                }
            }
        },
    ) {
        Box(Modifier.fillMaxWidth().height(3.dp).align(Alignment.Center).background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp)))
        Box(Modifier.fillMaxWidth(fraction).height(3.dp).align(Alignment.CenterStart).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
        Box(
            Modifier.size(14.dp).align(Alignment.CenterStart).offset(x = maxWidth * fraction - 7.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50)),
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

/** 总时长显示：未知/未就绪（≤0）用 --:--，与播放中占位区分。 */
private fun formatDuration(durationMs: Long): String =
    if (durationMs > 0L) formatTime(durationMs) else "--:--"

/**
 * 坐标查询计时（诊断）：[positionInWindow] / [boundsInWindow] 会沿祖先图层链触发
 * `GraphicsLayerOwnerLayer.mapBounds → getMatrix → updateMatrix`（每次 `new` 两个 float[16]
 * 并跑全套 rotate/scale/timesAssign）。真机采样里这条链在滑动期占 20~40% 主线程样本，
 * 但来源有两家（Compose 语义机器 / 我们自己的 onGloballyPositioned），需要读数分开。
 */
private inline fun <T> timedCoords(block: () -> T): T {
    val startedAt = System.nanoTime()
    val result = block()
    com.guanlan.compare.diagnostics.RecompositionProbe
        .recordTime("coords", System.nanoTime() - startedAt)
    return result
}
