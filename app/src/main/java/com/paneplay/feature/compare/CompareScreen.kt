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
import com.paneplay.analysis.FramePair
import com.paneplay.diagnostics.RecompositionProbe
import com.paneplay.media.VideoMetadata
import com.paneplay.navigation.AppDestination
import com.paneplay.navigation.PredictiveBackMotion
import com.paneplay.playback.SourceRole
import com.paneplay.playback.StepMode
import com.paneplay.ui.glass.PanelGlassMode
import com.paneplay.ui.glass.SliderGlassMode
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
     * 不能在组合期读 [entryProgress]：那会让动画每帧重组整个 CompareScreen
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
    /**
     * 「视频列表」的行集合：**含隐藏路**、不含已删除路（`videos` 是画面路，两者不同）。
     *
     * 默认取 [videos]，使不关心增删的调用点（测试、检查页）无需改动。
     */
    orderListVideos: List<CompareVideo> = videos,
    /** 加号可见性：列表行数 < 4（隐藏不改变行数，删除才减）。 */
    canAddVideo: Boolean = false,
    /** 活跃路数 > 2 时才允许隐藏/删除；不可用一律用禁用态表达。 */
    canHideVideo: Boolean = false,
    canDeleteVideo: Boolean = false,
    /** 隐藏 / 恢复某一路（临时屏蔽，不入存档）。 */
    onToggleHidden: (videoId: String) -> Unit = {},
    /** 删除某一路（有撤回窗口，过期才真正释放与清数据）。 */
    onDeleteVideo: (videoId: String) -> Unit = {},
    /**
     * 已进入行内撤销占位、尚未落地的视频（id 形如 `video-N`）。
     *
     * 窗口内列表数据**一动不动**：行数、编号、同框路数都不变，撤销只是把 id 从暂存里摘掉。
     */
    pendingVideoDeletes: Set<String> = emptySet(),
    /** 行内占位条「撤销」：仅摘掉暂存，不触发删除落地 */
    onUndoVideoDelete: (videoId: String) -> Unit = {},
    /** 点加号补路（多选）。 */
    onAddVideos: () -> Unit = {},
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
     * 三种布局**都生效**（竖屏 bottom sheet + 横屏右锚浮层）。横屏面板同样压在视频上，
     * 故录制层在横屏与竖屏都要挂——曾只在竖屏挂，导致横屏面板采样不到东西、
     * 只剩半透明表面色（真机 2026-09-26 报「横向的面板没有液态玻璃效果」）。
     * 与**工具栏胶囊**的判据不同：胶囊在横屏竖排于视频右侧、不重叠，横屏不启用玻璃。
     */
    panelGlassMode: PanelGlassMode?,
    /**
     * 滑块条（音量条 / 亮度条）观感档。**不给默认值**，理由同 [toolbarGlassMode]。
     * 音量条与亮度条共用这一档（用户 2026-10-05 拍板）。
     */
    sliderGlassMode: SliderGlassMode,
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
    /** 检查页并排对比摆放方向：自动（竖屏上下/横屏左右）、上下、左右 */
    pairOrientation: PairOrientation,
    onPairOrientationChange: (PairOrientation) -> Unit,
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
    onPlayPause: () -> Unit,
    /** 自动重播开关（autoReplay，播完回到片头） */
    autoReplay: Boolean = false,
    onAutoReplayChange: (Boolean) -> Unit = {},
    loopDraftStartMs: Long,
    /** 循环区面板内嵌反馈（Snackbar 被 Sheet 遮挡） */
    panelMessage: String?,
    panelMessageAction: String?,
    /** 反馈归属组：决定提示渲染在哪个折叠组内。 */
    panelMessageSection: PanelMessageSection? = null,
    onPanelMessageAction: () -> Unit,
    loopDraftEndMs: Long,
    loopRanges: List<com.paneplay.session.LoopRange>,
    activeLoopIndex: Int,
    /** 面板「录制」键：清草稿 → 进录制态 → 关面板（打点交给工具栏 A/X/B） */
    onStartLoopRecording: () -> Unit,
    /**
     * 区间录制相位。三态理由见 `LoopRecordingPhase`：点 X 后要先播完离场动画才清草稿，
     * 否则卡片顶部进度带会先塌成零宽再淡出。
     */
    loopRecordPhase: LoopRecordingPhase,
    onLoopRecordStart: () -> Unit,
    onLoopRecordEnd: () -> Unit,
    onLoopRecordCommit: () -> Unit,
    onToggleLoop: (Int) -> Unit,
    onDeleteLoop: (Int) -> Unit,
    onClearLoop: () -> Unit,
    /** 已进入行内撤销占位、尚未落地的循环预设（按实例身份匹配） */
    pendingLoopDeletes: List<com.paneplay.session.LoopRange> = emptyList(),
    /** 行内占位条「撤销」：只恢复，不触发删除落地 */
    onUndoLoopDelete: (com.paneplay.session.LoopRange) -> Unit = {},
    /** 整卡「清除全部预设并退出循环」的待清空条数（0 = 无暂存）；N 取自宿主快照 */
    pendingLoopClearCount: Int,
    /** 整卡矮条「撤销」：丢快照，列表区恢复原样 */
    onUndoLoopClear: () -> Unit,
    onUpdateLoop: (Int, com.paneplay.session.LoopRange) -> Unit = { _, _ -> },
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
    inspectionPositionMs: Long,
    statusMessage: String?,
    onDismissStatus: () -> Unit,
    /** 回到上次播放状态撤销气泡：秒数倒计时，0 不显示 */
    resumeUndoSeconds: Int = 0,
    onResumeUndo: () -> Unit = {},
    /** 点气泡本体：只收起提示，不撤销（撤销仍走 onResumeUndo） */
    onDismissResumeUndo: () -> Unit = {},
    isFrameOperationRunning: Boolean,
    analysisTargetSource: String?,
    onAnalysisTargetChange: (String) -> Unit,
    playbackTelemetry: Map<String, com.paneplay.playback.PlaybackTelemetry>,
    syncTelemetry: Map<String, com.paneplay.playback.SyncTelemetry>,
    frameInspectionPair: FramePair?,
    onSaveObservation: () -> Unit,
    isVideoOverlayEnabled: Boolean,
    onVideoOverlayEnabledChange: (Boolean) -> Unit,
    performanceOverlayEnabled: Boolean,
    onPerformanceOverlayEnabledChange: (Boolean) -> Unit,
    /** 手势开关；不可给默认值：漏传会静默拿默认配置（漏传必须编译失败） */
    performanceStates: Map<String, com.paneplay.playback.PerformanceSessionState>,
    readyStates: Map<String, Boolean>,
    blockedStates: Map<String, String>,
    onRoleChange: (String, SourceRole) -> Unit,
    markers: List<com.paneplay.session.ObservationMarker>,
    onAddMarker: (String) -> Unit,
    /** 检查页在**冻结位置**建标记；位置由检查页回传（与工作区那条共用同一套标记存储与撤销逻辑） */
    onAddMarkerAtPosition: (Long) -> Unit,
    onDeleteMarker: (Int) -> Unit,
    /** 已进入行内撤销占位、尚未落地的标记（按实例身份匹配） */
    pendingMarkerDeletes: List<com.paneplay.session.ObservationMarker> = emptyList(),
    /** 行内占位条「撤销」：只恢复，不触发删除落地 */
    onUndoMarkerDelete: (com.paneplay.session.ObservationMarker) -> Unit = {},
    onUpdateMarkerNote: (Int, String) -> Unit,
    onSeekMarker: (Long) -> Unit,
    /** 手势开关；不可给默认值：漏传会静默拿默认配置（漏传必须编译失败）。视频表面仍在工作区里 */
    gestureSettings: com.paneplay.playback.GestureSettings,
    onGestureSettingsChange: (com.paneplay.playback.GestureSettings) -> Unit,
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
    val destination: AppDestination,
    val predictiveBackProgress: androidx.compose.runtime.State<Float> = androidx.compose.runtime.mutableStateOf(0f),
    val predictiveFling: androidx.compose.runtime.State<Float> = androidx.compose.runtime.mutableStateOf(0f),
    val predictiveFlipOn: Boolean = false,
    val predictiveClosing: AppDestination = AppDestination.COMPARE,
    val entryProgress: androidx.compose.runtime.State<Float> = androidx.compose.runtime.mutableStateOf(0f),
    val entryActive: Boolean = false,
    val onNavigate: (AppDestination) -> Unit,
    val controlDrawerOpen: Boolean,
    val sessionName: String = "",
    val onControlDrawerOpenChange: (Boolean) -> Unit,
    val videos: List<CompareVideo>,
    val onMoveVideo: (fromSlot: Int, toSlot: Int) -> Unit = { _, _ -> },
    val onRenameVideo: (videoId: String, name: String) -> Unit = { _, _ -> },
    val orderListVideos: List<CompareVideo> = videos,
    val canAddVideo: Boolean = false,
    val canHideVideo: Boolean = false,
    val canDeleteVideo: Boolean = false,
    val onToggleHidden: (videoId: String) -> Unit = {},
    val onDeleteVideo: (videoId: String) -> Unit = {},
    val pendingVideoDeletes: Set<String> = emptySet(),
    val onUndoVideoDelete: (videoId: String) -> Unit = {},
    val onAddVideos: () -> Unit = {},
    val anySourcePlaying: Boolean,
    val allEnded: Boolean,
    val toolbarConfig: ToolbarConfig,
    val toolbarGlassMode: ToolbarGlassMode,
    val panelGlassMode: PanelGlassMode?,
    val sliderGlassMode: SliderGlassMode,
    val isSeeking: Boolean,
    val isMuted: Boolean,
    val stepMs: Long,
    val stepMode: StepMode,
    val stepFrames: Int,
    val referenceFrameRate: Float?,
    val onStepModeChange: (StepMode) -> Unit,
    val playbackSpeed: Float,
    val onPlaybackSpeedChange: (Float) -> Unit,
    val holdSpeed: Float,
    val onHoldSpeedChange: (Float) -> Unit,
    val onToggleScreenOrientation: () -> Unit = {},
    val screenOrientation: Int = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
    val onScreenOrientationChange: (Int) -> Unit = {},
    val onReplaceSource: (String) -> Unit,
    val resizeMode: Int,
    val onResizeModeChange: (Int) -> Unit = {},
    val onReloadSource: (String) -> Unit = {},
    val controls: PerVideoControls,
    val onReturnHome: () -> Unit,
    val inspectionMode: InspectionMode,
    val onInspectionModeChange: (InspectionMode) -> Unit,
    val pairOrientation: PairOrientation,
    val onPairOrientationChange: (PairOrientation) -> Unit,
    val allSourcesAsync: Boolean,
    val onScopeChange: (Boolean) -> Unit,
    val onSyncRestore: () -> Unit,
    val blinkIntervalMs: Long,
    val onBlinkIntervalChange: (Long) -> Unit,
    val displayMode: ComparisonDisplayMode,
    val onDisplayModeChange: (ComparisonDisplayMode) -> Unit,
    val overlayOpacity: Long,
    val onOverlayOpacityChange: (Long) -> Unit,
    val onPlayPause: () -> Unit,
    val autoReplay: Boolean = false,
    val onAutoReplayChange: (Boolean) -> Unit = {},
    val loopDraftStartMs: Long,
    val panelMessage: String?,
    val panelMessageAction: String?,
    val panelMessageSection: PanelMessageSection? = null,
    val onPanelMessageAction: () -> Unit,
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
    val onReferenceSourceChange: (String) -> Unit,
    val offsetsMs: Map<String, Long>,
    val onOffsetChange: (String, Long) -> Unit,
    val onStepChange: (Long) -> Unit,
    val onStepFramesChange: (Int) -> Unit = {},
    val onMuteChange: (Boolean) -> Unit,
    val audioVolumePercent: Long,
    val onAudioVolumeChange: (Long) -> Unit,
    val activeOperationMessage: String?,
    val inspectionPositionMs: Long,
    val statusMessage: String?,
    val onDismissStatus: () -> Unit,
    val resumeUndoSeconds: Int = 0,
    val onResumeUndo: () -> Unit = {},
    val onDismissResumeUndo: () -> Unit = {},
    val isFrameOperationRunning: Boolean,
    val analysisTargetSource: String?,
    val onAnalysisTargetChange: (String) -> Unit,
    val playbackTelemetry: Map<String, com.paneplay.playback.PlaybackTelemetry>,
    val syncTelemetry: Map<String, com.paneplay.playback.SyncTelemetry>,
    val frameInspectionPair: FramePair?,
    val onSaveObservation: () -> Unit,
    val isVideoOverlayEnabled: Boolean,
    val onVideoOverlayEnabledChange: (Boolean) -> Unit,
    val performanceOverlayEnabled: Boolean,
    val onPerformanceOverlayEnabledChange: (Boolean) -> Unit,
    val performanceStates: Map<String, com.paneplay.playback.PerformanceSessionState>,
    val readyStates: Map<String, Boolean>,
    val blockedStates: Map<String, String>,
    val onRoleChange: (String, SourceRole) -> Unit,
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
    val predictiveBackEnabled: Boolean,
    val onOpenSettings: () -> Unit,
    val settingsOpen: Boolean,
)

