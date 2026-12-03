package com.paneplay.feature.compare

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.paneplay.diagnostics.RecompositionProbe
import com.paneplay.media.VideoMetadata
import com.paneplay.navigation.AppDestination
import com.paneplay.navigation.PredictiveBackMotion
import com.paneplay.playback.SourceRole
import com.paneplay.ui.glass.ToolbarGlassMode
import com.paneplay.ui.theme.Spacing
import com.paneplay.ui.theme.TopLevelSnackbarHost
import com.paneplay.ui.theme.rememberReducedMotion
import com.paneplay.ui.theme.showReplacing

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
     * 只用于显示。禁止拿它做容器 MIME 判定——`VideoMetadata.displayName` 参与
     * `VideoContainerMime.preferFor`/`isVideoUri`，被别名覆盖会让 MPEG-TS 预判失效
     * （每次白费约 2.2 秒扫描）。
     */
    val customName: String? = null,
    /**
     * **显示编号**（1 起），由装配方按**显示位置**写入——排序后第几格就是视频几。
     *
     * 为什么不在这里用 `id` 反解：`id` 是**身份**（"video-N" 按导入下标派生），
     * 排序后与显示位置不再相等。在这里反解会让画面、检查页、循环目标的编号
     * 停在旧值上（用户报障：「顺序调换了，但视频 n 还是不变」）。
     *
     * `0` = 未填（测试构造等），此时回落按身份算，保证旧调用点不炸。
     */
    val displayNumber: Int = 0,
    /**
     * 该路当前是否**被隐藏**（临时屏蔽，画面不显示、但仍占「视频列表」一行）。
     *
     * 由装配方按 `hiddenSlots` 写入。隐藏路**不进画面**（装配时就已过滤掉），
     * 但仍以 [hidden] = true 出现在列表里，供用户点眼睛恢复。
     *
     * 隐藏与删除的区别：隐藏保留设置与播放器实例（可瞬时恢复）、不入存档；
     * 删除清设置、释放播放器、入存档且不再占列表行。
     */
    val hidden: Boolean = false,
)

/**
 * 显示用名称：自定义名优先，回落「视频 N」。
 *
 * N 取 [CompareVideo.displayNumber]，即**当前位置**的编号；装配方未填（0）时才退回按身份算。
 */
internal fun CompareVideo.displayLabel(): String =
    customName?.takeIf { it.isNotBlank() }
        ?: videoNumberLabel()

/** 序号文案（「视频 3」），不含自定义名。 */
internal fun CompareVideo.videoNumberLabel(): String =
    "视频 ${if (displayNumber > 0) displayNumber else identityNumber()}"

/** 身份序号（1 起）：从 "video-N" 反解，**与显示位置无关**，仅作 displayNumber 缺省时的兜底。 */
internal fun CompareVideo.identityNumber(): Int =
    id.substringAfterLast('-').toIntOrNull()?.plus(1) ?: 1

/**
 * **排序列表专用**名称：自定义名优先，其次文件名（去扩展名），最后「视频 N」。
 *
 * 为什么这里的回落要带文件名：排序列表里若显示「视频 N」，拖完序会出现
 * 「1. 视频 4」这种两个数字打架的行（用户明确要求改掉），故列表改按文件辨认。
 *
 * 同名消歧：同一文件可被导入两次（导入不去重），两行文件名完全一样、无法区分要拖哪个。
 * 此时按**导入次序**（身份序号）补后缀「(2)」「(4)」——用身份而非当前位置，
 * 拖动后后缀不变，不会一边拖一边改数字。文件名不同时完全不出现数字。
 *
 * [duplicateCount] 为该文件名在本次会话内的总出现次数，>1 才补后缀。
 */
internal fun CompareVideo.orderListLabel(duplicateCount: Int): String {
    customName?.takeIf { it.isNotBlank() }?.let { return it }
    val fileName = orderListBaseName()
    // 没有文件名可辨（元数据未就绪）时仍回落编号，否则会出现两行空白
    val base = fileName ?: "视频 ${if (displayNumber > 0) displayNumber else identityNumber()}"
    return if (duplicateCount > 1 && fileName != null) "$base (${identityNumber()})" else base
}

