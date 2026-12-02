package com.paneplay.feature.compare

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.paneplay.analysis.FramePair
import com.paneplay.analysis.SeekPreviewFrames
import com.paneplay.analysis.referenceDisplayAspect
import com.paneplay.analysis.targetDisplayAspect
import com.paneplay.diagnostics.RecompositionProbe
import com.paneplay.diagnostics.RuntimeLog
import com.paneplay.media.VideoMetadata
import com.paneplay.media.VideoMetadataLabel
import com.paneplay.navigation.AppDestination
import com.paneplay.navigation.PredictiveBackMotion
import com.paneplay.playback.BufferingIndicatorPolicy
import com.paneplay.playback.GestureZone
import com.paneplay.playback.GestureZonePolicy
import com.paneplay.playback.SourceRole
import com.paneplay.playback.StepMode
import com.paneplay.playback.VideoDynamicRange
import com.paneplay.ui.AppDropdownMenu
import com.paneplay.ui.gesture.VideoZoomPolicy
import com.paneplay.ui.glass.PanelGlassMode
import com.paneplay.ui.glass.SliderGlassMode
import com.paneplay.ui.glass.ToolbarGlassMode
import com.paneplay.ui.glass.paneGlassRecorder
import com.paneplay.ui.theme.MediaTokens
import com.paneplay.ui.theme.Spacing
import com.paneplay.ui.theme.TopLevelSnackbarHost
import com.paneplay.ui.theme.needsUndoTipHost
import com.paneplay.ui.theme.rememberReducedMotion
import com.paneplay.ui.theme.rememberUndoTipVisible
import com.paneplay.ui.theme.scrollFadeMask
import com.paneplay.ui.theme.showReplacing
import com.paneplay.ui.theme.undoTipEnter
import com.paneplay.ui.theme.undoTipExit
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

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
private fun CompareVideo.identityNumber(): Int =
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

/**
 * `onGloballyPositioned` 给的 `boundsInWindow()` 是浮点 `androidx.compose.ui.geometry.Rect`，
 * 而 `PopupPositionProvider.calculatePosition` 要 `IntRect`：换算只做一次、只在这里做。
 */
private fun androidx.compose.ui.geometry.Rect.toIntRect(): IntRect =
    IntRect(left.roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt())

/** 工具栏里那两条滑块弹层（音量 / 亮度）。承载点见 [ToolbarSliderPopoverOverlay]。 */
internal enum class ToolbarSliderPopover { VOLUME, BRIGHTNESS }