@androidx.compose.runtime.Composable
fun CompareScreen(args: CompareScreenArgs) {
    CompareScreen(
        destination = args.destination,
        predictiveBackProgress = args.predictiveBackProgress,
        predictiveFling = args.predictiveFling,
        predictiveFlipOn = args.predictiveFlipOn,
        predictiveClosing = args.predictiveClosing,
        entryProgress = args.entryProgress,
        entryActive = args.entryActive,
        onNavigate = args.onNavigate,
        controlDrawerOpen = args.controlDrawerOpen,
        sessionName = args.sessionName,
        onControlDrawerOpenChange = args.onControlDrawerOpenChange,
        videos = args.videos,
        onMoveVideo = args.onMoveVideo,
        onRenameVideo = args.onRenameVideo,
        orderListVideos = args.orderListVideos,
        canAddVideo = args.canAddVideo,
        canHideVideo = args.canHideVideo,
        canDeleteVideo = args.canDeleteVideo,
        onToggleHidden = args.onToggleHidden,
        onDeleteVideo = args.onDeleteVideo,
        pendingVideoDeletes = args.pendingVideoDeletes,
        onUndoVideoDelete = args.onUndoVideoDelete,
        onAddVideos = args.onAddVideos,
        anySourcePlaying = args.anySourcePlaying,
        allEnded = args.allEnded,
        toolbarConfig = args.toolbarConfig,
        toolbarGlassMode = args.toolbarGlassMode,
        panelGlassMode = args.panelGlassMode,
        sliderGlassMode = args.sliderGlassMode,
        isSeeking = args.isSeeking,
        isMuted = args.isMuted,
        stepMs = args.stepMs,
        stepMode = args.stepMode,
        stepFrames = args.stepFrames,
        referenceFrameRate = args.referenceFrameRate,
        onStepModeChange = args.onStepModeChange,
        playbackSpeed = args.playbackSpeed,
        onPlaybackSpeedChange = args.onPlaybackSpeedChange,
        holdSpeed = args.holdSpeed,
        onHoldSpeedChange = args.onHoldSpeedChange,
        onToggleScreenOrientation = args.onToggleScreenOrientation,
        screenOrientation = args.screenOrientation,
        onScreenOrientationChange = args.onScreenOrientationChange,
        onReplaceSource = args.onReplaceSource,
        resizeMode = args.resizeMode,
        onResizeModeChange = args.onResizeModeChange,
        onReloadSource = args.onReloadSource,
        controls = args.controls,
        onReturnHome = args.onReturnHome,
        inspectionMode = args.inspectionMode,
        onInspectionModeChange = args.onInspectionModeChange,
        pairOrientation = args.pairOrientation,
        onPairOrientationChange = args.onPairOrientationChange,
        allSourcesAsync = args.allSourcesAsync,
        onScopeChange = args.onScopeChange,
        onSyncRestore = args.onSyncRestore,
        blinkIntervalMs = args.blinkIntervalMs,
        onBlinkIntervalChange = args.onBlinkIntervalChange,
        displayMode = args.displayMode,
        onDisplayModeChange = args.onDisplayModeChange,
        overlayOpacity = args.overlayOpacity,
        onOverlayOpacityChange = args.onOverlayOpacityChange,
        onPlayPause = args.onPlayPause,
        autoReplay = args.autoReplay,
        onAutoReplayChange = args.onAutoReplayChange,
        loopDraftStartMs = args.loopDraftStartMs,
        panelMessage = args.panelMessage,
        panelMessageAction = args.panelMessageAction,
        panelMessageSection = args.panelMessageSection,
        onPanelMessageAction = args.onPanelMessageAction,
        loopDraftEndMs = args.loopDraftEndMs,
        loopRanges = args.loopRanges,
        activeLoopIndex = args.activeLoopIndex,
        onStartLoopRecording = args.onStartLoopRecording,
        loopRecordPhase = args.loopRecordPhase,
        onLoopRecordStart = args.onLoopRecordStart,
        onLoopRecordEnd = args.onLoopRecordEnd,
        onLoopRecordCommit = args.onLoopRecordCommit,
        onToggleLoop = args.onToggleLoop,
        onDeleteLoop = args.onDeleteLoop,
        onClearLoop = args.onClearLoop,
        pendingLoopDeletes = args.pendingLoopDeletes,
        onUndoLoopDelete = args.onUndoLoopDelete,
        pendingLoopClearCount = args.pendingLoopClearCount,
        onUndoLoopClear = args.onUndoLoopClear,
        onUpdateLoop = args.onUpdateLoop,
        onReferenceSourceChange = args.onReferenceSourceChange,
        offsetsMs = args.offsetsMs,
        onOffsetChange = args.onOffsetChange,
        onStepChange = args.onStepChange,
        onStepFramesChange = args.onStepFramesChange,
        onMuteChange = args.onMuteChange,
        audioVolumePercent = args.audioVolumePercent,
        onAudioVolumeChange = args.onAudioVolumeChange,
        activeOperationMessage = args.activeOperationMessage,
        inspectionPositionMs = args.inspectionPositionMs,
        statusMessage = args.statusMessage,
        onDismissStatus = args.onDismissStatus,
        resumeUndoSeconds = args.resumeUndoSeconds,
        onResumeUndo = args.onResumeUndo,
        onDismissResumeUndo = args.onDismissResumeUndo,
        isFrameOperationRunning = args.isFrameOperationRunning,
        analysisTargetSource = args.analysisTargetSource,
        onAnalysisTargetChange = args.onAnalysisTargetChange,
        playbackTelemetry = args.playbackTelemetry,
        syncTelemetry = args.syncTelemetry,
        frameInspectionPair = args.frameInspectionPair,
        onSaveObservation = args.onSaveObservation,
        isVideoOverlayEnabled = args.isVideoOverlayEnabled,
        onVideoOverlayEnabledChange = args.onVideoOverlayEnabledChange,
        performanceOverlayEnabled = args.performanceOverlayEnabled,
        onPerformanceOverlayEnabledChange = args.onPerformanceOverlayEnabledChange,
        performanceStates = args.performanceStates,
        readyStates = args.readyStates,
        blockedStates = args.blockedStates,
        onRoleChange = args.onRoleChange,
        markers = args.markers,
        onAddMarker = args.onAddMarker,
        onAddMarkerAtPosition = args.onAddMarkerAtPosition,
        onDeleteMarker = args.onDeleteMarker,
        pendingMarkerDeletes = args.pendingMarkerDeletes,
        onUndoMarkerDelete = args.onUndoMarkerDelete,
        onUpdateMarkerNote = args.onUpdateMarkerNote,
        onSeekMarker = args.onSeekMarker,
        gestureSettings = args.gestureSettings,
        onGestureSettingsChange = args.onGestureSettingsChange,
        predictiveBackEnabled = args.predictiveBackEnabled,
        onOpenSettings = args.onOpenSettings,
        settingsOpen = args.settingsOpen,
    )
}