/**
 * 排序列表里用于**判重**的名称键：自定义名优先，其次文件名（去扩展名）。
 *
 * 无自定义名也无文件名时返回 null（调用方回落编号，不参与判重）。
 */
internal fun CompareVideo.orderListBaseName(): String? {
    customName?.takeIf { it.isNotBlank() }?.let { return it }
    val name = metadata?.displayName ?: return null
    return name.substringBeforeLast('.', name).trim().takeIf { it.isNotEmpty() }
}

/**
 * 计算每条路在排序列表里的**同名出现次数**（按 [orderListBaseName] 分组），
 * 供 [orderListLabel] 决定是否补消歧后缀。
 *
 * 传整份列表而不是让每行自己算：判重必须看到全部路，逐行算不出「有几路同名」。
 */
internal fun orderListDuplicateCounts(videos: List<CompareVideo>): Map<String, Int> {
    val counts = mutableMapOf<String, Int>()
    videos.forEach { video ->
        val key = video.orderListBaseName() ?: return@forEach
        counts[key] = (counts[key] ?: 0) + 1
    }
    return videos.associate { video ->
        video.id to (video.orderListBaseName()?.let { counts[it] } ?: 1)
    }
}

/**
 * 重命名对话框的**初始草稿值**：已重命名用自定义名，未命名用列表里显示的默认名。
 *
 * 抽成纯函数是为了可直测：`AlertDialog` + `OutlinedTextField` 在 Robolectric 下因光标闪烁
 * （无限动画）无法进入 idle，走 UI 断言的装置成本高且不稳（本轮实测两种时钟姿态都超时）。
 * 「未命名要预填默认名」这条判据由本函数承担，UI 只负责调用它。
 */
internal fun renameInitialDraft(video: CompareVideo, duplicateCount: Int): String =
    video.customName?.takeIf { it.isNotBlank() } ?: video.orderListLabel(duplicateCount)

/**
 * 重命名**保存时实际写入的值**：草稿与默认名一致（= 用户没改）写空串，否则写草稿。
 *
 * 写空串而非默认名，是为了不产生「假自定义名」：以后若改默认名规则（如文件名处理方式），
 * 这些路会跟着新规则走；固化下来则不会，且会话存档里多一堆冗余字符串。
 */
internal fun renameValueToPersist(draft: String, defaultName: String): String =
    if (draft.trim() == defaultName) "" else draft

/** 同上，附角色后缀（「· 参考」等），用于格上标签与检查页。 */
internal fun CompareVideo.displayLabelWithRole(): String =
    displayLabel() + when (role) {
        SourceRole.REF -> " · 参考"
        SourceRole.UNASSIGNED -> ""
        else -> " · ${role.label}"
    }