internal class ToolbarPopoverPositionProvider(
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
    val capsuleShape = MaterialTheme.shapes.large
    Box {
        if (!glassMode.isGlass || glassBackdrop == null) {
            Surface(
                modifier = modifier,
                shape = capsuleShape,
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
                    shape = capsuleShape,
                    surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            ) {
                content()
            }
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
     * 全部活动路已播完（`activePlayers` 全 `STATE_ENDED`，与 `togglePlayback`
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
    /**
     * 当前打开的工具栏滑块弹层（音量 / 亮度）。**开合状态由页面层托管**：
     * 这两条已从 `Popup` 改成页内浮层（玻璃必须在同窗口内采样视频区录制层），
     * 承载点在 `CompareScreen`，见 [ToolbarSliderPopoverOverlay]。
     */
    openSliderPopover: ToolbarSliderPopover?,
    /**
     * 点音量/亮度键：上报「点了哪一个 + 该键在窗口中的矩形 + 工具条是否竖排」。
     * 位置只能由被点的键自己量（`onGloballyPositioned`）——页面层拿不到按钮坐标；
     * 竖排与否决定弹层往**左**弹还是往**上**弹（同一个位置提供器）。
     */
    onSliderPopoverToggle: (ToolbarSliderPopover, IntRect, Boolean) -> Unit,
    /**
     * 区间录制相位。非 [LoopRecordingPhase.IDLE] 时**中间滑动区被 A/X/B 三键接管**，
     * 原本的 `toolbarConfig.scrolling` 整组让位。
     *
     * 为什么是「接管」而不是「往滚动区塞三项」：三键要居中、要彼此等距、要能整组进出，
     * 而滚动区是用户可配置且可横向滚动的（占位长度不定、初始还停在用户上次的位置）。
     * 塞进去会得到一个可能被滚出屏幕、且顺序会被用户在「编辑工具栏」里改掉的确认键。
     */
    loopRecordPhase: LoopRecordingPhase,
    loopDraftStartMs: Long,
    loopDraftEndMs: Long,
    /** A：把当前位置设为区间起点 */
    onLoopRecordStart: () -> Unit,
    /** B：把当前位置设为区间终点 */
    onLoopRecordEnd: () -> Unit,
    /** X：`canCommit` 真则加入列表并立即循环，假则丢弃（分叉在 MainActivity） */
    onLoopRecordCommit: () -> Unit,
) {
    // 音量/亮度弹层的开合与定位都不在这里了：状态提升到页面层、位置改成页内浮层
    // （谁打开的、按键在窗口里的矩形，都由下面两个按钮自己上报）
    val volumeAnchor = remember { mutableStateOf(IntRect.Zero) }
    val brightnessAnchor = remember { mutableStateOf(IntRect.Zero) }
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
        Box(
            // 位置由被点的键自己量：页内浮层要靠它算「弹层落在按钮正上方」
            Modifier.onGloballyPositioned { volumeAnchor.value = it.boundsInWindow().toIntRect() },
        ) {
            IconButton(onClick = {
                onSliderPopoverToggle(ToolbarSliderPopover.VOLUME, volumeAnchor.value, vertical)
            }) {
                Icon(
                    if (isMuted || audioVolumePercent == 0L) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    "音量",
                    modifier = Modifier.size(20.dp),
                )
            }
            // 弹层本体已移到页面层（页内浮层）：Popup 是独立窗口，玻璃在那里采不到视频区录制层
        }
    }

    val midBrightness: @Composable () -> Unit = {
        Box(
            Modifier.onGloballyPositioned { brightnessAnchor.value = it.boundsInWindow().toIntRect() },
        ) {
            IconButton(onClick = {
                onSliderPopoverToggle(ToolbarSliderPopover.BRIGHTNESS, brightnessAnchor.value, vertical)
            }) {
                Icon(Icons.Default.BrightnessMedium, "屏幕亮度", modifier = Modifier.size(20.dp))
            }
            // 弹层本体已移到页面层（同音量键的说明）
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
            Icon(Icons.Default.Visibility, "像素检视", modifier = Modifier.size(20.dp))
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

    // ── 区间录制三键（A / X / B）─────────────────────────────────────────────
    // 只在录制态接管中间滑动区。字母用 titleSmall（14sp/Medium，Type.kt 把「行内强调」
    // 这个角色给了它）——禁止硬编码 sp，也禁止在页面里写 fontWeight。
    //
    // 这里有两个布尔量，**分工不能合并**（合并会让离场动画晚 260ms 才开始）：
    //   `recording`  = isInteractive → 三键的**可见性**。点 X 当帧即为 false，
    //                  所以点下去立刻开始滑出。若改用它判结构，退出动画会被 state 清空打断。
    //   `recordSession` = isSessionActive → 三键是否**留在组合里**（结构分支）。
    //                  它在离场期仍为 true，正是为了让上一条的退出动画播得完。
    val recording = LoopRecordingPolicy.isInteractive(loopRecordPhase)
    val recordSession = LoopRecordingPolicy.isSessionActive(loopRecordPhase)
    val recordCanCommit = LoopRecordingPolicy.canCommit(loopDraftStartMs, loopDraftEndMs)
    val reducedMotionForRecord = rememberReducedMotion()

    // A（起点）：已打 → 容器色底点亮。底色用 primaryContainer 而非 primary，
    // 与左固定「播放全部」键同一理由：胶囊底是 surfaceContainerHigh，实心 primary
    // 在这条淡底上是唯一高饱和块，会抢画面。
    val recordA: @Composable () -> Unit = {
        val marked = loopDraftStartMs >= 0L
        val litContainer = MaterialTheme.colorScheme.primaryContainer
        // 未点亮：一层**浅色底片**（`surfaceContainerHighest`），而不是全透明。
        // 依据是本项目既有惯例（`ui/theme/ChoicePill.kt`）："纯透明的话在浅色卡面上只剩文字，
        // 成排看像散落的文字而不是一组选项"。三键是一组选择控件，同理。
        // 附带好处：底色从"可见的浅色"过渡到"点亮色"，两端都是**不透明**色，
        // 彻底绕开了「从透明黑出发经过灰」那类问题（见 `RecordKeyColorSpec` 注释）。
        val dimContainer = MaterialTheme.colorScheme.surfaceContainerHighest
        val container by animateColorAsState(
            targetValue = if (marked) litContainer else dimContainer,
            animationSpec = recordKeyColorSpec(), label = "recordAContainer",
        )
        // **内容色（字母）恒不透明**：只有底色该在点亮/熄灭间过渡。
        // 曾经把熄灭态的字母也写成 `copy(alpha = 0f)`，结果未点亮的 A/X 字母全透明、
        // 在界面上彻底消失；而 B 因为 `enabled = false` 走了 Compose 默认禁用色
        // （实心灰底 + 灰字）反而最显眼。真机反馈「刚录制只显示 b」「选中 a 只显示 a」
        // 正是这一对现象——**不是布局错位，是把"内容"和"底色"一起淡掉了**。
        val contentColor by animateColorAsState(
            targetValue = if (marked) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            animationSpec = recordKeyColorSpec(), label = "recordAContent",
        )
        FilledTonalIconButton(
            onClick = onLoopRecordStart,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = container,
                contentColor = contentColor,
            ),
        ) {
            Text(
                "A",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { contentDescription = "把当前位置设为区间起点" },
            )
        }
    }

    // B（终点）：起点未打时禁用——`.enabled` 表达而不是隐藏，隐藏会让 A/X 位次横移
    val recordB: @Composable () -> Unit = {
        val canMarkEnd = LoopRecordingPolicy.canMarkEnd(loopDraftStartMs)
        val marked = loopDraftEndMs > loopDraftStartMs && loopDraftEndMs > 0L
        val litContainer = MaterialTheme.colorScheme.primaryContainer
        val dimContainer = MaterialTheme.colorScheme.surfaceContainerHighest
        // 禁用态**不做额外淡化**，与另外两键的未点亮态长得一样。
        //
        // 两次都错在"要让用户看出 B 不能点"这个念头上：
        //  ① 用 Compose 默认禁用色 → 画成一颗**实心灰圆**，比点亮的键还抢眼，
        //     真机截图里三键只看得见它（用户反馈「刚录制只显示 b」）；
        //  ② 改用 `DisabledAlpha = 0.38f` 淡化 → 字母变成极淡的灰，看着像"B 没了"。
        //
        // 症结在于我把 B 的禁用当成了独立的视觉状态。但它**不是**：B 的可用性完全由 A
        // 决定，而 A 打上之后 B 立刻点亮——这是一个 0.3 秒内就会消失的中间态。
        // 为它设计一套专属外观（更灰/更淡）得不偿失，反而破坏"三键是一组"的读法。
        // 正确做法是让它与 A/X 的未点亮态**完全一致**（同样的浅底片 + 同样的字色），
        // 「还不能点」由 `.enabled = false` 的不可点击行为本身表达。
        //
        // 注：`DisabledAlpha` 是给"整块区域明显不可用"的场景（如设置页整段置灰），
        // 不适用于"同组控件里暂时不可点的一个"。
        val targetContainer = if (marked) litContainer else dimContainer
        val targetContent = if (marked) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
        val container by animateColorAsState(
            targetValue = targetContainer,
            animationSpec = recordKeyColorSpec(), label = "recordBContainer",
        )
        val contentColor by animateColorAsState(
            targetValue = targetContent,
            animationSpec = recordKeyColorSpec(), label = "recordBContent",
        )
        FilledTonalIconButton(
            onClick = onLoopRecordEnd,
            enabled = canMarkEnd,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = container,
                contentColor = contentColor,
                // **必须显式把禁用槽指向同一组动画值**：否则 Compose 在 `enabled = false` 时
                // 会套用默认的 `disabledContainerColor`（实心 surfaceVariant 灰圆）盖掉上面的
                // 动画值——那正是真机截图里"三键只看得见一颗灰 B"的成因。
                disabledContainerColor = container,
                disabledContentColor = contentColor,
            ),
        ) {
            Text(
                "B",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { contentDescription = "把当前位置设为区间终点" },
            )
        }
    }

    // X（确认 / 取消）：内容随 canCommit 在两颗图标间过渡。
    // 这是用户点名要求的动画——B 确认后打勾要"变"过去，不能是硬切。
    val recordX: @Composable () -> Unit = {
        val litContainer = MaterialTheme.colorScheme.primaryContainer
        val dimContainer = MaterialTheme.colorScheme.surfaceContainerHighest
        val container by animateColorAsState(
            // 同 A/B：未点亮用可见的浅色底片，两端都不透明（理由见 A 的注释）
            targetValue = if (recordCanCommit) litContainer else dimContainer,
            animationSpec = recordKeyColorSpec(), label = "recordXContainer",
        )
        // 同 A：内容色恒不透明。X 尤其要紧——它承载打勾/叉两枚图标，
        // 一旦淡成全透明，用户就完全看不出"能否确认"这一关键状态。
        val contentColor by animateColorAsState(
            targetValue = if (recordCanCommit) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            animationSpec = recordKeyColorSpec(), label = "recordXContent",
        )
        FilledTonalIconButton(
            onClick = onLoopRecordCommit,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = container,
                contentColor = contentColor,
            ),
        ) {
            AnimatedContent(
                targetState = recordCanCommit,
                transitionSpec = {
                    // 这里是**官方默认 spec 的形状**，并且是刻意的，不是随手抄的：
                    //
                    //   fadeIn(tween(220, delayMillis = 90)) + scaleIn(initialScale = 0.92f, 同 delay)
                    //     togetherWith fadeOut(tween(90))
                    //
                    // 核心在那两个数字：**退出 90ms，进场延后 90ms**。也就是「旧的先**全部**淡出，
                    // 新的才开始淡入」——两枚图标**不重叠**。
                    //
                    // 之前写成 `togetherWith` 两边都 150ms 同时跑，两枚图标在中间帧各占一半透明度
                    // 叠在一起，观感就是"糊了一下"。M3 官方对这一点有明确禁令
                    // (m3.material.io/styles/motion/transitions/applying-transitions)：
                    //   "Fully fade out content before fading new content in. This avoids the
                    //    overlap of partially transparent elements resulting in distracting and
                    //    messy frames."
                    // 这正是用户说的"过渡还是没处理好"。
                    //
                    // initialScale 用官方默认的 0.92（不是我之前写的 0.55）：0.55 的缩放幅度太大，
                    // 在 20dp 的小图标上读起来是"弹进来"，而图标切换需要的是**几乎察觉不到的**
                    // 体积暗示。幅度越大越像故障。
                    //
                    // 仍不用 `rotateIn`/`rotateOut`：本仓 Compose 版本里它们不存在
                    // （`scaleIn`/`scaleOut` 在 EnterExitTransitionKt，rotate 系列已移除，写了编译失败）。
                    //
                    // 延迟只在「变成打勾」这一向上叠加（用户要求"打勾比 B 的背景晚一点"）；
                    // 取消方向（打勾→叉）不再加，那是用户主动要走。
                    val checkmarkDelay = if (recordCanCommit) RECORD_KEY_CHECKMARK_DELAY_MS else 0
                    if (reducedMotionForRecord) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (
                            fadeIn(tween(220, delayMillis = 90 + checkmarkDelay)) +
                                scaleIn(
                                    initialScale = 0.92f,
                                    animationSpec = tween(220, delayMillis = 90 + checkmarkDelay),
                                )
                        ) togetherWith fadeOut(tween(90))
                    }
                },
                label = "loopRecordCommitIcon",
            ) { commit ->
                Icon(
                    if (commit) Icons.Default.Check else Icons.Default.Close,
                    if (commit) "确认区间并开始循环" else "取消录制",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }

    // 三键逐个错位入场：形成 A → X → B 的阅读顺序。
    // 可见性用 `recording`（点 X 当帧即 false）→ 离场立刻开始，不必等草稿清空。
    // 入场错位、离场同时走（离场逐枚延迟会让最后一枚拖在整组之后，像"漏收一个"）。
    @Composable
    fun recordKeySlot(index: Int, key: @Composable () -> Unit) {
        AnimatedVisibility(
            visible = recording,
            enter = if (reducedMotionForRecord) {
                EnterTransition.None
            } else {
                slideInVertically(tween(200, delayMillis = index * 45)) { it / 3 } +
                    fadeIn(tween(200, delayMillis = index * 45))
            },
            exit = if (reducedMotionForRecord) {
                ExitTransition.None
            } else {
                slideOutVertically(tween(LoopRecordingPolicy.EXIT_MS.toInt())) { it / 3 } +
                    fadeOut(tween(LoopRecordingPolicy.EXIT_MS.toInt()))
            },
        ) {
            key()
        }
    }

    /** 三键整组：居中排布，竖屏为横排、横屏为竖排（沿用原滑动区两端形态）。 */
    val recordKeys: @Composable (Boolean) -> Unit = { isVertical ->
        if (isVertical) {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                recordKeySlot(0) { recordA() }
                recordKeySlot(1) { recordX() }
                recordKeySlot(2) { recordB() }
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                recordKeySlot(0) { recordA() }
                recordKeySlot(1) { recordX() }
                recordKeySlot(2) { recordB() }
            }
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
            // 录制态：滑动区整组让位给 A/X/B（不挂滚动——三键固定三条，没有可滚内容，
            // 挂着反而让渐隐掩码在 canScrollForward 抖动时闪一下）
            if (recordSession) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    recordKeys(true)
                }
            } else {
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
            // 录制态：中间区整组让位给 A/X/B（见横屏同款注释）
            if (recordSession) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    recordKeys(false)
                }
            } else {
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
            }
            toolbarConfig.pinnedRight?.let { renderItem(it) }
        }
    }
}

/** 横滑 seek 的换算基准：滑满屏幕宽度 = 这个时长。 */
private const val SWIPE_SEEK_FULL_WIDTH_MS = 120_000L

/**
 * 录制三键 A/B/X 颜色过渡：**M3 官方 motion token 的弹簧参数**（不是自造的 `tween(毫秒)`）。
 *
 * 为什么改用官方弹簧（自造 ms 踩过的坑，详见 `design-log`）：
 *  ① 颜色过渡从 `Color.Transparent` 出发会经过**灰色**——`Transparent` 是全透明的**黑**，
 *     而 Compose 的 `lerp` 逐通道插值，于是浅紫底的按钮会先灰一下再变紫（实测浅底上
 *     呈 (190,189,191)→(172,169,176)）。用户说的"突兀"就是这一下。
 *  ② 手写 ms + easing 无法表达 M3「颜色**不允许** overshoot、位移/缩放**允许**」这层区分。
 *
 * **不能直接用 `MaterialTheme.motionScheme` 或 `MotionSchemeKeyTokens.value()`**：
 * 本项目解析到的 material3（1.4.0）里 `motionScheme` 访问器与 `MotionSchemeKeyTokens`
 * 都标着 `internal`，业务代码取不到（写了直接编译失败，实测）。
 * 因此这里引用**官方 token 的数值**并注明出处，等上游转公开后可直接换成 API 调用。
 *
 * 取值来源 `androidx.compose.material3.tokens.ExpressiveMotionTokens`（反编译核对）：
 *   FastEffects   = damping 1.0 / stiffness 3800   ← 本处使用
 *   FastSpatial   = damping 0.6 / stiffness 800
 *   DefaultEffects= damping 1.0 / stiffness 1600
 *
 * `dampingRatio = 1.0` 是**关键**：它是临界阻尼 = 完全不 overshoot，正对官方
 * 「Effects 类 token 用于颜色与透明度，不应该有任何 overshoot」这条要求
 * （[motion 总览](https://m3.material.io/styles/motion/overview/how-it-works)）。
 * stiffness 3800 是官方给「小元件（按钮/开关）颜色变化」的 fast 档速度。
 */
private val RecordKeyColorSpec: FiniteAnimationSpec<Color> =
    spring(dampingRatio = 1f, stiffness = 3800f)

@Composable
private fun recordKeyColorSpec(): FiniteAnimationSpec<Color> = RecordKeyColorSpec

/**
 * 打勾图标相对 B 底色亮起再**额外**等多久（毫秒）。
 *
 * B 是触发者、打勾是结果。用户口述（2026-09-27）「打勾应该需要比 B 的背景晚一点出现吧」。
 *
 * 这个 60ms 只负责"读出先后"，**不负责整体时长**——时长由官方
 * `MotionScheme.fastEffectsSpec()` 的弹簧决定。之所以在弹簧之外还要加一层固定延迟：
 * 弹簧是"同时起、各自到"，两件事都从同一刻开始动，光靠终点差异读不出因果。
 *
 * 60ms 的量级：低于约 50ms 人眼分辨不出先后，超过约 120ms 会被读成"点了没反应"。
 */