private enum class ComparePage(
    val label: String
) {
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
) {
    val title = if (page == ComparePage.WORKSPACE) sessionName.ifBlank { "视频对比" } else "像素检视"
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
            // 检查页顶栏**没有**更多菜单（2026-10-01 用户拍板移除）：⋮ 里原先只有「重新选择视频」，
            // 与单路控制层的「更换该路视频」（`onReplaceSource`）能力重复，留着只是个误导入口。
            // 设置键已撤（2026-10 用户决定：设置只从首页底栏进，本页不再给第二个入口）
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CompareScreen(
    // 入参按概念分成八组（见 CompareInputs.kt）。判据与默认值原样保留在组里。
    shell: CompareShell,
    session: CompareSession,
    transport: CompareTransport,
    appearance: CompareAppearance,
    loops: CompareLoops,
    inspection: CompareInspection,
    telemetry: CompareTelemetry,
    notices: CompareNotices,
) {
    val destination = shell.destination
    val predictiveBackProgress = shell.predictiveBackProgress
    val predictiveFling = shell.predictiveFling
    val predictiveFlipOn = shell.predictiveFlipOn
    val predictiveClosing = shell.predictiveClosing
    val entryProgress = shell.entryProgress
    val entryActive = shell.entryActive
    val onNavigate = shell.onNavigate
    val controlDrawerOpen = shell.controlDrawerOpen
    val onControlDrawerOpenChange = shell.onControlDrawerOpenChange
    val predictiveBackEnabled = shell.predictiveBackEnabled
    val settingsOpen = shell.settingsOpen
    val onOpenSettings = shell.onOpenSettings
    val onReturnHome = shell.onReturnHome
    val sessionName = shell.sessionName
    val videos = session.videos
    val orderListVideos = session.orderListVideos
    val onMoveVideo = session.onMoveVideo
    val onRenameVideo = session.onRenameVideo
    val canAddVideo = session.canAddVideo
    val canHideVideo = session.canHideVideo
    val canDeleteVideo = session.canDeleteVideo
    val onToggleHidden = session.onToggleHidden
    val onDeleteVideo = session.onDeleteVideo
    val pendingVideoDeletes = session.pendingVideoDeletes
    val onUndoVideoDelete = session.onUndoVideoDelete
    val onAddVideos = session.onAddVideos
    val onReplaceSource = session.onReplaceSource
    val onReloadSource = session.onReloadSource
    val onReferenceSourceChange = session.onReferenceSourceChange
    val offsetsMs = session.offsetsMs
    val onOffsetChange = session.onOffsetChange
    val onRoleChange = session.onRoleChange
    val anySourcePlaying = transport.anySourcePlaying
    val allEnded = transport.allEnded
    val isSeeking = transport.isSeeking
    val isMuted = transport.isMuted
    val onPlayPause = transport.onPlayPause
    val playbackSpeed = transport.playbackSpeed
    val onPlaybackSpeedChange = transport.onPlaybackSpeedChange
    val holdSpeed = transport.holdSpeed
    val onHoldSpeedChange = transport.onHoldSpeedChange
    val stepMs = transport.stepMs
    val stepMode = transport.stepMode
    val stepFrames = transport.stepFrames
    val referenceFrameRate = transport.referenceFrameRate
    val onStepModeChange = transport.onStepModeChange
    val onStepChange = transport.onStepChange
    val onStepFramesChange = transport.onStepFramesChange
    val onMuteChange = transport.onMuteChange
    val audioVolumePercent = transport.audioVolumePercent
    val onAudioVolumeChange = transport.onAudioVolumeChange
    val onSyncRestore = transport.onSyncRestore
    val allSourcesAsync = transport.allSourcesAsync
    val onScopeChange = transport.onScopeChange
    val autoReplay = transport.autoReplay
    val onAutoReplayChange = transport.onAutoReplayChange
    val resizeMode = transport.resizeMode
    val onResizeModeChange = transport.onResizeModeChange
    val onToggleScreenOrientation = transport.onToggleScreenOrientation
    val screenOrientation = transport.screenOrientation
    val onScreenOrientationChange = transport.onScreenOrientationChange
    val controls = transport.controls
    val toolbarConfig = appearance.toolbarConfig
    val toolbarGlassMode = appearance.toolbarGlassMode
    val panelGlassMode = appearance.panelGlassMode
    val sliderGlassMode = appearance.sliderGlassMode
    val displayMode = appearance.displayMode
    val onDisplayModeChange = appearance.onDisplayModeChange
    val overlayOpacity = appearance.overlayOpacity
    val onOverlayOpacityChange = appearance.onOverlayOpacityChange
    val isVideoOverlayEnabled = appearance.isVideoOverlayEnabled
    val onVideoOverlayEnabledChange = appearance.onVideoOverlayEnabledChange
    val performanceOverlayEnabled = appearance.performanceOverlayEnabled
    val onPerformanceOverlayEnabledChange = appearance.onPerformanceOverlayEnabledChange
    val blinkIntervalMs = appearance.blinkIntervalMs
    val onBlinkIntervalChange = appearance.onBlinkIntervalChange
    val inspectionMode = appearance.inspectionMode
    val onInspectionModeChange = appearance.onInspectionModeChange
    val pairOrientation = appearance.pairOrientation
    val onPairOrientationChange = appearance.onPairOrientationChange
    val loopDraftStartMs = loops.loopDraftStartMs
    val loopDraftEndMs = loops.loopDraftEndMs
    val loopRanges = loops.loopRanges
    val activeLoopIndex = loops.activeLoopIndex
    val onStartLoopRecording = loops.onStartLoopRecording
    val loopRecordPhase = loops.loopRecordPhase
    val onLoopRecordStart = loops.onLoopRecordStart
    val onLoopRecordEnd = loops.onLoopRecordEnd
    val onLoopRecordCommit = loops.onLoopRecordCommit
    val onToggleLoop = loops.onToggleLoop
    val onDeleteLoop = loops.onDeleteLoop
    val onClearLoop = loops.onClearLoop
    val pendingLoopDeletes = loops.pendingLoopDeletes
    val onUndoLoopDelete = loops.onUndoLoopDelete
    val pendingLoopClearCount = loops.pendingLoopClearCount
    val onUndoLoopClear = loops.onUndoLoopClear
    val onUpdateLoop = loops.onUpdateLoop
    val inspectionPositionMs = inspection.inspectionPositionMs
    val analysisTargetSource = inspection.analysisTargetSource
    val onAnalysisTargetChange = inspection.onAnalysisTargetChange
    val isFrameOperationRunning = inspection.isFrameOperationRunning
    val frameInspectionPair = inspection.frameInspectionPair
    val onSaveObservation = inspection.onSaveObservation
    val markers = inspection.markers
    val onAddMarker = inspection.onAddMarker
    val onAddMarkerAtPosition = inspection.onAddMarkerAtPosition
    val onDeleteMarker = inspection.onDeleteMarker
    val pendingMarkerDeletes = inspection.pendingMarkerDeletes
    val onUndoMarkerDelete = inspection.onUndoMarkerDelete
    val onUpdateMarkerNote = inspection.onUpdateMarkerNote
    val onSeekMarker = inspection.onSeekMarker
    val gestureSettings = inspection.gestureSettings
    val onGestureSettingsChange = inspection.onGestureSettingsChange
    val activeOperationMessage = inspection.activeOperationMessage
    val playbackTelemetry = telemetry.playbackTelemetry
    val syncTelemetry = telemetry.syncTelemetry
    val performanceStates = telemetry.performanceStates
    val readyStates = telemetry.readyStates
    val blockedStates = telemetry.blockedStates
    val statusMessage = notices.statusMessage
    val onDismissStatus = notices.onDismissStatus
    val panelMessage = notices.panelMessage
    val panelMessageAction = notices.panelMessageAction
    val panelMessageSection = notices.panelMessageSection
    val onPanelMessageAction = notices.onPanelMessageAction
    val resumeUndoSeconds = notices.resumeUndoSeconds
    val onResumeUndo = notices.onResumeUndo
    val onDismissResumeUndo = notices.onDismissResumeUndo

    val configuration = LocalConfiguration.current
    val layout = WorkspaceLayout.resolve(configuration.screenWidthDp, configuration.screenHeightDp)
    val isLandscape = layout == WorkspaceLayout.SHORT_LANDSCAPE
    val snackbarHostState = remember { SnackbarHostState() }
    val page = if (destination == AppDestination.INSPECT) ComparePage.INSPECT else ComparePage.WORKSPACE

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            // 时长必须显式给 Short（≈4s）：M3 在 actionLabel 非空时**默认走 Indefinite**，
            // 带「撤销」的提示会永不自动消失（1.4.0 字节码核实；design-log 记的「默认 4 秒」与
            // 实际行为不符，已按 4 秒对齐）。
            // D-08 标记撤销的入口已移到标记行内的占位条，这里不再传 actionLabel；时长仍显式给
            // Short，不依赖 M3 默认值（默认值随版本变，且带动作时会切 Indefinite）。
            snackbarHostState.showReplacing(it)
            onDismissStatus()
        }
    }
    val controlPanelContent: @Composable (Modifier) -> Unit = { modifier ->
        ControlDrawerPanel(
            ControlDrawerPanelArgs(
                modifier = modifier,
                videos = videos,
                onRoleChange = onRoleChange,
                onMoveVideo = onMoveVideo,
                onRenameVideo = onRenameVideo,
                orderListVideos = orderListVideos,
                canAddVideo = canAddVideo,
                canHideVideo = canHideVideo,
                canDeleteVideo = canDeleteVideo,
                onToggleHidden = onToggleHidden,
                onDeleteVideo = onDeleteVideo,
                pendingVideoDeletes = pendingVideoDeletes,
                onUndoVideoDelete = onUndoVideoDelete,
                onAddVideos = onAddVideos,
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
                onStartLoopRecording = onStartLoopRecording,
                onToggleLoop = onToggleLoop,
                onDeleteLoop = onDeleteLoop,
                onClearLoop = onClearLoop,
                pendingLoopDeletes = pendingLoopDeletes,
                onUndoLoopDelete = onUndoLoopDelete,
                pendingLoopClearCount = pendingLoopClearCount,
                onUndoLoopClear = onUndoLoopClear,
                onUpdateLoop = onUpdateLoop,
                panelMessage = panelMessage,
                panelMessageAction = panelMessageAction,
                panelMessageSection = panelMessageSection,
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
        )
    }
    val controlDrawerContent: @Composable () -> Unit = {
        // 面板滚动改由 ControlDrawerPanel 内部 LazyColumn 承担（惰性组合+绘制）
        // 标题也并入滚动列表（拍板：标题随内容滚动，回到旧行为）
        controlPanelContent(Modifier.fillMaxSize())
    }
    // 掉帧采样界面 tag：区分面板/设置页/工作区（含工具条滑动的掉帧归属）
    androidx.compose.runtime.LaunchedEffect(controlDrawerOpen, settingsOpen) {
        com.paneplay.diagnostics.FrameJankSampler.currentSurface = when {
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
            resizeMode = resizeMode,
            onResizeModeChange = onResizeModeChange,
            onReloadSource = onReloadSource,
        )
    }

    // 滑块条档位在**工作区入口**提供一次：格内浮层（VideoPane 的逐路音量条、
    // CroppedVideoPane 那条）就地读取。不逐层传参的理由见 LocalSliderGlassMode 的说明。
    @Composable
    fun glassWorkspace(inset: androidx.compose.ui.unit.Dp) {
        CompositionLocalProvider(LocalSliderGlassMode provides sliderGlassMode) { workspace(inset) }
    }
    // 工具条内两条滚动位置**提升到页面层**：面板打开时胶囊整个离开组合
    // （`if (... && !controlDrawerOpen)`），而 `rememberScrollState()` 定义在 WorkspaceToolbar
    // 内部 → 关闭面板后重新 remember 就回 0（用户反馈：退出控制面板会重置工具栏滚动位置）
    val toolbarHScroll = rememberScrollState()
    val toolbarVScroll = rememberScrollState()
    // 液态玻璃采样源：视频区挂 layerBackdrop 录制、工具栏胶囊采样它做折射。
    // 默认档**不挂录制**（toolbarGlassLayer 的门），回到零开销的现状外壳。
    val toolbarGlassBackdrop = rememberToolbarGlassBackdrop(toolbarGlassMode)
    // 工具栏两条滑块弹层（音量 / 亮度）：**开合与承载都在页面层**。
    // 原来它们是 `Popup`（独立窗口），玻璃在独立窗口里采不到视频区录制层 ⇒ 只能改页内浮层。
    var toolbarSliderPopover by remember { mutableStateOf<ToolbarSliderPopover?>(null) }
    var toolbarSliderAnchor by remember { mutableStateOf(IntRect.Zero) }
    var toolbarSliderVertical by remember { mutableStateOf(false) }
    val sliderPopoverGapPx = with(LocalDensity.current) { 4.dp.roundToPx() }
    val sliderPopoverPositionProvider = remember(toolbarSliderVertical, sliderPopoverGapPx) {
        ToolbarPopoverPositionProvider(toolbarSliderVertical, sliderPopoverGapPx)
    }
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
            openSliderPopover = toolbarSliderPopover,
            onSliderPopoverToggle = { kind, anchor, isVertical ->
                val willOpen = toolbarSliderPopover != kind
                toolbarSliderPopover = if (willOpen) kind else null
                toolbarSliderAnchor = anchor
                toolbarSliderVertical = isVertical
                // 页面级互斥：任一工具栏弹层打开就收起单路音量条（原 `onPopoverOpen` 的职责）
                if (willOpen) controls.onSourceVolumeOpenChange(null)
            },
            loopRecordPhase = loopRecordPhase,
            loopDraftStartMs = loopDraftStartMs,
            loopDraftEndMs = loopDraftEndMs,
            onLoopRecordStart = onLoopRecordStart,
            onLoopRecordEnd = onLoopRecordEnd,
            onLoopRecordCommit = onLoopRecordCommit,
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
        //
        // 录制态**恒不隐藏**：三键是本次录制的唯一入口（X 还是唯一退出路径），藏起来等于
        // 让用户点了「录制」却看不到 A/X/B、只能再翻出面板取消。参与计算的两个值都覆盖，
        // 否则横屏/同屏档（非 scrollDrivenToolbar）会走 anySourcePlaying 那条把胶囊藏掉。
        val recordSessionActive = LoopRecordingPolicy.isSessionActive(loopRecordPhase)
        val toolbarHidden = if (recordSessionActive) false
        else if (scrollDrivenToolbar) toolbarScrollHidden else anySourcePlaying
        // 工具条胶囊会因滚动/播放/面板/换页离场：它走了弹层不能留在原地
        // （原先弹层挂在 Popup 上、跟着按钮一起走，页内浮层没有这层绑定，必须显式收）
        LaunchedEffect(page, controlDrawerOpen, isLandscape, toolbarHidden) {
            toolbarSliderPopover = null
        }
        // 退出录制时把**隐藏位**复位：录制期间它可能已被滚动写脏（那时胶囊恒显、用户看不出），
        // 不复位的话退出瞬间胶囊会突然跳到隐藏位。
        //
        // 这里**不碰滚动位置**（`toolbarHScroll`/`toolbarVScroll`）。曾经的写法在进入录制时
        // `scrollTo(0)`，理由是"退出后用户看到的是滚动区从头开始"——那是个坏主意：用户滚动
        // 工具栏是为了够到某个功能，录制结束后想接着点它，回零等于把用户刚建立的方位丢掉。
        // 而且录制态本就不渲染滚动区（被三键接管），滚动位置既看不见也不会被改，
        // 保留原值才是"回到原样"。
        LaunchedEffect(recordSessionActive) {
            if (!recordSessionActive) {
                toolbarScrollHidden = false
            }
        }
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
        val flipModifier = if (flipActive) {
            Modifier.graphicsLayer {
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
                        f * (
                            PredictiveBackMotion.flingTargetPx(size.width) -
                                PredictiveBackMotion.foregroundShiftPx(p, size.width)
                        )
                    translationX = PredictiveBackMotion.backgroundShiftPx(fgShift, size.width)
                    scaleX = 1f; scaleY = 1f; alpha = 1f
                    clip = false
                    shadowElevation = 0f
                }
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
                                // 横屏**工具栏胶囊**依旧不启用玻璃：它竖排在视频区**右侧、不重叠**，
                                // 采样范围内没有可折射的下层内容，只会退化成无折射的半透明块还白付每帧录制开销。
                                // 即：录制层挂载看「面板要不要玻璃」，胶囊档位单独判（两者合流见 toolbarGlassLayer）。
                                Box(
                                    Modifier.weight(1f)
                                        // 三路：工具栏胶囊 / 控制面板 / 滑块条（工具栏两条音量·亮度弹层已改页内浮层）。
                                        // 漏一路＝那处玻璃采样不到，不崩但效果全丢。
                                        .toolbarGlassLayer(
                                            toolbarGlassMode.isGlass,
                                            panelGlassMode != null,
                                            sliderGlassMode.isGlass,
                                            toolbarGlassBackdrop,
                                        ),
                                ) { glassWorkspace(0.dp) }
                                // 横屏保持右置竖列（横屏卡的是高度，底部横条会把每格压扁），只把列做成胶囊。
                                // 胶囊宽 = 列宽 48，**不能加内边距**：面板与 scrim 的 end=60 让位（48+页边距 12）
                                // 是按这个数算死的，加到 56 会让面板压住胶囊 8dp。
                                // 高度不加外边距：两端与视频区 Box 齐平（实测原差 16dp = 上下各 8dp）
                                //
                                // 液态玻璃在横屏对**胶囊**不启用，理由见上一条注释。
                                //
                                // 录制描边也**不在横屏画**（用户拍板 2026-09-27）：横屏的胶囊是右侧 48dp 宽、
                                // 满高的**竖向列**，套一圈描边就变成给整列画外框——从截图看像是工具栏多了个
                                // 边框，而不是"正在录制"。竖屏那条横胶囊才是描边该有的形态。
                                // 横屏的录制提示由三键自身状态承担（A/B 点亮、X 由叉变打勾）。
                                ToolbarCapsule(
                                    glassMode = ToolbarGlassMode.DEFAULT,
                                    glassBackdrop = null,
                                ) { toolbar(true) }
                            }
                        } else {
                            // 竖屏：工具条搬到屏幕底部浮层（见下方胶囊），视频区独占剩余高度（有界），
                            // 同屏依赖此约束做一屏看全；滚动布局内容底部内缩 = 胶囊脚位
                            //
                            // 液态玻璃采样层挂在这里：把视频区内容录进 GraphicsLayer 供胶囊折射。
                            // 仅竖屏有意义（横屏竖列与视频区并列不重叠）；默认档 mode=DEFAULT 时完全不挂。
                            Box(
                                Modifier.weight(1f).fillMaxWidth().padding(horizontal = Spacing.page)
                                    // 三路判据，同横屏分支的说明
                                    .toolbarGlassLayer(
                                        toolbarGlassMode.isGlass,
                                        panelGlassMode != null,
                                        sliderGlassMode.isGlass,
                                        toolbarGlassBackdrop,
                                    )
                                    .nestedScroll(toolbarScrollConnection)
                            ) { glassWorkspace(ToolbarScrollInset) }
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
                            // 录制三键与滑动区整组换宽（三键是居中短排，通常比 8 项滑动区窄），
                            // 不加这层就只能在换内容的那一帧看到宽度硬跳。
                            .animateContentSize(
                                animationSpec = if (rememberReducedMotion()) snap()
                                else tween(LoopRecordingPolicy.EXIT_MS.toInt()),
                            )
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
        // 检查页＝盖在工作区之上的整页覆盖层（自带顶栏，无更多菜单）。
        // 工作区全程只有一份 VideoWorkspace/PlayerView：翻页时直接露出它，不再另挂第二份
        // （第二份缺 Scaffold padding→画面偏大，卸载时清表面→落地闪烁）。
        if (page == ComparePage.INSPECT) {
            Column(
                Modifier.fillMaxSize()
                    // 背景色必须写在 graphicsLayer 之后：写在前面就不受变换影响，
                    // 检查页滑走时白底矩形留在原地盖住底层（白色返回预览的根源）
                    .then(inspectSlideModifier)
                    .background(MaterialTheme.colorScheme.background)
                    // 原先由 Scaffold contentWindowInsets 垫的导航栏/状态栏/挖孔区，覆盖层自己补回；
                    // 必须含状态栏：只补导航栏时顶栏顶到屏幕最上沿，返回键与标题被盖住（2026-10-02 真机报障）。
                    // 不得用 `safeDrawing`——它**含键盘高度**（safeDrawing = systemBars ∪ cutout ∪ ime）：
                    // 一弹键盘就把整页从外面按键盘高度压掉，页面下方留出一大片空白（2026-10-02 用户报「备注会抬出
                    // 一大片空白」）。键盘避让下沉到检查页自己的滚动内容里（`InspectionPage` 根 Column 的 `imePadding()`）
                    // ——输入框照样能滚到键盘上方，而页面高度不被键盘吃掉。
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)),
            ) {
                ComparisonTopBar(
                    page = ComparePage.INSPECT,
                    sessionName = sessionName,
                    onBack = { onNavigate(AppDestination.COMPARE) },
                    onOpenSettings = onOpenSettings,
                )
                InspectionPage(
                    modifier = Modifier.weight(1f),
                    videos = videos,
                    isSeeking = isSeeking,
                    inspectionMode = inspectionMode,
                    onInspectionModeChange = onInspectionModeChange,
                    pairOrientation = pairOrientation,
                    onPairOrientationChange = onPairOrientationChange,
                    blinkIntervalMs = blinkIntervalMs,
                    onBlinkIntervalChange = onBlinkIntervalChange,
                    overlayOpacity = overlayOpacity,
                    inspectionPair = frameInspectionPair,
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
                    inspectionPositionMs = inspectionPositionMs,
                    isFrameOperationRunning = isFrameOperationRunning,
                    markers = markers,
                    onAddMarkerAtPosition = onAddMarkerAtPosition,
                    onDeleteMarker = onDeleteMarker,
                    pendingMarkerDeletes = pendingMarkerDeletes,
                    onUndoMarkerDelete = onUndoMarkerDelete,
                    onUpdateMarkerNote = onUpdateMarkerNote,
                    onSeekMarker = onSeekMarker,
                    onSaveObservation = onSaveObservation,
                )
            }
        }
    }
    // UI-21：窗口级顶层通知，浮在弹窗之上（基准 z-index 40）
    TopLevelSnackbarHost(snackbarHostState, bottomOffset = ToolbarFootprint + 16.dp)
    // 回到上次播放状态的撤销气泡：5 秒倒计时自动消失（专用气泡，不挤 statusMessage 链）
    ResumeUndoBubble(
        seconds = resumeUndoSeconds,
        bottomOffset = ToolbarFootprint + 16.dp,
        onUndo = onResumeUndo,
        onDismiss = onDismissResumeUndo,
    )
    // 工具栏两条滑块弹层（音量 / 亮度）：**页内**承载，玻璃才能在同一窗口里采样视频区录制层。
    // 必须在录制容器之外（这里是页面根 Box ✓）：放进录制容器会采到自己上一帧（拖影）。
    toolbarSliderPopover?.let { kind ->
        ToolbarSliderPopoverOverlay(
            kind = kind,
            anchorBounds = toolbarSliderAnchor,
            vertical = toolbarSliderVertical,
            glassMode = sliderGlassMode,
            backdrop = toolbarGlassBackdrop,
            positionProvider = sliderPopoverPositionProvider,
            audioVolumePercent = audioVolumePercent,
            onAudioVolumeChange = onAudioVolumeChange,
            isMuted = isMuted,
            onMuteChange = onMuteChange,
            controls = controls,
            onDismiss = { toolbarSliderPopover = null },
        )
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
                    // 现有 `shadowElevation = 12.dp` 在玻璃档由库的 `GlassShadow`（radius 24dp）代替，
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
    gestures: com.paneplay.playback.GestureSettings,
    /** 检查页叠层透明度；不可给默认值：漏传必须编译失败 */
    overlayOpacity: Long,
    displayMode: ComparisonDisplayMode,
    inspectionMode: InspectionMode,
    onReferenceSourceChange: (String) -> Unit,
    onRoleChange: (String, SourceRole) -> Unit,
    offsetsMs: Map<String, Long>,
    onOffsetChange: (String, Long) -> Unit,
    blinkIntervalMs: Long,
    playbackTelemetry: Map<String, com.paneplay.playback.PlaybackTelemetry>,
    performanceOverlayEnabled: Boolean,
    analysisTargetSource: String?,
    performanceStates: Map<String, com.paneplay.playback.PerformanceSessionState>,
    readyStates: Map<String, Boolean>,
    syncTelemetry: Map<String, com.paneplay.playback.SyncTelemetry>,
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
        analysisTargetSource = analysisTargetSource,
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

@androidx.compose.runtime.Immutable
class CompareScreenArgs(
    val shell: CompareShell,
    val session: CompareSession,
    val transport: CompareTransport,
    val appearance: CompareAppearance,
    val loops: CompareLoops,
    val inspection: CompareInspection,
    val telemetry: CompareTelemetry,
    val notices: CompareNotices,
)

@androidx.compose.runtime.Composable
fun CompareScreen(args: CompareScreenArgs) {
    CompareScreen(
        shell = args.shell,
        session = args.session,
        transport = args.transport,
        appearance = args.appearance,
        loops = args.loops,
        inspection = args.inspection,
        telemetry = args.telemetry,
        notices = args.notices,
    )
}