private const val RECORD_KEY_CHECKMARK_DELAY_MS = 60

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
    markers: List<com.paneplay.session.ObservationMarker>,
    /** 拖动中的位置回传给控制条时间文本；null=未拖动 */
    onDisplayPositionChange: (Long?) -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
    onSeekStart: () -> Unit,
    onSeekEnd: () -> Unit,
    onSeekCancel: () -> Unit,
    loopStartMs: Long,
    loopEndMs: Long,
    /**
     * 录制中正在打点的草稿区间（A 已打则非 -1）。
     *
     * 与上面已激活的 [loopStartMs]/[loopEndMs] 分开传，而不是调用方二选一合并：
     * 两者可以**同时存在**——用户在录一个新区间时，上一条循环可能还在跑。
     * 合并成一个入参就表达不了"旧的也在、新的在录"这一态。
     */
    draftStartMs: Long,
    draftEndMs: Long,
    /** 录制进行中（含离场）：决定草稿区间是否参与绘制。 */
    recording: Boolean,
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
        // ── 录制中的草稿区间（本次新增的反馈）────────────────────────────────
        // 用户口述（2026-09-27）：「a-b 的选中的时间没有看到是选中哪哪一段，没有反馈」。
        // 根因是打点过程中**时间轴上什么都没有**：原先只有「按 X 确认后」的已激活区间才会
        // 画在这里（上面那一块），而草稿 A/B 从来没进过这条进度条。
        //
        // 与已激活态的区别用**视觉层次**表达，不是靠文字说明：
        //   已激活：alpha 0.15 的整段高亮 + 两端实心竖线（"正在循环这一段"）
        //   录制中：alpha 0.28 的高亮（更实，因为它是当前操作对象）+ 两端竖线
        //           A 已打但 B 未打时，高亮只到"当前播放位置"（跟着画面长），表达"还在录"
        // 两者叠加时录制态画在上面，用户看到的是"我正在划的这段"压过"上次那条"。
        if (recording && durationMs > 0L && draftStartMs >= 0L) {
            // B 未打 → tail 取当前播放位置（区间还在长，"我录到哪了"）
            // B 已打 → tail 取 draftEndMs（区间已定）
            // 比例钳制与零宽保护统一走 draftBand，不在绘制代码里再写一份
            val tailMs = if (draftEndMs > draftStartMs) draftEndMs else positionMs
            val draft = LoopRecordingPolicy.draftBand(draftStartMs, tailMs, durationMs)
            if (draft != null) {
                Box(
                    Modifier.fillMaxHeight()
                        .align(Alignment.CenterStart)
                        .offset(x = maxWidth * draft.start)
                        .width(maxWidth * (draft.endInclusive - draft.start))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                )
                // A 点：加粗竖线（起点是确定的；终点还没定时只画起点，不画一个会乱跑的假终点）
                Box(
                    Modifier.size(3.dp, 14.dp).align(Alignment.CenterStart)
                        .offset(x = maxWidth * draft.start - 1.5.dp)
                        .background(MaterialTheme.colorScheme.primary),
                )
                if (draftEndMs > draftStartMs) {
                    Box(
                        Modifier.size(3.dp, 14.dp).align(Alignment.CenterStart)
                            .offset(x = maxWidth * draft.endInclusive - 1.5.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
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

/**
 * 单路内嵌音量条（长按静音键弹出）：逐路与「裁剪/整帧」共用同一份。
 * 点击该格任意处或音量条自身收起；左侧图标本身可切静音（原先点它只是关掉音量条，观感是"点了没用"）。
 */
@Composable
internal fun BoxScope.PaneVolumePopover(
    video: CompareVideo,
    controls: PerVideoControls,
    bottomOffset: androidx.compose.ui.unit.Dp = 72.dp,
    /** 滑块条观感档（音量/亮度共用一份设置）。**不给默认值**：漏传会静默回落默认档，与用户选择无法区分 */
    glassMode: SliderGlassMode,
    /**
     * 本格的采样源（格内小录制层）。null = 这一格没挂录制层（默认档，或不支持采样的表面）。
     * **不能传页面级那个 backdrop**：本浮层在录制容器内部，采样外层＝采到自己上一帧（拖影）。
     */
    glassBackdrop: LayerBackdrop?,
) {
    // 全格透明点击层：本格任意位置点击即收起（不依赖点击穿透）
    Box(
        Modifier.matchParentSize().pointerInput(video.id) {
            detectTapGestures { controls.onSourceVolumeOpenChange(null) }
        },
    )
    SliderGlassShell(
        glassMode = glassMode,
        backdrop = glassBackdrop,
        surfaceColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 8.dp).offset(y = -bottomOffset)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                controls.onSourceVolumeOpenChange(null)
            },
    ) {
        val muted = controls.isSourceMuted(video.id)
        PopoverSliderBar(
            icon = {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).clickable(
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

/**
 * 拖动进度条的预览帧浮层：逐路与「裁剪/整帧」共用同一份。
 * 帧未提取完成前不渲染占位框；尺寸按拖动起始冻结，屏顶放不下时等比缩小。
 *
 * @param trackBounds 进度条在窗口中的矩形（调用方用 onTrackBounds 记录）
 * @param paneOrigin  该格/该路在窗口中的原点（Popup 偏移要按原点换算）
 */
@Composable
internal fun PaneSeekPreviewPopup(
    video: CompareVideo,
    controls: PerVideoControls,
    trackBounds: androidx.compose.ui.geometry.Rect?,
    paneOrigin: Offset,
) {
    if (controls.sourceSeekPreviewFor != video.id) return
    val previewFrame = controls.sourceSeekPreview?.frames?.firstOrNull() ?: return
    val tr = trackBounds ?: return
    val density = LocalDensity.current
    val cfg = LocalConfiguration.current
    val geo = remember(controls.sourceSeekPreviewFor, video.id, cfg) {
        val gapPx = with(density) { 10.dp.toPx() }
        val availAbove = (tr.top - gapPx).coerceAtLeast(0f)
        val fitWdp = availAbove / density.density * (200f / 112f)
        val pw = minOf(340f, fitWdp).toInt().dp.coerceIn(120.dp, 340.dp)
        val sw = with(density) { cfg.screenWidthDp.dp.toPx() }
        val pxW = with(density) { pw.toPx() }
        val pxH = pxW * 112f / 200f
        val winX = (sw / 2f - pxW / 2f).coerceIn(0f, (sw - pxW).coerceAtLeast(0f))
        val winY = (tr.top - pxH - gapPx).coerceAtLeast(0f)
        Triple(pw, (winX - paneOrigin.x).toInt(), (winY - paneOrigin.y).toInt())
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
    val markers: List<com.paneplay.session.ObservationMarker>,
    val loopStartMs: Long,
    val loopEndMs: Long,
    /**
     * 区间录制相位 + **未 gate 的草稿**（卡片顶部 A→当前进度带用）。
     *
     * 走 `controls` 透传链路而不是另开页面级参数，理由同上面的 `autoReplay`：
     * 本项目为「透传漏传」付过六轮代价，链越长越危险，能搭既有链路就不另铺一条。
     *
     * 与传给 `ControlDrawerPanel` 的那份**取值不同**是有意的：面板只认真正录制中的
     * 草稿（离场期传 -1，避免闪一下残影），而进度带必须在离场期继续读到真实几何值才谈得上
     * 淡出——传 -1 会让它先塌成零宽再消失。
     */
    val loopRecordPhase: LoopRecordingPhase,
    val loopDraftStartMs: Long,
    val loopDraftEndMs: Long,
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
            loopRecordPhase = LoopRecordingPhase.IDLE,
            loopDraftStartMs = -1L,
            loopDraftEndMs = -1L,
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
/**
 * 逐格底部控制条：倍速 | 进度条 | 时间 | 静音 |（可选）「更多」⋮。
 *
 * 逐路路径（[VideoPane]）与「裁剪/整帧」路径（`CroppedVideoPane`）共用这一份实现，
 * 避免同一条控制条两处各写一遍。裁剪/整帧按用户 2026-10-04 口径传 [showMoreMenu] = false：
 * 去掉 ⋮ 后，「回到同步 / 独立播放 / 添加标记 / 重新加载 / 全屏播放」五个入口在该档不再出现。
 *
 * @param showMoreMenu 是否渲染 ⋮「更多」；裁剪/整帧档传 false（用户拍板：去 ⋮）
 * @param speedMenuOpen 倍速菜单开合；[VideoPane] 按 Esc 时要能一并收起，故状态留在调用方
 * @param moreMenuOpen 「更多」菜单开合；同上
 * @param onTrackBounds 进度条在窗口中的位置（手势层的 seek 预览浮层按它定位）
 * @param onFullscreen 「更多 → 全屏播放」；全屏态由调用方持有
 */
/**
 * 逐格中央控制键：两侧进退 + 中央大播放键（重播/暂停/播放三态）。
 *
 * 逐路路径（[VideoPane]）与「裁剪/整帧」路径（`CroppedVideoPane`）共用这一份实现。
 *
 * @param showSurfaceControls 控制层是否可见（由调用方按自己的显隐规则给：逐路是 controlsVisible、
 *   裁剪/整帧是「点选该格」）
 * @param onStepTick 步进发生（调用方据此续期自动隐藏计时）
 * @param onPressActiveChange 长按进行中（变速期间不得自动隐藏）
 * @param onFlash 一次性提示（如「◂◂ 0.5 秒」）
 * @param fullscreen 全屏态不画中央键（逐路全屏走的是独立 Dialog）
 * @param onRequestControlsVisible 步进时把控制层续显（自动隐藏计时重新起算）
 */
/**
 * 单指拖动手势：竖滑 = 音量（右半）/亮度（左半），横滑 = 进退（抬手才提交 seek）。
 *
 * 逐路路径（[VideoPane]）与「裁剪/整帧」路径（`CroppedVideoPane`）共用这一份实现。
 * 手势内部状态（起始点、轴向锁、累计比例、起始音量/亮度、寻道累计）就地持有；
 * 跨块共享的（多指态、提示生命周期、控件快照）由调用方透传。
 *
 * 缩放态或三个拖动类手势全关时**不挂检测器**：`detectDragGestures` 一旦运行就会消费单指拖动，
 * 与内部判据无关（真机报障「只能从屏幕边缘滑动」的根因），故两条守卫都写在这里。
 * `controls` 每拍重建，不能当 `pointerInput` 的 key（拖动中会重启手势），故函数内重新
 * `rememberUpdatedState`：闭包必须读**最新**的值型字段，否则亮度会「摆动后弹回」。
 */
@Composable
internal fun paneDragGestures(
    video: CompareVideo,
    controls: PerVideoControls,
    gestures: com.paneplay.playback.GestureSettings,
    zoomed: Boolean,
    multiTouchActive: Boolean,
    flashLifetime: GestureFlashLifetime,
    onFlashTick: () -> Unit,
    onFlashDuringGesture: (String) -> Unit,
): Modifier {
    val latestControls by rememberUpdatedState(controls)
    // 手势状态：单指拖动要分「竖滑（音量/亮度）」与「横滑（seek）」，靠首个有效位移
    // 锁定轴向（touchSlop 级），锁定后本次手势不再改判——否则斜着滑会两条路都触发。
    var dragStartPos by remember(video.id) { mutableStateOf<Offset?>(null) }
    // 平台触摸抖动阈值（AOSP TOUCH_SLOP = 8dp；3x 屏约 24px）。不在 pointerInput 闭包里
    // 读 LocalViewConfiguration（那里不是 @Composable 上下文）。
    val axisLockSlopPx = androidx.compose.ui.platform.LocalViewConfiguration.current.touchSlop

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
    return Modifier.pointerInput(video.id, gestures, zoomed) {
        // 缩放态**不挂拖动检测器**：放大后单指位移必须全部归平移
        // （2026-10-02 拍板「触发双指缩放后禁用其他手势」）；要调音量/亮度/进度先双击复位。
        // 判据必须进 key：`pointerInput` 的 lambda 只在挂载时跑一次，
        // 只有 key 变了才会真正装上/卸下检测器。
        if (zoomed) {
            return@pointerInput
        }
        // 三个拖动类手势（音量/亮度/进退）全关时**不挂拖动检测器**：
        // `detectDragGestures` 一旦运行就会消费单指拖动，与内部
        // `seekEnabled/volumeEnabled/brightnessEnabled` 判据无关。检查页正是三者全关
        // （只留捏合/双击复位），于是它把整页滚动吃掉 —— 真机报障「只能从屏幕边缘滑动」。
        if (!gestures.seekEnabled && !gestures.volumeEnabled && !gestures.brightnessEnabled) {
            return@pointerInput
        }
        // 竖滑=音量（右半）/亮度（左半），横滑=seek。竖滑必须限定纵向为主轴，
        // 否则与横滑抢手势（两者都是单指拖动）。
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
                flashLifetime.endGesture()
                onFlashTick()
                dragStartPos = null
                dragVerticalAxis = null
                gestureSeekAccumMs = 0L
                gestureAccumFraction = 0f
            },
            onDragCancel = {
                flashLifetime.endGesture()
                onFlashTick()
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
                        onFlashDuringGesture(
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
                            onFlashDuringGesture("音量 $next%")
                        }
                    } else {
                        if (gestures.brightnessEnabled) {
                            val next = (gestureStartBrightness + gestureAccumFraction)
                                .coerceIn(0.01f, 1f)
                            latestControls.onBrightnessChange(next)
                            onFlashDuringGesture("亮度 ${(next * 100).roundToInt()}%")
                        }
                    }
                }
            },
        )
    }
}

@Composable
internal fun PaneCenterControls(
    video: CompareVideo,
    controls: PerVideoControls,
    latestControls: PerVideoControls,
    showSurfaceControls: Boolean,
    reducedMotion: Boolean,
    hideControlsImmediately: Boolean,
    // 手机档只留播放键：去掉两侧进退（用户拍板）
    playOnly: Boolean = false,
    /** 播放键尺寸：按格高自适应（竖屏切片格矮，固定 50dp 会显得过大） */
    keySize: androidx.compose.ui.unit.Dp = 50.dp,
    fullscreen: Boolean = false,
    modifier: Modifier = Modifier,
    onStepTick: () -> Unit = {},
    onPressActiveChange: (Boolean) -> Unit = {},
    onFlash: (String) -> Unit = {},
    onRequestControlsVisible: () -> Unit = {},
) {
    // 播放态**不是** Compose 可观察状态：宿主给的是 `coordinator.isSourcePlaying(id)` 这类查询，
    // 宿主不重组时图标会一直停在旧值（真机复测：工具条已是暂停、格内仍是「播放」）→ 本组件自己轮询。
    var playingNow by remember(video.id) { mutableStateOf(controls.isSourcePlaying(video.id)) }
    var endedNow by remember(video.id) { mutableStateOf(controls.isEnded(video.id)) }
    LaunchedEffect(video.id) {
        while (true) {
            playingNow = controls.isSourcePlaying(video.id)
            endedNow = controls.isEnded(video.id)
            kotlinx.coroutines.delay(400L)
        }
    }
// 中央大播放键 + 两侧进退（Box+clickable 突破 IconButton 48dp 最小触控，中央大、两侧明显小）
    if (!fullscreen) {
        Box(
            modifier,
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = showSurfaceControls,
                enter = if (reducedMotion) androidx.compose.animation.EnterTransition.None else fadeIn(tween(400)),
                exit = if (reducedMotion || hideControlsImmediately) androidx.compose.animation.ExitTransition.None else fadeOut(tween(400)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!playOnly) {
                        RepeatStepButton(
                            icon = Icons.Default.FastRewind,
                            contentDescription = "后退",
                            onStep = {
                                onRequestControlsVisible()
                                onStepTick()
                                controls.onStep(video.id, -1L)
                                // 与手势同款反馈：点按步进也浮出「−10 秒」提示，
                                // 否则按键点击与双击/横滑是两套观感（用户要求统一）
                                val label = latestControls.stepFeedbackLabel()
                                if (label.isNotEmpty()) onFlash("◂◂ $label")
                            },
                            onPressStart = { onPressActiveChange(true) },
                            onPressEnd = { onPressActiveChange(false) },
                        )
                        Spacer(Modifier.width(16.dp))
                    }
                    Box(
                        Modifier.size(keySize).background(Color.Black.copy(alpha = 0.28f), androidx.compose.foundation.shape.CircleShape)
                            // 无涟漪：圆形按钮上的默认方形涟漪与这一层的观感不符（同静音键）
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { controls.onToggleSourcePlay(video.id) },
                        contentAlignment = Alignment.Center,
                    ) {
                        val icon = when {
                            endedNow -> Icons.Default.Replay
                            playingNow -> Icons.Default.Pause
                            else -> Icons.Default.PlayArrow
                        }
                        // 读屏随状态：播完读「重播」、在播读「暂停」、否则读「播放」。
                        // 原先恒读「播放/暂停」，播完那一刻读屏说的动作与实际相反。
                        Icon(
                            icon,
                            when {
                                endedNow -> "重播"
                                playingNow -> "暂停"
                                else -> "播放"
                            },
                            tint = Color.White,
                            modifier = Modifier.size(keySize * 0.52f),
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    if (!playOnly) {
                        RepeatStepButton(
                            icon = Icons.Default.FastForward,
                            contentDescription = "前进",
                            onStep = {
                                onRequestControlsVisible()
                                onStepTick()
                                controls.onStep(video.id, 1L)
                                val label = latestControls.stepFeedbackLabel()
                                if (label.isNotEmpty()) onFlash("$label ▸▸")
                            },
                            onPressStart = { onPressActiveChange(true) },
                            onPressEnd = { onPressActiveChange(false) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PaneControlBar(
    video: CompareVideo,
    controls: PerVideoControls,
    modifier: Modifier = Modifier,
    showMoreMenu: Boolean = true,
    // 手机档只留进度条（用户拍板：手机上切片/横屏整帧只显示进度条和播放键）
    progressOnly: Boolean = false,
    // 格高不足时压缩控制条（短格不溢出边界，用户 2026-10-04 第 4 步）
    compressed: Boolean = false,
    speedMenuOpen: Boolean = false,
    onSpeedMenuOpenChange: (Boolean) -> Unit = {},
    moreMenuOpen: Boolean = false,
    onMoreMenuOpenChange: (Boolean) -> Unit = {},
    onTrackBounds: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    onReloadSource: (String) -> Unit = {},
    onFullscreen: () -> Unit = {},
    onStepTick: () -> Unit = {},
    onPressActiveChange: (Boolean) -> Unit = {},
    onFlash: (String) -> Unit = {},
) {
    var dragTimeMs by remember(video.id) { mutableStateOf<Long?>(null) }
    // 传输键必须自己跟上播放态：宿主给的是 coordinator 查询、不是 Compose 状态（与中央键同一处理）
    var playingNow by remember(video.id) { mutableStateOf(controls.isSourcePlaying(video.id)) }
    var endedNow by remember(video.id) { mutableStateOf(controls.isEnded(video.id)) }
    LaunchedEffect(video.id) {
        while (true) {
            playingNow = controls.isSourcePlaying(video.id)
            endedNow = controls.isEnded(video.id)
            kotlinx.coroutines.delay(400L)
        }
    }
    Column(
        modifier.fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.32f to Color.Black.copy(alpha = 0.26f),
                    1f to Color.Black.copy(alpha = 0.40f),
                )
            )
            .padding(horizontal = 4.dp, vertical = 2.dp)
            // 用户要求：轨道与上行按键**整体下移** 6dp（上一版我错把轨道单独上移，方向反了）
            .offset(y = 6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (progressOnly) {
                Text(
                    formatTime(dragTimeMs ?: controls.sourcePositionMs(video.id)),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    formatDuration(controls.sourceDurationMs(video.id)),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                )
            } else {
                // 等权三格：左时间（1f）· 中传输键 · 右三枚（1f，末端对齐）。
                // 两侧等权 ⇒ 中间自然落在真正的中线上，且三格互不重叠（覆盖层的做法会在窄宽度下叠字）。
                Box(Modifier.weight(1f)) {
                    Text(
                        "${formatTime(dragTimeMs ?: controls.sourcePositionMs(video.id))} / ${formatDuration(controls.sourceDurationMs(video.id))}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                    )
                }
                RepeatStepButton(
                    icon = Icons.Default.FastRewind,
                    contentDescription = "后退",
                    onStep = {
                        onStepTick()
                        controls.onStep(video.id, -1L)
                        val label = controls.stepFeedbackLabel()
                        if (label.isNotEmpty()) onFlash("◂◂ $label")
                    },
                    onPressStart = { onPressActiveChange(true) },
                    onPressEnd = { onPressActiveChange(false) },
                )
                Box(
                    Modifier.size(34.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { controls.onToggleSourcePlay(video.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        when {
                            endedNow -> Icons.Default.Replay
                            playingNow -> Icons.Default.Pause
                            else -> Icons.Default.PlayArrow
                        },
                        when {
                            endedNow -> "重播"
                            playingNow -> "暂停"
                            else -> "播放"
                        },
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                RepeatStepButton(
                    icon = Icons.Default.FastForward,
                    contentDescription = "前进",
                    onStep = {
                        onStepTick()
                        controls.onStep(video.id, 1L)
                        val label = controls.stepFeedbackLabel()
                        if (label.isNotEmpty()) onFlash("$label ▸▸")
                    },
                    onPressStart = { onPressActiveChange(true) },
                    onPressEnd = { onPressActiveChange(false) },
                )
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            Box(
                                Modifier.size(32.dp).clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { onSpeedMenuOpenChange(true); controls.onSourceVolumeOpenChange(null) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${formatSpeed(controls.sourceSpeed(video.id))}", color = Color.White.copy(alpha = 0.92f), style = MaterialTheme.typography.labelSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace))
                            }
                            AppDropdownMenu(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                expanded = speedMenuOpen, onDismissRequest = { onSpeedMenuOpenChange(false) }
                            ) {
                                listOf(0.5f, 1f, 1.5f, 2f).forEach { s ->
                                    DropdownMenuItem(text = { Text(formatSpeed(s)) }, onClick = { onSpeedMenuOpenChange(false); controls.onSourceSpeedChange(video.id, s) })
                                }
                            }
                        }
                        Box(
                            Modifier.size(32.dp)
                                .combinedClickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { controls.onToggleMute(video.id) },
                                    onLongClick = {
                                        controls.onSourceVolumeOpenChange(video.id)
                                        onMoreMenuOpenChange(false)
                                        onSpeedMenuOpenChange(false)
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (controls.isSourceMuted(video.id)) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                if (controls.isSourceMuted(video.id)) "取消静音" else "静音",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        if (showMoreMenu) {
                            Box {
                                Box(
                                    Modifier.size(32.dp).clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { onMoreMenuOpenChange(true); controls.onSourceVolumeOpenChange(null) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Default.MoreVert, "更多", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                                AppDropdownMenu(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    expanded = moreMenuOpen, onDismissRequest = { onMoreMenuOpenChange(false) }
                                ) {
                                    if (controls.isSourceDetached(video.id)) {
                                        DropdownMenuItem(text = { Text("回到同步") }, onClick = { onMoreMenuOpenChange(false); controls.onSourceReattach(video.id) })
                                    } else {
                                        DropdownMenuItem(text = { Text("独立播放") }, onClick = { onMoreMenuOpenChange(false); controls.onSourceDetach(video.id) })
                                    }
                                    DropdownMenuItem(text = { Text("添加标记") }, onClick = { onMoreMenuOpenChange(false); controls.onAddMarker() })
                                    DropdownMenuItem(text = { Text("重新加载") }, onClick = { onMoreMenuOpenChange(false); onReloadSource(video.id) })
                                    DropdownMenuItem(text = { Text("全屏播放") }, onClick = { onMoreMenuOpenChange(false); onFullscreen() })
                                }
                            }
                        }
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().height(if (compressed) 22.dp else 32.dp)
                // 用户要求：上行按键不动，**轨道再上移 2dp**
                .offset(y = (-2).dp)
                .onGloballyPositioned { onTrackBounds(timedCoords { it.boundsInWindow() }) },
        ) {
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
                controls.loopDraftStartMs,
                controls.loopDraftEndMs,
                LoopRecordingPolicy.isSessionActive(controls.loopRecordPhase),
                Modifier.fillMaxSize(),
            )
        }
    }
}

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
    gestures: com.paneplay.playback.GestureSettings,
    isVideoOverlayEnabled: Boolean,
    errorMessage: String? = null,
    performanceOverlayEnabled: Boolean = false,
    performanceState: com.paneplay.playback.PerformanceSessionState? = null,
    isReady: Boolean = false,
    blockedMessage: String? = null,
    telemetry: com.paneplay.playback.PlaybackTelemetry = com.paneplay.playback.PlaybackTelemetry(),
    syncTelemetry: com.paneplay.playback.SyncTelemetry = com.paneplay.playback.SyncTelemetry(),
    forceTextureView: Boolean = false,
    isInspectionTarget: Boolean = false,
    /** 检查页瞬态表面：拆除时把 player 归还给工作区（防落地闪） */
    transientSurface: Boolean = false,
    inspectionMode: InspectionMode? = null,
    /** 检查页 pair：非空时在冻结目标 tile 上按 [inspectionMode] 渲染对比层（五种方式共用） */
    inspectionPair: com.paneplay.analysis.FramePair? = null,
    /** 检查页并排对比是否上下排列：帧盒高度按两行算（见 `pairLayerHeight`/`PairStackGap`） */
    pairStacked: Boolean = false,
    inspectionOverlayOpacity: Long,
    inspectionBlinkIntervalMs: Long,
    stretch: Boolean = false,
    resizeMode: Int,
    onResizeModeChange: (Int) -> Unit = {},
    onReloadSource: (String) -> Unit = {},
) {
    com.paneplay.diagnostics.RecompositionProbe.hit("pane")
    var zoomScale by remember(video.id) { mutableStateOf(1f) }

    /**
     * 手势闭包必须读**最新**的 `controls`。
     *
     * 闭包挂在下述 `pointerInput` 里，而那些块的 key 只有 `video.id/gestures`——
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
    // 多指监视：捏合与单指拖动是两条独立手势通道，两个手指落下时
    // 单指拖动仍会继续跟踪第一根手指——两指张开/并拢天然带横向分量，就被判成「滑动进退」。
    // 调研里 Accepted 的解法是按 pointer 数量分流（SO 79795135）：两指及以上时单指分支放弃。
    // 捏合本身已改为自建手势（`VideoZoomPolicy.shouldConsumeGesture` 决定谁消费位移，见下方 pointerInput），
    // 不再用 `Modifier.transformable`：它在整页滚动容器里会被滚动抢走。
    var multiTouchActive by remember(video.id) { mutableStateOf(false) }

    /**
     * 本格的采样源：**只录这一格的视频画面**，供本格音量条做玻璃。
     *
     * 不能复用页面级 `toolbarGlassBackdrop`：本格音量条在页面录制容器**内部**，
     * 采样外层那个 layer 会采到它自己上一帧的画面（自反馈拖影）。
     * 挂载见下面的 `paneGlassRecorder` 门：只有（本格音量条打开 + 档位要玻璃）时才付录制开销。
     */
    val paneGlassBackdrop = rememberLayerBackdrop()
    val paneSliderGlassMode = LocalSliderGlassMode.current
    // 竖滑/双击的瞬时提示（音量百分比、亮度百分比、进退秒数）
    /** 视频区长按（变速快进）进行中：抬手时用它触发 hold-end */
    var gestureHoldActive by remember { mutableStateOf(false) }

    /**
     * 提示生命周期由 [GestureFlashLifetime] 管：**手势中常显、松手后延时收**。
     *
     * 不能用「每帧重开计时」近似——手指按住不动就不再刷新，计时反而先到
     * （真机报障：上滑亮度持续久一点，提示先被收了）。
     */
    // 时间源经 CompositionLocal 注入：生产是真实时钟，门里换成虚拟时钟以验证延时收起
    val gestureFlashClock = LocalGestureFlashClock.current
    val flashLifetime = remember { GestureFlashLifetime(clock = gestureFlashClock) }

    /** 每次内容变化递增，驱动重组与计时 effect */
    var gestureFlashTick by remember { mutableIntStateOf(0) }

    /** 手势进行中的提示（音量/亮度/横滑）：跟着手势走，抬手才起收尾计时 */
    val flashDuringGesture: (String) -> Unit = { text ->
        flashLifetime.showDuringGesture(text)
        gestureFlashTick++
    }

    /** 一次性提示（双击进退）：立刻起短计时 */
    val flashOnce: (String) -> Unit = { text ->
        flashLifetime.showOnce(text)
        gestureFlashTick++
    }
    // 计时只认 deadline：手势进行中 deadline 为 null（不回收、无限等），
    // 抬手/双击时才设置截止时间。因此「手指按住不动」不会让提示先消失。
    // 提示的配套回收机制：与裁剪/整帧共用同一份实现（只搬 UI 不搬它 → 提示永不消失）
    GestureFlashRecycler(flashLifetime, gestureFlashTick) { gestureFlashTick++ }
    var zoomOffset by remember(video.id) { mutableStateOf(Offset.Zero) }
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
    val showSurfaceControls = controls.enabled &&
        (
            controlsVisible ||
                tileFocused ||
                tileHovered ||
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
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            // 检查目标不再画外框（2026-10-02 用户拍板④：不要外框），桌面/工作区都不再出现琥珀描边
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
                // 帧盒高度按**对比层真实几何**算，不再恒按 16:9：并排两帧时按各帧**内容**画幅算
                // （宽高比不同的那一帧在共同画布上留了黑边，并排显示时黑边已裁掉），其余方式两帧
                // 叠在同一张共同画布上，按画布比例算。pair 未就绪时退回原行为。
                val pair = inspectionPair
                val pairCanvasAspect = pair?.reference?.let { it.width.toFloat() / it.height.coerceAtLeast(1) }
                val frameHeight = when {
                    pair == null || pairCanvasAspect == null || pairCanvasAspect <= 0f ->
                        if (stretch) maxHeight else maxWidth * 0.5625f
                    inspectionMode == null -> maxWidth / pairCanvasAspect
                    else -> pairLayerHeight(
                        width = maxWidth,
                        mode = inspectionMode,
                        stacked = pairStacked,
                        referenceAspect = pair.referenceDisplayAspect(),
                        targetAspect = pair.targetDisplayAspect(),
                        canvasAspect = pairCanvasAspect,
                    )
                }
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
                            if (gestures.pinchZoomEnabled) {
                                // 不用 Modifier.transformable：本页在整页 verticalScroll 里，两者会互相抢
                                // （官方 transformable 文档自己写明「canPan = { scale != 1f } 才能在可滚动容器里
                                // 正常工作」，且 1.4 起有过 transform 与 scroll 互吃的已知问题）。自建手势：
                                // **两指在手才 consume**（捏合与平移都归两指），单指一律不 consume——
                                // 真机报障「只能从屏幕边缘滑动」就是旧判据在放大后仍让单指平移造成的。
                                Modifier.pointerInput(video.id) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        do {
                                            val event = awaitPointerEvent()
                                            val pressed = event.changes.count { it.pressed }
                                            if (VideoZoomPolicy.shouldConsumeGesture(pressed, zoomScale)) {
                                                val zoomChange = event.calculateZoom()
                                                val panChange = event.calculatePan()
                                                if (zoomChange != 1f) {
                                                    zoomScale = VideoZoomPolicy.clampScale(zoomScale * zoomChange)
                                                    // 缩放改变可平移余量：立即收紧（捏小后旧偏移可能已超界）
                                                    zoomOffset = VideoZoomPolicy.clampOffset(
                                                        zoomOffset,
                                                        boxWidth = size.width.toFloat(),
                                                        boxHeight = size.height.toFloat(),
                                                        scale = zoomScale,
                                                    )
                                                }
                                                if (zoomScale > 1f) {
                                                    // 平移限位：内容必须始终盖住帧盒（用户 2026-10-02 拍板：
                                                    // 之前能把画面整幅拖出框外）。余量 = (scale−1)×边长/2。
                                                    zoomOffset = VideoZoomPolicy.clampOffset(
                                                        zoomOffset + panChange,
                                                        boxWidth = size.width.toFloat(),
                                                        boxHeight = size.height.toFloat(),
                                                        scale = zoomScale,
                                                    )
                                                } else {
                                                    zoomOffset = Offset.Zero
                                                }
                                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                            }
                                        } while (event.changes.any { it.pressed })
                                    }
                                }
                            } else {
                                Modifier
                            },
                        )
                        .pointerInput(video.id, gestures) {
                            detectTapGestures(
                                onTap = {
                                    if (latestControls.sourceVolumeOpenFor != null) {
                                        latestControls.onSourceVolumeOpenChange(null)
                                    } else {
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
                                    //
                                    // 缩放态禁用长按（2026-10-02 拍板「触发双指缩放后禁用其他手势」）：
                                    // 放大后位移全部归平移，要变速先双击复位。
                                    if (VideoZoomPolicy.isZoomed(zoomScale, zoomOffset)) {
                                        return@detectTapGestures
                                    }
                                    if (!latestControls.isSourcePlaying(video.id)) {
                                        return@detectTapGestures
                                    }
                                    latestControls.onHoldStart(video.id)
                                    holdActive = true
                                    gestureHoldActive = true
                                    flashLifetime.endGesture()
                                    gestureFlashTick++
                                },
                                onDoubleTap = { offset ->
                                    // 缩放态：双击＝**清除缩放**（回 1.0x 并居中），所有页面通用。
                                    // 早期这一支只在像素检视页由设置开关打开，播放页双击被
                                    // 进退/播放占用 ⇒ 放大后没有一键复位的路（2026-10-02 拍板统一）。
                                    if (VideoZoomPolicy.isZoomed(zoomScale, zoomOffset)) {
                                        zoomScale = 1f
                                        zoomOffset = Offset.Zero
                                        return@detectTapGestures
                                    }
                                    // 未缩放时：双击语义照主流播放器的分区做法（左 1/3 退、右 1/3 进、中 1/3 播放暂停），
                                    // 由设置页手势分组控制。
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
                        .pointerInput(video.id, gestureHoldActive) {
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
                        .then(
                            paneDragGestures(
                                video = video,
                                controls = controls,
                                gestures = gestures,
                                zoomed = VideoZoomPolicy.isZoomed(zoomScale, zoomOffset),
                                multiTouchActive = multiTouchActive,
                                flashLifetime = flashLifetime,
                                onFlashTick = { gestureFlashTick++ },
                                onFlashDuringGesture = { flashDuringGesture(it) },
                            ),
                        ),
                ) {
                    // 格内小录制层：**只录视频画面本身**（本格音量条的采样源）。
                    // 单独包一层 Box 而不是挂在整格上：音量条自己就在这一格内部，
                    // 挂整格＝把音量条也录进去 ⇒ 采样到自己上一帧（拖影）。
                    // 已知道的边界：冻结帧对比层（检查页，见下方 `inspectionPair` 分支）不在本子树内，
                    // 该状态下音量条退化成半透明表面色（不崩、不拖影）。
                    Box(
                        Modifier.fillMaxSize().paneGlassRecorder(
                            enabled = sourceVolOpen && paneSliderGlassMode.isGlass,
                            backdrop = paneGlassBackdrop,
                        ),
                    ) {
                        // 冻结帧对比层就绪后不再画活视频表面：两者画幅不同（例如 16:9 参考 vs 9:16 目标），
                        // 冻结帧没盖到的地方会露出活画面，看着像「目标路重复出现在另一格里」
                        // （2026-10-02 真机报障）。抽取中（pair 为空）仍显示活画面作为过渡。
                        if (!fullscreen && !(isInspectionTarget && inspectionPair != null)) {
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
                    } // 格内小录制层结束（音量条必须在这一层之外，见上面的说明）
                    if (!isInspectionTarget && showSurfaceControls) {
                        IconButton(
                            onClick = { onReplaceSource(video.id) },
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(44.dp),
                        ) {
                            Box(
                                Modifier.size(40.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Default.FolderOpen, "更换该路视频", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    // 非手机档的画面中央键已按「变体 4」移到控制条上（播放/后退/前进），此处不再渲染，避免两份入口。
                    // 内嵌单路音量横条（基准 source-volume-inline：控制条上方浅色横条）
                    if (sourceVolOpen) {
                        // 配套浮层与逐路共用（抽共用组件 → 配套机制一并迁移）
                        PaneVolumePopover(
                            video = video,
                            controls = controls,
                            glassMode = paneSliderGlassMode,
                            glassBackdrop = paneGlassBackdrop,
                        )
                    }
                    Box(
                        Modifier.align(Alignment.BottomCenter).pointerInput(video.id) {
                            detectTapGestures {
                                if (controls.sourceVolumeOpenFor != null) {
                                    controls.onSourceVolumeOpenChange(null)
                                } else {
                                    hideControlsImmediately = controlsVisible
                                    controlsVisible = !controlsVisible
                                }
                            }
                        }
                    ) {
                        Crossfade(
                            targetState = showSurfaceControls,
                            animationSpec = if (reducedMotion || hideControlsImmediately) snap() else tween(400),
                        ) { vis ->
                            if (vis) {
                                // 底部控制条：速度 | 进度条 | 时间 | 静音 | 更多
                                PaneControlBar(
                                    video = video,
                                    controls = controls,
                                    modifier = Modifier.fillMaxWidth(),
                                    // 逐路/同屏＝全功能档，保留 ⋮「更多」
                                    showMoreMenu = true,
                                    onStepTick = { stepTick++ },
                                    onPressActiveChange = { pressingActive = it },
                                    onFlash = { flashOnce(it) },
                                    speedMenuOpen = speedMenuOpen,
                                    onSpeedMenuOpenChange = { speedMenuOpen = it },
                                    moreMenuOpen = moreMenuOpen,
                                    onMoreMenuOpenChange = { moreMenuOpen = it },
                                    onTrackBounds = { trackBounds = it },
                                    onReloadSource = onReloadSource,
                                    onFullscreen = { fullscreen = true },
                                )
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
                    // 安全网：无论宿主是否透传，交互/显隐一律按「标识开或独立标记在」判定
                    val overlayActive = badgeShown ||
                        VideoOverlayPolicy.shouldShowDetachedBadge(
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
                    // `overlayAlpha` 的判据是「视频标识开或该路是独立路」，加在 Column 上会把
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
                        PaneGestureHint(text, Modifier.align(Alignment.Center))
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
                    // 检查页帧对比层：五种方式（含并排=参考帧/目标帧双帧并排）都渲染 pair。
                    // 「正在提取 / 提取失败」两态不在这里画：它是**画面区**的状态行，由检查页统一
                    // 渲染（`InspectionPage` 的 `InspectionFrameStatusLine`）——写在这里会与
                    // 「提取失败」永久停在「正在提取…」那一态同源（pair 恒为 null 时无法区分两态）。
                    if (isInspectionTarget && inspectionPair != null && inspectionMode != null) {
                        FrameInspectionImage(
                            reference = inspectionPair.reference,
                            target = inspectionPair.target,
                            // 内容画幅（留边已扣）：并排必须按它摆，否则 16:9 参考帧上下各一条黑边
                            referenceAspect = inspectionPair.referenceDisplayAspect(),
                            targetAspect = inspectionPair.targetDisplayAspect(),
                            mode = inspectionMode,
                            overlayOpacity = inspectionOverlayOpacity,
                            stacked = pairStacked,
                            // 缩放/平移图层必须挂**冻结帧对比层**：视频表面被这一层整块盖住，
                            // 挂在它上面时捏合缩的是看不见的那层（2026-10-01 报障根因）。
                            // identity 时不挂图层——与 VideoPreview 同一份性能契约。
                            modifier = Modifier.fillMaxSize().then(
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
                            blinkIntervalMs = inspectionBlinkIntervalMs,
                        )
                    }
                    // 单路 seek 预览：锚在帧 Box（TopStart + 相对 offset）。帧 Box 尺寸/位置拖动期间不变，
                    // 右侧时间文本宽度变化不再带动弹窗左右抖动；屏顶放不下时等比缩小；
                    // 帧未提取完成前不渲染占位框（用户拍板：不要先占位），缓存命中秒出、未命中提取完再出
                    PaneSeekPreviewPopup(
                        video, controls, trackBounds,
                        Offset(paneOrigin.x.toFloat(), paneOrigin.y.toFloat()),
                    )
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
    /**
     * 切片/整帧路径的单行形态：**只报分辨率**、不补水平内缩与行宽（由外层单行 Row 统一给），
     * 纵向收到 6dp。用户拍板「标识只保留分辨率、漂移」——编码/帧率/码率/动态范围在这一档不显示。
     */
    compact: Boolean = false,
) {
    var showRoleDialog by remember(video.id) { mutableStateOf(false) }
    val allDetails = if (compact) {
        video.metadata?.let { "${it.width}×${it.height}" }
            ?: video.player.videoSize.let { if (it.width > 0 && it.height > 0) "${it.width}×${it.height}" else null }
            ?: ""
    } else {
        video.metadata?.let { m ->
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
    }
    val details = if (hideDetails) "" else allDetails
    // 徽标统一●；色系区分角色：参考青/超分橙/补帧粉/未分配灰（参考不再有文字，靠色系+固定位呈现）
    Row(
        // compact 档不自己补水平内缩、也不撑满行宽——单行排版由外层 Row 统一给（否则两条各补一次会错位）
        if (compact) {
            Modifier
        } else {
            Modifier.fillMaxWidth().padding(
                start = OverlayHorizontalInset,
                top = 6.dp,
                end = OverlayHorizontalInset,
                bottom = 10.dp,
            )
        },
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
    performance: com.paneplay.playback.PerformanceSessionState?,
    telemetry: com.paneplay.playback.PlaybackTelemetry,
    sync: com.paneplay.playback.SyncTelemetry,
    sourceFrameRate: Float?,
    isReady: Boolean,
    isPlaying: Boolean,
    /** 独立标记并入本行（「只开性能条」那一档；独立路且视频标识关时），落在**末位** */
    trailingDetached: Boolean = false,
    /**
     * 切片/整帧路径的单行形态：不撑满行宽、不补水平内缩（外层单行 Row 统一给），纵向收到 6dp。
     * 与 [driftOnly] 配套使用。
     */
    compact: Boolean = false,
    /** 只报漂移（切片/整帧的单行标识；用户拍板「只保留分辨率、漂移」，fps/掉帧在这一档不显示） */
    driftOnly: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val display = com.paneplay.playback.PerformanceDisplayPolicy.build(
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
        // compact 档（切片/整帧单行）不撑满行宽、不补水平内缩：由外层 Row 统一补一次，
        // 否则徽章与性能条各补一次、两条左缘会错开
        modifier = if (compact) {
            modifier
        } else {
            modifier.fillMaxWidth().padding(
                start = OverlayHorizontalInset,
                top = 5.dp,
                end = 8.dp,
                bottom = 5.dp,
            )
        },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // driftOnly 档只报漂移（用户拍板：切片/整帧的标识只保留「分辨率 · 漂移」）
        if (!driftOnly) {
            PerfCapsule("${display.actualFps} fps", animatedFpsColor)
            if (display.droppedFrames != "--") PerfCapsule("掉帧 ${display.droppedFrames}", Color.White)
        }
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
    cropRegion: com.paneplay.analysis.NormalizedRoi? = null,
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
                        forceTextureView -> com.paneplay.R.layout.view_player_texture
                        useSurfaceView -> com.paneplay.R.layout.view_player_surface
                        else -> com.paneplay.R.layout.view_player_texture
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
private fun applyCropMatrix(tv: android.view.TextureView, cr: com.paneplay.analysis.NormalizedRoi) {
    val w = tv.width
    val h = tv.height
    if (w <= 0 || h <= 0) return
    val m = android.graphics.Matrix()
    m.setValues(cropMatrixValues(cr, w, h))
    tv.setTransform(m)
}

/** 区域→视图映射矩阵：view = scale×buffer + translate；translate 单位像素 = -region起点×view尺寸/区域尺寸 */
internal fun cropMatrixValues(
    cr: com.paneplay.analysis.NormalizedRoi,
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

/**
 * 工具栏滑块弹层（音量 / 亮度）的**页内**承载。
 *
 * ## 为什么不再是 `Popup`
 * 玻璃要在**同一个窗口**内采样视频区录制层；`Popup` 在 Android 上走 `WindowManager` 独立窗口
 * （`AndroidPopup_androidKt` 引用 `WindowManager$LayoutParams` 已核实），采样不到下层视频
 * ⇒ 挂上去只剩半透明表面色 + 高光，与不挂玻璃几乎一样。故改成页内浮层。
 *
 * ## 与原来 Popup 的逐项等价性（改之前核对过）
 * - 位置：仍用 [ToolbarPopoverPositionProvider]，只是把窗口坐标换成本浮层的局部坐标
 *   （浮层自己 `boundsInWindow` 取原点，不假设它一定贴在窗口左上角）；
 * - 外点收起：Popup 靠 `PopupProperties(focusable = true)`，这里用全屏透明点击层；
 * - 返回键收起：这里用 [BackHandler]（`focusable` 的 Popup 同样吃返回键）；
 * - 进场动画：同一个 [PopoverEnterAnimation]。
 */
@Composable
internal fun ToolbarSliderPopoverOverlay(
    kind: ToolbarSliderPopover,
    anchorBounds: IntRect,
    vertical: Boolean,
    glassMode: SliderGlassMode,
    backdrop: LayerBackdrop,
    positionProvider: PopupPositionProvider,
    audioVolumePercent: Long,
    onAudioVolumeChange: (Long) -> Unit,
    isMuted: Boolean,
    onMuteChange: (Boolean) -> Unit,
    controls: PerVideoControls,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    var origin by remember { mutableStateOf(IntOffset.Zero) }
    BackHandler { onDismiss() }
    BoxWithConstraints(
        Modifier.fillMaxSize().onGloballyPositioned {
            val topLeft = it.boundsInWindow().topLeft
            origin = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt())
        },
    ) {
        // 外点收起层：铺满且**在内容之下**（先声明即在下层），等价于 Popup 的 focusable 外点收起
        Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { onDismiss() } })
        val barWidth = 320.dp.coerceAtMost(maxWidth - 16.dp)
        val contentSize = with(density) { IntSize(barWidth.roundToPx(), SliderShellHeight.roundToPx()) }
        val windowSize = with(density) { IntSize(maxWidth.roundToPx(), maxHeight.roundToPx()) }
        val position = positionProvider.calculatePosition(
            anchorBounds = anchorBounds,
            windowSize = windowSize,
            layoutDirection = layoutDirection,
            popupContentSize = contentSize,
        )
        Box(Modifier.offset { IntOffset(position.x - origin.x, position.y - origin.y) }.width(barWidth)) {
            PopoverEnterAnimation {
                SliderGlassShell(
                    glassMode = glassMode,
                    backdrop = backdrop,
                    surfaceColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    when (kind) {
                        ToolbarSliderPopover.VOLUME -> PopoverSliderBar(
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
                                        if (isMuted || audioVolumePercent == 0L) {
                                            Icons.AutoMirrored.Filled.VolumeOff
                                        } else {
                                            Icons.AutoMirrored.Filled.VolumeUp
                                        },
                                        if (isMuted || audioVolumePercent == 0L) "取消静音" else "静音",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            },
                            value = audioVolumePercent.toFloat().coerceIn(0f, 100f),
                            // 拖动滑杆就在改音量 = 用户想听到声音：顺带解除静音。
                            // 静音不再禁用滑杆（原 `enabled = !isMuted` 会让静音后整条滑杆不可交互，
                            // 而静音会经长按变速与会话存档持久化 → 用户被锁死在静音里）。
                            onValueChange = {
                                if (isMuted) onMuteChange(false)
                                onAudioVolumeChange(it.toLong())
                            },
                            valueRange = 0f..100f,
                            valueLabel = if (isMuted) "静音" else "$audioVolumePercent%",
                        )

                        ToolbarSliderPopover.BRIGHTNESS -> PopoverSliderBar(
                            icon = {
                                Icon(
                                    Icons.Default.BrightnessMedium,
                                    "屏幕亮度",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            },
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
        // 高度取常量 SliderShellHeight（不是字面量 40）：玻璃的折射带判据由它算出半高，
        // 两处必须同源，改高时门会自动跟着变（见 LiquidGlass.kt 的 GlassSpec 说明）
        modifier = modifier.padding(horizontal = 12.dp).height(SliderShellHeight),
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
    com.paneplay.diagnostics.RecompositionProbe
        .recordTime("coords", System.nanoTime() - startedAt)
    return result
}

/**
 * 「已恢复上次播放状态」撤销气泡（5 秒倒计时，独成一路、不挤 `statusMessage` 链）。
 *
 * 底部避让只能走 **Popup 自身的 offset**：写成内容 padding 会把底部胶囊那片也圈进窗口，
 * 提示在屏时工具条既不能滑也不能点（真机已复现）。
 *
 * 进出场与顶层 Snackbar 同源（从底升起 ↔ 反向落回，见 `ui/theme/Motion.kt`）：
 * `seconds` 归零即开始退场，宿主留到退场跑完才拆、退场帧沿用上一条非零读数；
 * **退场期不可点**——窗口已经关了，那一下再点「撤销」会平白 seek 回开头、
 * 点气泡本体也会白收一次。
 *
 * @param seconds 剩余秒数；`<= 0` 表示已收起（此时只画退场帧）
 * @param bottomOffset 底部避让（对比页传工具条胶囊脚位）
 * @param onUndo 点「撤销」：回到开头并暂停
 * @param onDismiss 点气泡本体：只收起提示，不撤销
 */
@Composable
internal fun ResumeUndoBubble(
    seconds: Int,
    bottomOffset: Dp,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberUndoTipVisible(seconds > 0)
    if (!state.needsUndoTipHost()) return
    val liftPx = with(LocalDensity.current) { bottomOffset.roundToPx() }
    val interactable = seconds > 0
    Popup(alignment = Alignment.BottomCenter, offset = IntOffset(0, -liftPx)) {
        AnimatedVisibility(
            visibleState = state,
            enter = undoTipEnter(),
            exit = undoTipExit(),
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.clickable(enabled = interactable) { onDismiss() },
            ) {
                Row(
                    Modifier.height(48.dp).padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "已恢复上次播放状态",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // 不再显示秒数读数、也不再用 M3 `TextButton`：TextButton 最小高 48dp 会把气泡顶到 56dp；
                    // 这里自绘可点文本（视觉只有文字，命中高度＝气泡的 48dp ≥44dp）。
                    Box(
                        Modifier.fillMaxHeight()
                            .clickable(enabled = interactable) { onUndo() }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "撤销",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 手势瞬时提示胶囊（音量/亮度百分比、横滑进退秒数）：滑到哪显示到哪，松手后按
 * [GestureFlashLifetime] 延时淡出。逐路与「裁剪/整帧」共用这一份样式（用户第 1 步）。
 *
 * @param modifier 由调用方定位置：逐路在画面正中；裁剪/整帧放在播放键上方，避免遮挡播放键与进度条。
 */
@Composable
internal fun PaneGestureHint(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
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

/**
 * 提示回收驱动器（逐路与「裁剪/整帧」共用）：手势进行中不回收；抬手/一次性提示按 [lifetime]
 * 的截止时间延时，到点清空并回调 [onExpired]（调用方据此自增展示用 tick，触发重组隐藏提示）。
 *
 * 这是「手势提示」的配套机制，不是可选装饰：只把提示 UI 抽成共用组件、不把本驱动器一起搬，
 * 提示会永不消失（真机已踩）。[tickKey] 与展示提示的 tick 同源，变化即重进循环、重读截止时间。
 */
@Composable
internal fun GestureFlashRecycler(
    lifetime: GestureFlashLifetime,
    tickKey: Int,
    onExpired: () -> Unit,
) {
    val latestLifetime by rememberUpdatedState(lifetime)
    val latestExpired by rememberUpdatedState(onExpired)
    LaunchedEffect(tickKey) {
        while (true) {
            val delayMs = latestLifetime.remainingDelayMs() ?: break
            if (delayMs > 0L) delay(delayMs)
            if (latestLifetime.tick()) {
                latestExpired()
                break
            }
        }
    }
}

/**
 * [CompareScreen] 的参数契约：把 129 个平铺参数收成一个对象，调用点只传一个 [CompareScreenArgs]。
 * 逐项含义见 [CompareScreen] 原签名注释；本类只承载参数，不做逻辑。
 */
// 参数契约对象以 @Immutable 声明：内容只在构造时定型，供 Compose 编译器按其 equals 判跳过。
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
