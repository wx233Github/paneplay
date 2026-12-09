package com.paneplay.feature.compare

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.paneplay.diagnostics.RecompositionProbe
import com.paneplay.playback.InspectionSettings
import com.paneplay.playback.SourceRole
import com.paneplay.playback.StepMode
import com.paneplay.ui.AppDropdownMenu
import com.paneplay.ui.theme.ChoicePillGroup
import com.paneplay.ui.theme.LocalUnselectedPillAlpha
import com.paneplay.ui.theme.PanePlaySwitch
import com.paneplay.ui.theme.PanelTextHaloAlpha
import com.paneplay.ui.theme.UndoTipFadeSpec
import com.paneplay.ui.theme.needsUndoTipHost
import com.paneplay.ui.theme.rememberReducedMotion
import com.paneplay.ui.theme.rememberUndoTipVisible
import com.paneplay.ui.theme.withTextHalo
import kotlin.math.roundToInt

/**
 * 「画面比例」三档。**必须用 ExoPlayer 自己的 RESIZE_MODE 常量**：
 * 曾误写成 `ViewGroup.LayoutParams.MATCH_PARENT`（-1），而 `RESIZE_MODE_FIT` 是 0——
 * 于是「适配」与「填充」实际都落到填充，且再也回不到适配（用户报障）。
 * 抽成具名常量是为了能被单测直接断言三档互不相同。
 */
internal val RESIZE_MODE_OPTIONS: List<Pair<Int, String>> = listOf(
    androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT to "适配",
    androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL to "填充",
    androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "裁剪",
)

/**
 * 面板反馈行的**归属组**：提示渲染在触发它的那个折叠组内。
 *
 * 为什么不放成一条全局底栏（2026-09-29 曾短暂改成那样）：反馈紧挨着触发它的控件才读得懂
 * 「这条提示在说哪件事」；挂到别处会被当成别的组的提示。代价是**收起该组时提示不可见**，
 * 故每个写入点必须如实标注归属组。
 */
enum class PanelMessageSection {
    /** 时间对齐组：循环区相关的反馈（开始/停止循环、删除循环预设、清除全部循环）。 */
    ALIGNMENT,

    /** 视频列表组：隐藏/恢复/删除/补路相关的反馈。 */
    VIDEO_LIST,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ControlDrawerPanel(
    videos: List<CompareVideo>,
    /**
     * 「视频列表」的行集合：**含隐藏路**、不含已删除路。
     *
     * 与 [videos]（画面路）刻意分开：列表要能看到隐藏行（点眼睛恢复），画面不能。
     * 两者都由装配方经 `VideoSlotPolicy` 导出，禁止在这里自行 filter。
     */
    orderListVideos: List<CompareVideo> = videos,
    /** 是否显示加号（列表行数 < 4）；隐藏不改变行数，删除才减。 */
    canAddVideo: Boolean = false,
    /** 活跃路数 > 2 时才允许隐藏/删除（禁用态表达不可用，不用出现/消失）。 */
    canHideVideo: Boolean = false,
    canDeleteVideo: Boolean = false,
    /** 拖拽调整显示顺序：参数是**格位**（videos 的下标，已按显示序装配）。 */
    onMoveVideo: (fromSlot: Int, toSlot: Int) -> Unit = { _, _ -> },
    /** 改名（会话内，按身份存；空串 = 恢复默认名）。 */
    onRenameVideo: (videoId: String, name: String) -> Unit = { _, _ -> },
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
    /**
     * 设参考路（REF）：把某一路设为时间轴锚点。
     *
     * 原参考路不互换、按 [SourceRolePolicy.assignRole] 变「未分配」（全项目只有一套切换语义，
     * 这里不另写规则）。必传不给默认值：漏传必须编译失败。
     */
    onRoleChange: (String, SourceRole) -> Unit,
    stepMs: Long,
    stepMode: StepMode,
    stepFrames: Int,
    referenceFrameRate: Float?,
    playbackSpeed: Float,
    onPlaybackSpeedChange: (Float) -> Unit,
    /** 长按快进速度（×）：前进=变速倍率，后退=回看跳幅 */
    holdSpeed: Float,
    onHoldSpeedChange: (Float) -> Unit,
    onStepModeChange: (StepMode) -> Unit,
    displayMode: ComparisonDisplayMode,
    onDisplayModeChange: (ComparisonDisplayMode) -> Unit,
    resizeMode: Int,
    onResizeModeChange: (Int) -> Unit,
    offsetsMs: Map<String, Long>,
    /** 循环草稿：起点/终点设完点「添加」入列表 */
    loopDraftStartMs: Long,
    loopDraftEndMs: Long,
    /** 多循环预设列表；激活态互斥，-1=未循环 */
    loopRanges: List<com.paneplay.session.LoopRange>,
    activeLoopIndex: Int,
    onStartLoopRecording: () -> Unit,
    onToggleLoop: (Int) -> Unit,
    /** 点「删除该预设」：**请求**删除，宿主先进入 3.5 秒行内撤销占位，到点才真正落地 */
    onDeleteLoop: (Int) -> Unit,
    onClearLoop: () -> Unit,
    /** 已进入撤销占位、尚未落地的预设；按**实例身份**匹配（删一个不会串台到同参数的另一条） */
    pendingLoopDeletes: List<com.paneplay.session.LoopRange> = emptyList(),
    /** 行内占位条「撤销」：恢复到原位置，不触发删除落地 */
    onUndoLoopDelete: (com.paneplay.session.LoopRange) -> Unit = {},
    /**
     * 整卡「清除全部预设并退出循环」的待清空条数（0 = 无暂存）：>0 时循环组列表区被一条 32dp
     * 矮条替代。N 由**宿主快照**给出，不在这里用 `loopRanges.size` 现算——窗口内 `loopRanges`
     * 原样未动，两者一旦漂移，文案就会报错数。
     */
    pendingLoopClearCount: Int,
    /** 整卡矮条「撤销」：丢快照，列表区恢复原样（数据从未改动，无需恢复逻辑） */
    onUndoLoopClear: () -> Unit,
    /** 单路/整体循环目标 + 备注编辑 */
    sourceCount: Int = 0,
    onUpdateLoop: (Int, com.paneplay.session.LoopRange) -> Unit = { _, _ -> },
    /** 循环区操作反馈：面板内嵌状态行（Snackbar 被 Sheet 遮挡不可用） */
    panelMessage: String?,
    panelMessageAction: String?,
    /** 反馈归属组（决定它渲染在哪个折叠组内）；null = 无反馈。 */
    panelMessageSection: PanelMessageSection? = null,
    onPanelMessageAction: () -> Unit,
    onStepChange: (Long) -> Unit,
    /** 逐帧模式步进帧数变化 */
    onStepFramesChange: (Int) -> Unit,
    onOffsetChange: (String, Long) -> Unit,
    isVideoOverlayEnabled: Boolean,
    onVideoOverlayEnabledChange: (Boolean) -> Unit,
    performanceOverlayEnabled: Boolean,
    onPerformanceOverlayEnabledChange: (Boolean) -> Unit,
    isFrameOperationRunning: Boolean,
    activeOperationMessage: String?,
    /** 外层 Column 的高度约束：滚动容器必须拿到有界高度才能滚动（面板顶部贴工具条、底部到屏底） */
    modifier: Modifier = Modifier,
    onClose: () -> Unit,
) {
    var customOffsetIndex by remember { mutableStateOf<String?>(null) }
    var customStepVisible by remember { mutableStateOf(false) }
    var offsetDraft by remember { mutableStateOf("") }
    var noteEditingIndex by remember { mutableStateOf<Int?>(null) }
    var noteDraft by remember { mutableStateOf("") }
    // 视频排序：正在改名的身份（按身份存，不是格位——改名对象不能随拖拽漂移）
    var renamingId by remember { mutableStateOf<String?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    /** 该路进入重命名时的**默认名**；保存时若与草稿相同，说明用户没改，按「恢复默认」写入空串。 */
    var renameDefault by remember { mutableStateOf("") }
    var stepDraft by remember { mutableStateOf(stepMs.toString()) }
    RecompositionProbe.hit("panel")
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // 窄屏（<380dp）或大字号（≥1.3x）分段控件与标签同行会挤爆，
        // 退回「标签在上、控件满宽」；宽屏且正常字号才走行内布局
        val inline = maxWidth >= 380.dp && LocalDensity.current.fontScale < 1.3f
        // 折叠分组状态：可同时展开多个（默认只开「同步」）。属界面状态，不持久化。
        var expandedSections by remember { mutableStateOf(setOf(0)) }
        val reducedMotion = rememberReducedMotion()
        val panelScroll = rememberScrollState()
        // 反馈行的纵向偏移（px，相对滚动内容）：反馈出现时滚过去，否则它可能在视口之外
        // （真机报障：「底部的操作提示会被遮挡，不在可视/可操作范围内」）。
        val feedbackOffsetPx = remember { mutableStateOf<Int?>(null) }
        // 反馈文案/归属变化即滚到该行（含首次出现）。归位动画在 reducedMotion 下直接跳。
        LaunchedEffect(panelMessage, panelMessageSection) {
            if (panelMessage == null) {
                feedbackOffsetPx.value = null
                return@LaunchedEffect
            }
            // 等一帧让反馈行完成布局并回填 offset
            withFrameNanos { }
            val target = feedbackOffsetPx.value ?: return@LaunchedEffect
            // 预留一行高度的余量，让提示整体（含右侧「撤销」）完整入视口
            val desired = (target - panelScroll.viewportSize / 4).coerceAtLeast(0)
            if (reducedMotion) panelScroll.scrollTo(desired) else panelScroll.animateScrollTo(desired)
        }
        Column(
            Modifier
                .fillMaxWidth()
                // 面板滚动不用 LazyColumn：条目数少且每条都重，惰性只会让进出视口重测一整屏
                // （真机探针实测滑动期 panelLayout avg 10~17ms）。Column + verticalScroll
                // 只在首次/尺寸变化时测量，滚动本身只是平移。
                .verticalScroll(panelScroll)
                // 布局耗时探针：滑动时组合不重跑（recomp 计数已证），但布局每帧都会跑。
                .layout { measurable, constraints ->
                    val startedAt = System.nanoTime()
                    val placeable = measurable.measure(constraints)
                    RecompositionProbe.recordTime("panelLayout", System.nanoTime() - startedAt)
                    layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
                }
                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("控制面板", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Box(
                    // 48dp = Material 最小触控目标
                    Modifier.size(48.dp).clip(RoundedCornerShape(9.dp)).clickable { onClose() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Close, "关闭控制面板", modifier = Modifier.size(20.dp))
                }
            }
            if (isFrameOperationRunning || activeOperationMessage != null) {
                Text(
                    activeOperationMessage ?: "正在处理当前帧…",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
                )
            }

            // ------------------------------------------------------------ 时间对齐
            // 标题不叫「同步」：这一段做的是「以参考路为锚点把各路偏移对齐」，
            // 而「同步」在本项目另有所指——工具栏的作用域键（同步档/异步档）。
            // 同一个词指两件事时，用户会把「偏移调整」误当成作用域开关。
            FoldSection(
                title = "时间对齐",
                icon = Icons.Default.Sync,
                desc = "以参考路（REF）为锚点，其余路按各自偏移对齐",
                expanded = 0 in expandedSections,
                onToggle = { expandedSections = expandedSections.toggle(0) },
            ) {
                // 参考路：**可切换**（原来只是一行只读文本，切参考只能靠画面左上角那枚小徽章，
                // 2026-10-02 用户报「藏得太深」）。点一下列出全部路，选哪路即设哪路为 REF；
                // 切换语义不在 UI 里重写——统一走 `SourceRolePolicy.assignRole`（原参考路变未分配）。
                SettingRow("参考路") {
                    var referenceMenu by remember { mutableStateOf(false) }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        // 弹层锚点必须是**包裹内容**的小 Box：DropdownMenu 锚的是它的父布局，
                        // 外层 Box 撑满剩余宽度时菜单会锚到整条宽度上、跑到标题那一侧
                        // （真机 2026-10-02 报「选项出现的位置不对吧？」），故再套一层 wrap 的 Box。
                        Box {
                            TextButton(
                                onClick = { referenceMenu = true },
                                contentPadding = PaddingValues(horizontal = 6.dp),
                            ) {
                                Text(
                                    (videos.firstOrNull { it.isReference }?.let(::videoLabel) ?: "视频 1") + " · REF",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                            }
                            AppDropdownMenu(expanded = referenceMenu, onDismissRequest = { referenceMenu = false }) {
                                videos.forEach { video ->
                                    DropdownMenuItem(
                                        text = { Text(videoLabel(video)) },
                                        trailingIcon = if (video.isReference) {
                                            // 当前锚点：给一枚对勾，不只靠位置或颜色表达选中态
                                            {
                                                Icon(
                                                    Icons.Default.Check,
                                                    "当前参考路",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        onClick = {
                                            referenceMenu = false
                                            onRoleChange(video.id, SourceRole.REF)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                videos.filterNot { it.isReference }.forEach { video ->
                    val offset = offsetsMs[video.id] ?: 0L
                    SettingRow(videoLabel(video)) {
                        // 偏移值必须在行内可见：`‹`/`›` 改的是这个数，不显示它用户就只能靠
                        // 画面猜（两边差 10ms 肉眼分不出，看着像「按了没反应」）。
                        // 固定宽度 + 等宽字体：数字变化时后面两个按钮不左右横跳。
                        Text(
                            formatOffset(offset),
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace,
                            color = if (offset == 0L) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            maxLines = 1,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f),
                        )
                        RowIconButton(Icons.Default.ChevronLeft, "提前 10ms") { onOffsetChange(video.id, offset - 10L) }
                        RowIconButton(Icons.Default.ChevronRight, "延后 10ms") { onOffsetChange(video.id, offset + 10L) }
                        RowIconButton(Icons.Default.Edit, "自定义偏移（手数毫秒）") {
                            offsetDraft = offset.toString()
                            customOffsetIndex = video.id
                        }
                        // 归零入口**常驻、偏移为 0 时置灰**。
                        //
                        // 曾经做成「偏移非 0 才出现」，被真机一眼否掉：按钮出现/消失会让
                        // 这一行其余控件**整体横移 40dp**（值文字 weight(1f) 被挤、`‹` `›` 铅笔
                        // 一起左移），而它恰好在「按箭头使偏移离开 0」的瞬间发生 —— 越交互越跳。
                        // 「行内不换行」不等于「不跳动」，当时的注释把这两件事混为一谈了。
                        // 常驻禁用态没有这个过程：位置恒定，只用透明度表达「当前无事可做」。
                        RowIconButton(
                            Icons.Default.RestartAlt,
                            "偏移归零",
                            enabled = offset != 0L,
                        ) { onOffsetChange(video.id, 0L) }
                    }
                }
                // 区间循环（A-B）：点「录制」→ 关面板 → 工具栏三键 A/X/B 打点 → X 确认。
                // 命名：叫「区间循环」以区别工具栏的自动重播（autoReplay，播完回到片头）
                //
                // 录入方式从「三个行内键（旗标设起点 / 旗标设终点 / 加号入列表）」改为「一枚录制键」：
                // 旧形态要求用户**在面板里**先关掉面板再打点——面板一关那些键就没了，只能靠记忆
                // 复述「我刚才点的是第几步」。新形态把打点移到工具栏常驻可见的三键上，面板只负责
                // 「开始录制」这一个动作。
                val draftSet = loopDraftStartMs >= 0L
                SettingRow("区间循环") {
                    if (draftSet) {
                        Text(
                            formatDraftTime(loopDraftStartMs) + " → " +
                                if (loopDraftEndMs > loopDraftStartMs) formatDraftTime(loopDraftEndMs) else "--:--",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        // 空态：淡色波浪占位（不再用「未设置」文字）
                        Icon(
                            Icons.Default.Waves,
                            contentDescription = "未设置循环",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.weight(1f))
                    }
                    // 录制键：实心圆点 + 「录制」文字。
                    // 与旧的三枚行内图标钮并列对比——录制是一个**明确的模式切换**（点它会关掉面板、
                    // 把工具栏换成三键），用带文字的 TextButton 才配得上这个量级的动作；
                    // 缩成一枚 40dp 图标钮会让人以为是"再设一个点"。
                    TextButton(onClick = onStartLoopRecording) {
                        Box(
                            Modifier
                                .size(10.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("录制", style = MaterialTheme.typography.labelLarge)
                    }
                }
                // 列表增删/反馈行只在局部做高度动画：根容器包全量内容会在滚动时拖累绘制
                Column(
                    Modifier.fillMaxWidth().animateContentSize(
                        animationSpec = if (rememberReducedMotion()) snap() else tween(250),
                    ),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (pendingLoopClearCount > 0) {
                        // 整卡占位：循环组列表区被这一条矮条替代（槽位恒 48dp、条体 32dp 居中），
                        // 高度变化交给外层 `animateContentSize` —— 这一步**允许动高度**（与行内占位
                        // 「行高一点都不变」不同：整块列表区收成一行）。窗口内清空入口随之消失。
                        UndoPlaceholderSlot(
                            deleted = true,
                            placeholderText = "已清除 $pendingLoopClearCount 个循环预设",
                            onUndo = onUndoLoopClear,
                        ) {}
                    } else {
                        loopRanges.forEachIndexed { index, loop ->
                            val isActive = index == activeLoopIndex
                            var targetMenu by remember(loop) { mutableStateOf(false) }
                            // 是否已进入撤销占位：按**实例身份**匹配（`===`），同参数的另一条不会串台
                            val pendingDelete = pendingLoopDeletes.any { it === loop }
                            // 目标标签：按**身份**取名字（不按下标算）；身份在本次会话里查不到
                            // （如新会话路数变少，老循环指向已不存在的 video-2）即视为「整体」，
                            // 与 `loop.target == null` 同一条路径——不得把内部键当名字印出来。
                            // 执行侧（MainActivity 的循环回跳）用同一条判据，两侧必须一致。
                            val targetLabel = loop.target
                                ?.let { id -> videos.firstOrNull { it.id == id }?.displayLabel() }
                                ?: "整体"
                            // 行内撤销占位槽位：高度恒 48dp。删除后原行只做向上平移 + 淡出（**不动高度**），
                            // 矮条从下方 10dp 平移就位并叠在同一槽位里，上下行逐像素不动。
                            UndoPlaceholderSlot(
                                deleted = pendingDelete,
                                placeholderText = "已删除循环",
                                onUndo = { onUndoLoopDelete(loop) },
                            ) { interactable ->
                                Column(Modifier.fillMaxWidth()) {
                                    Row(
                                        Modifier.fillMaxWidth().heightIn(min = 40.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "${index + 1}. ${formatDraftTime(loop.startMs)} → ${formatDraftTime(loop.endMs)}",
                                            style = if (isActive) {
                                                MaterialTheme.typography.titleSmall
                                            } else {
                                                MaterialTheme.typography.bodyMedium
                                            },
                                            fontFamily = FontFamily.Monospace,
                                            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                        )
                                        // 目标路：整体 / 具体某路
                                        Box {
                                            TextButton(
                                                onClick = { targetMenu = true },
                                                enabled = interactable,
                                                contentPadding = PaddingValues(horizontal = 6.dp),
                                            ) { Text(targetLabel, style = MaterialTheme.typography.labelSmall) }
                                            AppDropdownMenu(expanded = targetMenu, onDismissRequest = { targetMenu = false }) {
                                                DropdownMenuItem(
                                                    text = { Text("整体（同步集合）") },
                                                    onClick = { targetMenu = false; onUpdateLoop(index, loop.copy(target = null)) },
                                                )
                                                videos.forEach { video ->
                                                    DropdownMenuItem(
                                                        text = { Text(video.displayLabel()) },
                                                        onClick = {
                                                            targetMenu = false
                                                            onUpdateLoop(index, loop.copy(target = video.id))
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                        // 循环/停止同一颗键：激活态用主色着色表达，不用文字切换
                                        RowIconButton(
                                            Icons.Default.Repeat,
                                            if (isActive) "停止该循环" else "循环该区间",
                                            tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            enabled = interactable,
                                            onClick = { onToggleLoop(index) },
                                        )
                                        RowIconButton(
                                            Icons.Default.Close,
                                            "删除该预设",
                                            enabled = interactable,
                                            onClick = { onDeleteLoop(index) },
                                        )
                                        RowIconButton(
                                            Icons.Default.Edit,
                                            if (loop.note.isEmpty()) "添加循环备注" else "编辑循环备注",
                                            enabled = interactable,
                                        ) {
                                            noteDraft = loop.note
                                            noteEditingIndex = index
                                        }
                                    }
                                    // 循环备注：默认一枚写字图标钮（不再占一整行输入框），有备注时只显示文字
                                    if (loop.note.isNotEmpty()) {
                                        Text(
                                            loop.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(start = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                        if (loopRanges.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "清除全部预设并退出循环",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                RowIconButton(Icons.Default.DeleteSweep, "清除全部预设并退出循环", onClick = onClearLoop)
                            }
                        }
                    }
                    // 循环相关反馈留在本组内（用户 2026-09-29 拍板：各自区域显示）
                    // 宿主要留到退场跑完才离开组合（隐藏态不留空节点，避免 spacedBy 多出一档间隙）
                    val feedbackVisible = panelMessage != null &&
                        panelMessageSection == PanelMessageSection.ALIGNMENT
                    val feedbackState = rememberUndoTipVisible(feedbackVisible)
                    if (feedbackState.needsUndoTipHost()) {
                        PanelFeedbackSlot(
                            state = feedbackState,
                            message = panelMessage,
                            actionLabel = panelMessageAction,
                            interactable = feedbackVisible,
                            onAction = onPanelMessageAction,
                            onOffsetMeasured = { feedbackOffsetPx.value = it },
                        )
                    }
                }
            }

            FoldSection(
                title = "播放与显示",
                icon = Icons.Default.Tune,
                expanded = 1 in expandedSections,
                onToggle = { expandedSections = expandedSections.toggle(1) },
            ) {
                // 自定义步长：与「步长」同行收尾，省一整行
                val stepCustomButton: @Composable () -> Unit = {
                    RowIconButton(Icons.Default.MoreHoriz, "自定义步长") {
                        stepDraft = if (stepMode == StepMode.TIME) (stepMs / 1_000L).toString() else stepFrames.toString()
                        customStepVisible = true
                    }
                }
                SegSettingRow(
                    label = "布局",
                    options = ComparisonDisplayMode.entries.map { it to it.label },
                    selected = displayMode,
                    onSelect = onDisplayModeChange,
                    inline = inline,
                )
                // 画面比例：原本只藏在**单路 ⋯ 菜单**里，但它改的是整个工作区所有路的画面，
                // 属全局设置（rules-ui 也是这么写的）——挪到面板，与「布局」并列。
                SegSettingRow(
                    label = "画面比例",
                    options = RESIZE_MODE_OPTIONS,
                    selected = resizeMode,
                    onSelect = onResizeModeChange,
                    inline = inline,
                )
                SegSettingRow(
                    label = "步进模式",
                    options = listOf(StepMode.TIME to "时间", StepMode.FRAME to "逐帧"),
                    selected = stepMode,
                    onSelect = onStepModeChange,
                    inline = inline,
                )
                // 自定义值作为一枚额外选项追加在预设之后并占选中态：否则输入 7s 后
                // 四个预设都不选中，整行看起来「什么都没设」（用户反馈：自定义时间没显示出来）
                // 自定义值（不在预设里时）作为一枚额外胶囊，出现/消失走权重展开动画
                if (stepMode == StepMode.TIME) {
                    val preset = InspectionSettings.stepTimeOptionsMs
                    val custom = stepMs.takeIf { it !in preset }
                    val progress by animateFloatAsState(
                        targetValue = if (custom != null) 1f else 0f,
                        animationSpec = if (reducedMotion) snap() else tween(200, easing = FastOutSlowInEasing),
                        label = "customStepExpand",
                    )
                    SegSettingRow(
                        label = "步长",
                        options = preset.map { it to formatStepValue(it) },
                        selected = stepMs,
                        onSelect = { onStepChange(it) },
                        inline = inline,
                        trailing = stepCustomButton,
                        extraOption = custom?.let { it to formatStepValue(it) },
                        extraProgress = progress,
                    )
                } else {
                    val preset = InspectionSettings.stepFrameOptions
                    val custom = stepFrames.takeIf { it !in preset }
                    val progress by animateFloatAsState(
                        targetValue = if (custom != null) 1f else 0f,
                        animationSpec = if (reducedMotion) snap() else tween(200, easing = FastOutSlowInEasing),
                        label = "customStepExpand",
                    )
                    SegSettingRow(
                        label = "步长",
                        options = preset.map { it to "$it 帧" },
                        selected = stepFrames,
                        onSelect = { onStepFramesChange(it) },
                        inline = inline,
                        trailing = stepCustomButton,
                        extraOption = custom?.let { it to "$it 帧" },
                        extraProgress = progress,
                    )
                }
                SliderSetting(
                    label = "速度",
                    value = playbackSpeed,
                    onValueChange = onPlaybackSpeedChange,
                    valueRange = 0.5f..2f,
                    steps = 2,
                )
                // 长按快进速度：前进变速倍率，后退回看跳幅
                SliderSetting(
                    label = "长按快进",
                    value = holdSpeed,
                    onValueChange = onHoldSpeedChange,
                    valueRange = 2f..8f,
                    steps = 5,
                )
            }

            // ---------------------------------------------------------------- 画面覆盖
            // 第三张卡：覆盖层与统计（标题含「统计」，「重置」行放在卡内不再孤立）
            FoldSection(
                title = "视频标识",
                icon = Icons.Default.Visibility,
                desc = "关闭只隐藏标识层，不改变画面尺寸与网格位置",
                expanded = 2 in expandedSections,
                onToggle = { expandedSections = expandedSections.toggle(2) },
            ) {
                SwitchSetting("视频标识与参数", hint = "角色、分辨率、编码", checked = isVideoOverlayEnabled, onChange = onVideoOverlayEnabledChange)
                SwitchSetting("性能标识", hint = "fps 与漂移", checked = performanceOverlayEnabled, onChange = onPerformanceOverlayEnabledChange)
            }

            // ---------------------------------------------------------------- 视频列表
            FoldSection(
                title = "视频列表",
                icon = Icons.Default.List,
                desc = "长按行拖动调整同框位置；眼睛临时屏蔽、垃圾桶删除；改名只在本会话生效",
                expanded = 3 in expandedSections,
                onToggle = { expandedSections = expandedSections.toggle(3) },
            ) {
                VideoOrderList(
                    videos = orderListVideos,
                    canAddVideo = canAddVideo,
                    canHideVideo = canHideVideo,
                    canDeleteVideo = canDeleteVideo,
                    onMoveVideo = onMoveVideo,
                    onToggleHidden = onToggleHidden,
                    onDeleteVideo = onDeleteVideo,
                    pendingVideoDeletes = pendingVideoDeletes,
                    onUndoVideoDelete = onUndoVideoDelete,
                    onAddVideos = onAddVideos,
                    onRenameRequest = { video ->
                        // 预填**列表里显示的名称**：已重命名用自定义名，未命名用默认名（文件名）。
                        // 曾无条件填 `customName.orEmpty()` → 未命名时输入框空白，用户得照着
                        // 列表重打一遍（用户报障：「未经过重命名的视频进去重命名不应该显示默认名吗」）。
                        // 判定抽在 renameInitialDraft 里便于直测（见该函数 KDoc）。
                        val duplicateCount = orderListDuplicateCounts(orderListVideos)
                            .getOrElse(video.id) { 1 }
                        renamingId = video.id
                        renameDefault = video.orderListLabel(duplicateCount)
                        renameDraft = renameInitialDraft(video, duplicateCount)
                    },
                )
                // 隐藏/删除/补路的反馈渲染在本组内（各自区域显示）
                val feedbackVisible = panelMessage != null &&
                    panelMessageSection == PanelMessageSection.VIDEO_LIST
                val feedbackState = rememberUndoTipVisible(feedbackVisible)
                if (feedbackState.needsUndoTipHost()) {
                    PanelFeedbackSlot(
                        state = feedbackState,
                        message = panelMessage,
                        actionLabel = panelMessageAction,
                        interactable = feedbackVisible,
                        onAction = onPanelMessageAction,
                        onOffsetMeasured = { feedbackOffsetPx.value = it },
                    )
                }
            }
        }
    }

    renamingId?.let { videoId ->
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            onDismissRequest = { renamingId = null },
            title = { Text("重命名视频") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    placeholder = { Text("留空则恢复默认名", style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    // 草稿仍等于默认名 → 用户没改，写空串（= 未命名，各处按默认名显示）。
                    // 判定抽在 renameValueToPersist 里便于直测（见该函数 KDoc）。
                    onRenameVideo(videoId, renameValueToPersist(renameDraft, renameDefault))
                    renamingId = null
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { renamingId = null }) { Text("取消") } },
        )
    }

    noteEditingIndex?.let { index ->
        val loop = loopRanges.getOrNull(index)
        if (loop != null) {
            AlertDialog(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                onDismissRequest = { noteEditingIndex = null },
                title = { Text("循环备注") },
                text = {
                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it },
                        placeholder = { Text("例如：对比第 3 段运动伪影", style = MaterialTheme.typography.bodySmall) },
                        singleLine = true,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        onUpdateLoop(index, loop.copy(note = noteDraft))
                        noteEditingIndex = null
                    }) { Text("保存") }
                },
                dismissButton = { TextButton(onClick = { noteEditingIndex = null }) { Text("取消") } },
            )
        }
    }

    customOffsetIndex?.let { videoId ->
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            onDismissRequest = { customOffsetIndex = null },
            title = { Text("自定义偏移") }, text = {
                OutlinedTextField(
                    value = offsetDraft,
                    onValueChange = { offsetDraft = it },
                    label = { Text("毫秒，正数表示延后") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    offsetDraft.toLongOrNull()?.let { onOffsetChange(videoId, it) }
                    customOffsetIndex = null
                }) { Text("应用") }
            },
            dismissButton = { TextButton(onClick = { customOffsetIndex = null }) { Text("取消") } },
        )
    }
    if (customStepVisible) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            onDismissRequest = { customStepVisible = false },
            title = { Text(if (stepMode == StepMode.TIME) "自定义步长（秒）" else "自定义步长（帧）") },
            text = {
                OutlinedTextField(
                    value = stepDraft,
                    onValueChange = { stepDraft = it },
                    label = { Text(if (stepMode == StepMode.TIME) "秒" else "帧") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (stepMode == StepMode.TIME) {
                        stepDraft.toLongOrNull()?.takeIf { it > 0 }?.let { onStepChange(it * 1_000L) }
                    } else {
                        stepDraft.toIntOrNull()?.takeIf { it > 0 }?.let(onStepFramesChange)
                    }
                    customStepVisible = false
                }) { Text("应用") }
            },
            dismissButton = { TextButton(onClick = { customStepVisible = false }) { Text("取消") } },
        )
    }
}

/**
 * 当前卡面的材质。默认 = 实色卡（`alpha` 1f），所有非面板调用点与默认档保持原样。
 *
 * 为什么用 CompositionLocal：卡面底色散在 `FoldSection` / `VideoOrderList` / 未来新加的分组里，
 * 逐个加参数会每新增一处就漏一处（漏了就是实色块浮在玻璃上，很显眼但编译不报错）；
 * 统一在面板根节点提供，新加的分组只要走同一套卡面修饰符就自动跟随。
 *
 * **只有透明度，没有「卡面自己模糊」那一项**：卡面再挂一次 blur 是双层模糊（面板已糊过），
 * 只增加泛白、不增玻璃感，已删除。卡面就是一层半透明填色，模糊全部由面板承担。
 */
internal data class PanelCardStyle(
    val alpha: Float
)

internal val LocalPanelCardStyle = staticCompositionLocalOf { PanelCardStyle(1f) }

/**
 * 面板内容层：把卡面材质下发给子树。
 *
 * - [alpha] 卡面不透明度；
 * - 同一个 [alpha] 也下发给选项胶囊未选中底片（[com.paneplay.ui.theme.LocalUnselectedPillAlpha]）
 *   ——卡面变淡而胶囊不变淡，胶囊就是叠在玻璃上的一排实色块（用户 2026-09-26 真机截图）。
 *   两者用**同一系数**而不是各自取一个：面板里「表层元素随材质一起淡」是一个观感，
 *   两个独立系数只会多一个漂移点。
 *
 * ## 不覆盖 `ColorScheme`
 * 曾想过整体覆盖 `ColorScheme` 让卡内所有实色块一起变淡。**放弃了**：
 * `Slider` 轨道、`Switch` 未选中态、`HorizontalDivider` 等 M3 控件各自从 `ColorScheme`
 * 取色，面板里覆盖一次就等于让它们的观感与全应用其余处不一致，且让
 * [PanelGlassReadabilityTest] 算的底色不再是真值（它按实色系列算）。
 * 现在只改**点名的那几处**，影响面就是看到的那几处。
 * 将来若要在卡上做半透明按钮，**逐个控件显式传透明度**，不要改 token。
 */
@Composable
internal fun PanelCardMaterial(
    alpha: Float,
    content: @Composable () -> Unit,
) {
    val inner = @Composable {
        CompositionLocalProvider(
            LocalPanelCardStyle provides PanelCardStyle(alpha),
            LocalUnselectedPillAlpha provides alpha,
        ) { content() }
    }
    // `alpha < 1f` 即「玻璃档」⇒ 挂文字光晕；默认档（1f）**完全不挂**，观感与改造前逐像素一致。
    // 走**嵌套 MaterialTheme** 而不是 `LocalTypography provides`：后者在 material3 里是
    // `internal`，跨模块访问不到。嵌套 MaterialTheme 是公开 API，且同样会提供 LocalTypography。
    // colorScheme / shapes 原样回传 ⇒ 只有 typography 变了这一个语义。
    if (alpha < 1f) {
        MaterialTheme(
            colorScheme = MaterialTheme.colorScheme,
            shapes = MaterialTheme.shapes,
            typography = MaterialTheme.typography.withTextHalo(
                MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = PanelTextHaloAlpha),
            ),
            content = inner,
        )
    } else {
        inner()
    }
}

/**
 * 折叠分组（方案 C，2026-09-11 拍板）：分组头是一张卡片的标题行，点击展开/收起。
 *
 * 为什么用折叠而不是"标题小字 + 留白"：面板有 20 行，仅靠次要色小字标题分段时
 * 标题与正文视觉权重持平，整片糊成一坨（真机与离线图都坐实）。卡片边界是最省心的
 * 分段手段，代价是默认只展开一段——要改的项目都在展开的那段里。
 * 多段可同时展开（集合而非单选），避免"改布局要先收同步"这种来回点击。
 */
@Composable
private fun FoldSection(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    expanded: Boolean,
    onToggle: () -> Unit,
    desc: String = "",
    content: @Composable () -> Unit,
) {
    RecompositionProbe.hit("group")
    val cardStyle = LocalPanelCardStyle.current
    val cardShape = MaterialTheme.shapes.medium
    val cardColor = MaterialTheme.colorScheme.surfaceContainer
    Column(
        Modifier.fillMaxWidth()
            .clip(cardShape)
            // 卡面 = **一层半透明填色**，不自己再模糊。
            // 曾写成 `panelCardGlass(...)`（卡面再挂一次 blur），实为双层模糊：
            // 面板已把下层视频糊过一遍，卡面再糊一次只增加白/灰、不增玻璃感，
            // 是「泛白」的主要成因（用户 2026-09-26 报告）。这正是 Apple
            // 「avoid applying the material to both layers」的字面情形。
            .background(cardColor.copy(alpha = cardStyle.alpha)),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClick = onToggle)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
            Icon(
                Icons.Default.ExpandMore,
                contentDescription = if (expanded) "收起$title" else "展开$title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp).rotate(if (expanded) 180f else 0f),
            )
        }
        // 高度动画只包住内容：展开/收起时才测量，与面板既有的 animateContentSize 用法一致
        Column(
            Modifier.fillMaxWidth().animateContentSize(
                animationSpec = if (rememberReducedMotion()) snap() else tween(220),
            ),
        ) {
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                    if (desc.isNotEmpty()) {
                        Text(
                            desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 2.dp, top = 6.dp),
                        )
                    }
                    content()
                }
            }
        }
    }
}

/** 集合开关：读时不可变、写时新建集合（折叠分组状态）。 */
private fun Set<Int>.toggle(value: Int): Set<Int> = if (value in this) this - value else this + value

/** 拖拽行的固定行高（含间距）；位移换算与命中判定都按它算，故必须与实际渲染一致。 */
private val VideoOrderRowHeight = 48.dp

/**
 * 「视频排序」列表：长按拖拽 + 上下移按钮双通道。
 *
 * 判据（`docs/rules-ui.md`「列表重排」，勿重新推导）：
 *  - 拖动手势挂**容器**，不得逐项挂 `pointerInput`——列表一重排，逐项手势节点被反复重建，
 *    拖过一次即失效；
 *  - 拖动过程中**实时**改顺序（松手才改不给让位反馈）；
 *  - 位移必须自己用**绝对坐标差分**算，不能用 `onDrag` 第二参数（实测恒 0，同
 *    `ToolbarEditorDialog` 的坑）；`pointerInput` 的 block 不重启，外部状态一律经
 *    `rememberUpdatedState` 读最新值。
 *
 * 让位动画：`Column` 的流式定位无法动画（行的 y 由布局算，没有可动画的目标值）。
 * 故改用 `Box` + 逐行 `offset`：被拖行跟手（[dragOffsetY]，**不带动画**，否则拖起来发黏），
 * 其余行按 `slot * rowHeight` 用 `animateFloatAsState` 滑到新格位。
 *
 * 不能用 `Modifier.animateItem`：面板是 `Column + verticalScroll`（非 Lazy），没有该 API。
 * 行的 `key` 必须按**身份**：拖动实时改顺序时节点跟着身份走，否则行的内部状态会串到别的视频。
 *
 * 行右侧三枚图标：眼睛（隐藏/恢复，两态）、垃圾桶（删除）、铅笔（重命名）。
 * 原来的 `↑` `↓` 已撤掉——那对按钮当初是「拖拽在无真机环境下无法验证」的兜底通道，
 * 2026-09-28 真机确认拖拽可用后理由消失。禁用一律用 `enabled = false`（**不得用出现/消失**
 * 表达不可用：那会让整行其余控件横移，见 `OffsetRowStabilityTest`）。
 */

/**
 * 面板反馈行的**进出场**：自上而下展开、自下而上收回（反向），退场跑完才离开组合。
 *
 * 为什么方向由**高度**承载、内容不平移：本行内嵌在滚动流里，平移会压到相邻行且被滚动容器裁掉；
 * 高度折叠自带裁剪（`clip = true` 默认），是这一行唯一干净的方向来源。
 * 时长必须**短于**承载它的容器 `animateContentSize`（250/220ms）：等长会叠成两拍
 * （行先收完、容器再追着收）。
 *
 * 退场帧沿用最后一次的文案与动作（`message` 置空后就地再画一次）；
 * 退场期动作按钮 `enabled = false`——撤销暂存此刻已作废，还能点的话会凭空冒出一条「已恢复」。
 *
 * @param interactable 由调用方按「归属组 + 文案都还在」给：**不要**读 `state.targetState`，
 *   该值在 `AnimatedVisibility` 的内容 lambda 里读不到重组（实测退场期按钮仍暴露 OnClick）。
 */
@Composable
internal fun PanelFeedbackSlot(
    state: MutableTransitionState<Boolean>,
    message: String?,
    actionLabel: String?,
    interactable: Boolean,
    onAction: () -> Unit,
    onOffsetMeasured: (Int) -> Unit = {},
) {
    val last = remember { PanelFeedbackLast() }
    if (message != null) {
        last.message = message
        last.actionLabel = actionLabel
    }
    val reducedMotion = rememberReducedMotion()
    AnimatedVisibility(
        visibleState = state,
        // 减动效走 snap()（当帧到位但过渡会正常收尾）：不能用 ExitTransition.None——
        // `visibleState` 版 AnimatedVisibility 在零动画下过渡永不结束，宿主永远拆不掉。
        enter = if (reducedMotion) {
            expandVertically(snap(), expandFrom = Alignment.Top) + fadeIn(snap())
        } else {
            expandVertically(tween(PanelFeedbackFoldMs), expandFrom = Alignment.Top) +
                fadeIn(UndoTipFadeSpec)
        },
        exit = if (reducedMotion) {
            shrinkVertically(snap(), shrinkTowards = Alignment.Top) + fadeOut(snap())
        } else {
            shrinkVertically(tween(PanelFeedbackFoldMs), shrinkTowards = Alignment.Top) +
                fadeOut(UndoTipFadeSpec)
        },
    ) {
        PanelFeedbackRow(
            message = last.message,
            actionLabel = last.actionLabel,
            actionEnabled = interactable,
            onAction = onAction,
            onOffsetMeasured = onOffsetMeasured,
        )
    }
}

/** 反馈行自身折叠时长：短于所在容器的 `animateContentSize`（见 [PanelFeedbackSlot]）。 */
private const val PanelFeedbackFoldMs = 120

/** 反馈行退场帧的数据（非状态：重组由上游 `panelMessage` 驱动）。 */
private class PanelFeedbackLast {
    var message: String = ""
    var actionLabel: String? = null
}

/**
 * 面板反馈行（内嵌在**触发它的那个折叠组**内）。
 *
 * 位置取舍（2026-09-29 用户拍板改回组内）：反馈紧挨触发它的控件才读得懂在说哪件事；
 * 但代价是**收起该组时提示不可见**——故每个写入点必须如实标注 [PanelMessageSection]。
 */
@Composable
private fun PanelFeedbackRow(
    message: String,
    actionLabel: String?,
    onAction: () -> Unit,
    /** 把本行在滚动内容里的纵向位置回报给调用方（用于出现时自动滚进视口）。 */
    onOffsetMeasured: (Int) -> Unit = {},
    /** 退场帧为 false：动作按钮只变禁用态、不隐藏（出现/消失会让整行重排）。 */
    actionEnabled: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            // 量出本行相对滚动容器的纵向位置：反馈可能是从屏幕外触发的，
            // 不滚过去用户就看不到（含 3.5 秒内必须能点的「撤销」）。
            .onGloballyPositioned { coords ->
                onOffsetMeasured(coords.positionInRoot().y.roundToInt())
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            message,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f).padding(start = 6.dp),
        )
        actionLabel?.let { label ->
            TextButton(onClick = onAction, enabled = actionEnabled) {
                Text(label, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun VideoOrderList(
    videos: List<CompareVideo>,
    canAddVideo: Boolean,
    canHideVideo: Boolean,
    canDeleteVideo: Boolean,
    onMoveVideo: (fromSlot: Int, toSlot: Int) -> Unit,
    onToggleHidden: (String) -> Unit,
    onDeleteVideo: (String) -> Unit,
    pendingVideoDeletes: Set<String>,
    onUndoVideoDelete: (String) -> Unit,
    onAddVideos: () -> Unit,
    onRenameRequest: (CompareVideo) -> Unit,
) {
    val density = LocalDensity.current
    // 行高随字阶放大（同 SettingRow 的 labelWidth 处置）：固定 48dp 在 200% 字阶下会裁字。
    // 拖拽换算与行渲染**必须读同一个值**，否则高字阶下「指针 y / 行高」算出错行。
    val rowHeight = VideoOrderRowHeight * density.fontScale.coerceIn(1f, 1.5f)
    val rowPx = with(density) { rowHeight.toPx() }
    val reducedMotion = rememberReducedMotion()
    // 同名判重必须看整份列表：逐行算不出「有几路同名」，故在容器层算一次
    val orderDuplicateCounts = orderListDuplicateCounts(videos)

    // 拖动态：拖的是**身份**（不是下标）——顺序在拖动中实时变化，下标会跟着漂
    var draggedId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableStateOf(0f) }

    val latestVideos by rememberUpdatedState(videos)
    val latestOnMove by rememberUpdatedState(onMoveVideo)
    val draggedIdRef = remember { arrayOfNulls<String>(1) }
    val lastPointerY = remember { floatArrayOf(0f) }
    val onToggleHiddenState by rememberUpdatedState(onToggleHidden)
    val onDeleteVideoState by rememberUpdatedState(onDeleteVideo)
    val onRenameState by rememberUpdatedState(onRenameRequest)
    val onAddState by rememberUpdatedState(onAddVideos)
    val onUndoVideoDeleteState by rememberUpdatedState(onUndoVideoDelete)
    // 待删集合也走 rememberUpdatedState：手势 lambda 只组合一次，直接闭包会读到首次的集合
    val pendingVideoDeletesState by rememberUpdatedState(pendingVideoDeletes)

    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                // 高度显式定死（Box 不像 Column 会按内容撑开）
                .height(rowHeight * videos.size)
                // 手势挂容器：命中哪一行由「指针 y / 行高」算出，与逐项手势无关
                .pointerInput(Unit) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { at ->
                            val index = (at.y / rowPx).toInt()
                            // 隐藏行不可拖（它不在画面里，拖它没有意义）；已进入撤销占位的行同样不可拖——
                            // 它的数据正等着提交，拖动改的是同一份 displayOrder
                            latestVideos.getOrNull(index)
                                ?.takeIf { !it.hidden && it.id !in pendingVideoDeletesState }
                                ?.let { video ->
                                    draggedIdRef[0] = video.id
                                    draggedId = video.id
                                    dragOffsetY = 0f
                                    lastPointerY[0] = at.y
                                }
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val id = draggedIdRef[0] ?: return@detectDragGesturesAfterLongPress
                            val pointerY = change.position.y
                            // 绝对坐标差分（onDrag 第二参数在本版本恒 0，见 KDoc）
                            dragOffsetY += pointerY - lastPointerY[0]
                            lastPointerY[0] = pointerY
                            val list = latestVideos
                            val from = list.indexOfFirst { it.id == id }
                            if (from < 0) return@detectDragGesturesAfterLongPress
                            val to = (pointerY / rowPx).toInt().coerceIn(0, list.lastIndex)
                            if (to != from) {
                                latestOnMove(from, to)
                                // 换了格位：把这段位置差从累积位移里扣掉，视觉上被拖的行才不跳
                                dragOffsetY -= (to - from) * rowPx
                            }
                        },
                        onDragEnd = { draggedIdRef[0] = null; draggedId = null; dragOffsetY = 0f },
                        onDragCancel = { draggedIdRef[0] = null; draggedId = null; dragOffsetY = 0f },
                    )
                },
        ) {
            videos.forEachIndexed { slot, video ->
                // key 按身份：拖动实时重排时，行节点跟着身份走（否则行的内部状态会串到别的视频）
                key(video.id) {
                    val isDragging = video.id == draggedId
                    // 让位：非拖拽行滑到新格位。被拖行不参与（跟手，加动画会发黏）。
                    val slotOffset by animateFloatAsState(
                        targetValue = slot * rowPx,
                        animationSpec = if (reducedMotion) snap() else tween(180, easing = FastOutSlowInEasing),
                        label = "videoOrderSlot",
                    )
                    val pendingDelete = video.id in pendingVideoDeletes
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(rowHeight)
                            .zIndex(if (isDragging) 1f else 0f)
                            .offset {
                                IntOffset(
                                    0,
                                    if (isDragging) (slot * rowPx + dragOffsetY).roundToInt()
                                    else slotOffset.roundToInt(),
                                )
                            }
                            // 拖动中浮起：圆角 + 主题形状 token（同 FoldSection 的卡片边界语言）
                            .clip(MaterialTheme.shapes.small)
                            .background(
                                if (isDragging) MaterialTheme.colorScheme.surfaceContainerHighest
                                    .copy(alpha = LocalPanelCardStyle.current.alpha)
                                else Color.Transparent,
                            )
                            .padding(horizontal = 2.dp),
                    ) {
                        // 行内撤销占位槽位：与循环预设行**同构**（槽位恒 48dp、原行原地平移淡出、
                        // 矮条叠在同一槽位里）。删除窗口内数据不动，所以行数、编号、同框路数都不变，
                        // 列表行的位置也不动（外层 offset 仍按原格位算）。
                        UndoPlaceholderSlot(
                            deleted = pendingDelete,
                            placeholderText = "已删除视频",
                            onUndo = { onUndoVideoDeleteState(video.id) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { interactable ->
                            Row(
                                Modifier.fillMaxWidth().height(rowHeight),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Default.DragHandle,
                                    contentDescription = "长按拖动排序",
                                    tint = if (video.hidden) MaterialTheme.colorScheme.onSurfaceVariant
                                        .copy(alpha = HIDDEN_ROW_ALPHA)
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    // 隐藏行显示「已隐藏」而不是编号：编号跟显示位置走，隐藏路不在画面里，
                                    // 给它编号会与其它路重号（用户拍板：「隐藏后只会在视频列表里显示」）。
                                    text = if (video.hidden) "${video.orderListLabel(
                                        duplicateCount = orderDuplicateCounts[video.id] ?: 1,
                                    )} · 已隐藏" else video.orderListLabel(
                                        duplicateCount = orderDuplicateCounts[video.id] ?: 1,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (video.hidden) MaterialTheme.colorScheme.onSurfaceVariant
                                        .copy(alpha = HIDDEN_ROW_ALPHA)
                                    else Color.Unspecified,
                                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                                )
                                // 眼睛：隐藏 / 恢复（两态图标 + 两态内容描述，供无障碍与门断言）
                                // 占位期一并关闭（interactable = false）：等待提交的数据不该被再改
                                RowIconButton(
                                    icon = if (video.hidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (video.hidden) "恢复" else "隐藏",
                                    enabled = interactable && (video.hidden || canHideVideo),
                                ) { onToggleHiddenState(video.id) }
                                // 垃圾桶：删除（有撤回窗口）
                                // 判据**按行**，与 `VideoSlotPolicy.canDelete` 一致：可见行要求删除后画面仍 ≥ 下限
                                // （即全局 canDeleteVideo）；隐藏行删掉不减少画面路数 → 恒允许。
                                RowIconButton(
                                    icon = Icons.Default.DeleteOutline,
                                    contentDescription = "删除",
                                    enabled = interactable && (video.hidden || canDeleteVideo),
                                ) { onDeleteVideoState(video.id) }
                                RowIconButton(
                                    Icons.Default.Edit,
                                    "重命名",
                                    enabled = interactable,
                                ) { onRenameState(video) }
                            }
                        }
                    }
                }
            }
        }
        // 加号：列表行数 < 4 时出现在最下方（隐藏不改变行数，删除才减）
        if (canAddVideo) {
            Row(
                Modifier
                    .fillMaxWidth()
                    // 整行可点（原来只有 40dp 的图标可点，用户报「触控区域太小」）；
                    // 48dp 与 FoldSection 标题行、Material 最小触控目标一致。
                    .heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.small)
                    .clickable { onAddState() }
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 前导量与上方各行的把手**对齐**：把手是 18dp 图标，后续 Text 有 8dp 前导；
                // 这里同样给 18dp + 8dp，否则「＋ 添加视频」会比上面的文件名更靠左（真机可见）。
                Spacer(Modifier.size(18.dp))
                Icon(
                    Icons.Default.Add,
                    contentDescription = "添加视频",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    "添加视频",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

/**
 * 行内设置行：左侧 72dp 标签列、右侧控件。
 *
 * 标签列固定宽度是为了让各行的控件左缘对齐（此前靠空格前缀凑，字体一变就散），
 * 但高度只给 `min`——字阶放大到 200% 时标签折行、行随之变高，不裁剪。
 */

/**
 * 「名称在左、控件在右」的行——全项目这一形态的唯一实现，检查页的托盘参数行也复用它
 * （`InspectionPage` 的 `ParamRow`），不要再另写一份。
 */
@Composable
internal fun SettingRow(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    // 标签列随字号等比变宽（上限 1.3x）：125%/150% 字阶下标签不折行，
    // 超过 1.5x 时会挤到右侧控件，但 200% 字阶下仍优于标签折行
    val labelWidth = 72.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    Row(
        modifier.fillMaxWidth().heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(labelWidth),
        )
        content()
    }
}

/** 行内图标钮：40dp 触控（行高上限），图标 18dp，主色仅在语义需要时使用。 */
@Composable
private fun RowIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(40.dp)) {
        // 禁用态自己降透明度：`tint` 是显式传入的，不随 M3 的 DisabledContentColor 走
        Icon(
            icon,
            contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = DISABLED_ICON_ALPHA),
            modifier = Modifier.size(18.dp),
        )
    }
}

/** 禁用图标透明度（M3 disabled 口径 38%）。 */
private const val DISABLED_ICON_ALPHA = 0.38f

/**
 * 隐藏行的文字/把手透明度。
 *
 * 只淡到 0.6（不是 [DISABLED_ICON_ALPHA] 那种「不可用」的 0.38）：隐藏行**仍可操作**
 * （点眼睛恢复、点垃圾桶删除），淡过头会被误读成禁用。视觉上要表达的是「这路当前不在画面里」。
 */
private const val HIDDEN_ROW_ALPHA = 0.6f

/** 分段设置行：宽屏标签与分段同行，窄屏（<380dp）标签在上、分段满宽。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> SegSettingRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    inline: Boolean,
    trailing: (@Composable () -> Unit)? = null,
    /**
     * 额外选项（步长的自定义值）：它的**宽度由权重插值**驱动 0→1，其余选项随权重变化同步滑移。
     * 不能用 `AnimatedVisibility(expandHorizontally)`——均分行里宽度是 `Row` 施加的，
     * 不是子项自身测量出来的，expand 动画对它无效（会瞬间出现）。
     */
    extraOption: Pair<T, String>? = null,
    /** 额外选项的展开进度 0..1（由调用侧动画驱动；0 时该项 0 宽且透明） */
    extraProgress: Float = 1f,
) {
    RecompositionProbe.hit("seg")
    val segments: @Composable (Modifier) -> Unit = { rowModifier ->
        // 全应用统一的选择器：独立 16dp 圆角胶囊、裸排、选中填 primaryContainer
        val all = if (extraOption != null) options + extraOption else options
        ChoicePillGroup(rowModifier) {
            all.forEach { (option, optionLabel) ->
                val isExtra = extraOption != null && option == extraOption.first
                ChoicePill(
                    label = optionLabel,
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    // 额外项从 0 宽长出来，其余项宽度被权重重算自然推挤（不是整行跳变）
                    weightFraction = if (isExtra) extraProgress.coerceIn(0f, 1f) else 1f,
                )
            }
        }
    }
    if (inline) {
        // 行间必须有纵向留白：胶囊高 40dp，而三行紧挨时 top/bottom 首尾相接
        // （实测 508/548/588 → 零间隙），成排读起来像「粘在一起的一整块」。
        // 用户真机横屏报障即此（竖屏同样存在，只是行少没注意）。
        SettingRow(label, Modifier.padding(vertical = 4.dp)) {
            segments(Modifier.weight(1f))
            trailing?.invoke()
        }
    } else {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                segments(Modifier.weight(1f))
                trailing?.invoke()
            }
        }
    }
}

/** 开关设置行：标签 + 灰字说明两行（说明是必要信息，不缩成行内副标）。 */
@Composable
private fun SwitchSetting(label: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            if (hint.isNotEmpty()) {
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        PanePlaySwitch(checked = checked, onCheckedChange = onChange)
    }
}

/**
 * 滑块设置行：第一层功能名(左) + 当前值(右)，第二层滑块（项目所有倍速设置共用此形态）。
 */
@Composable
private fun SliderSetting(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
) {
    RecompositionProbe.hit("slider")
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "(${formatSpeed(value)})",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 显示用名称（自定义名优先，回落「视频 N」）。原先是裸算序号，改名后统一走这里。 */
private fun videoLabel(video: CompareVideo): String = video.displayLabel()

private fun formatStepValue(value: Long): String = if (value >= 1_000L) "${value / 1_000L}s" else "${value}ms"

/**
 * 偏移值显示：`0ms` / `+30ms` / `−20ms`。
 *
 * 带符号是**判据不是装饰**：区间循环那行已经在用 `mm:ss` 时间格式，偏移若也写成裸数字，
 * 两种情况都读得通（「30ms」是提前还是延后？）。`+` = 延后（该路媒体位更靠后）、
 * `−` = 提前，与按钮的 contentDescription（延后/提前）严格同向。
 * 负号用 U+2212 而非 ASCII `-`：等宽字体下与 `+` 等宽，数字变化时不跳。
 */
private fun formatOffset(offsetMs: Long): String = when {
    offsetMs == 0L -> "0ms"
    offsetMs > 0L -> "+${offsetMs}ms"
    else -> "\u2212${-offsetMs}ms"
}

// formatTime 不合并：本文件只用于区间循环的起止（min:sec，够用），
// CompareScreen 那份要处理 Long.MAX_VALUE（未就绪）与大时长（带小时位）。
// 两者语义不同——合并会让面板出现无意义的“--:--”或占宽的小时位。
private fun formatDraftTime(value: Long): String {
    val totalSeconds = value.coerceAtLeast(0L) / 1_000L
    return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}

/**
 * [ControlDrawerPanel] 的参数契约：把 56 个平铺参数收成一个对象。
 * 这些参数几乎全部由 [CompareScreen] 原样透传；收成对象后，面板与工作区之间只有一份显式契约。
 */
// 参数契约对象以 @Immutable 声明：内容只在构造时定型，供 Compose 编译器按其 equals 判跳过。
@androidx.compose.runtime.Immutable
internal class ControlDrawerPanelArgs(
    val videos: List<CompareVideo>,
    val orderListVideos: List<CompareVideo> = videos,
    val canAddVideo: Boolean = false,
    val canHideVideo: Boolean = false,
    val canDeleteVideo: Boolean = false,
    val onMoveVideo: (fromSlot: Int, toSlot: Int) -> Unit = { _, _ -> },
    val onRenameVideo: (videoId: String, name: String) -> Unit = { _, _ -> },
    val onToggleHidden: (videoId: String) -> Unit = {},
    val onDeleteVideo: (videoId: String) -> Unit = {},
    val pendingVideoDeletes: Set<String> = emptySet(),
    val onUndoVideoDelete: (videoId: String) -> Unit = {},
    val onAddVideos: () -> Unit = {},
    val onRoleChange: (String, SourceRole) -> Unit,
    val stepMs: Long,
    val stepMode: StepMode,
    val stepFrames: Int,
    val referenceFrameRate: Float?,
    val playbackSpeed: Float,
    val onPlaybackSpeedChange: (Float) -> Unit,
    val holdSpeed: Float,
    val onHoldSpeedChange: (Float) -> Unit,
    val onStepModeChange: (StepMode) -> Unit,
    val displayMode: ComparisonDisplayMode,
    val onDisplayModeChange: (ComparisonDisplayMode) -> Unit,
    val resizeMode: Int,
    val onResizeModeChange: (Int) -> Unit,
    val offsetsMs: Map<String, Long>,
    val loopDraftStartMs: Long,
    val loopDraftEndMs: Long,
    val loopRanges: List<com.paneplay.session.LoopRange>,
    val activeLoopIndex: Int,
    val onStartLoopRecording: () -> Unit,
    val onToggleLoop: (Int) -> Unit,
    val onDeleteLoop: (Int) -> Unit,
    val onClearLoop: () -> Unit,
    val pendingLoopDeletes: List<com.paneplay.session.LoopRange> = emptyList(),
    val onUndoLoopDelete: (com.paneplay.session.LoopRange) -> Unit = {},
    val pendingLoopClearCount: Int,
    val onUndoLoopClear: () -> Unit,
    val sourceCount: Int = 0,
    val onUpdateLoop: (Int, com.paneplay.session.LoopRange) -> Unit = { _, _ -> },
    val panelMessage: String?,
    val panelMessageAction: String?,
    val panelMessageSection: PanelMessageSection? = null,
    val onPanelMessageAction: () -> Unit,
    val onStepChange: (Long) -> Unit,
    val onStepFramesChange: (Int) -> Unit,
    val onOffsetChange: (String, Long) -> Unit,
    val isVideoOverlayEnabled: Boolean,
    val onVideoOverlayEnabledChange: (Boolean) -> Unit,
    val performanceOverlayEnabled: Boolean,
    val onPerformanceOverlayEnabledChange: (Boolean) -> Unit,
    val isFrameOperationRunning: Boolean,
    val activeOperationMessage: String?,
    val modifier: Modifier = Modifier,
    val onClose: () -> Unit,
)

@androidx.compose.runtime.Composable
internal fun ControlDrawerPanel(args: ControlDrawerPanelArgs) {
    ControlDrawerPanel(
        videos = args.videos,
        orderListVideos = args.orderListVideos,
        canAddVideo = args.canAddVideo,
        canHideVideo = args.canHideVideo,
        canDeleteVideo = args.canDeleteVideo,
        onMoveVideo = args.onMoveVideo,
        onRenameVideo = args.onRenameVideo,
        onToggleHidden = args.onToggleHidden,
        onDeleteVideo = args.onDeleteVideo,
        pendingVideoDeletes = args.pendingVideoDeletes,
        onUndoVideoDelete = args.onUndoVideoDelete,
        onAddVideos = args.onAddVideos,
        onRoleChange = args.onRoleChange,
        stepMs = args.stepMs,
        stepMode = args.stepMode,
        stepFrames = args.stepFrames,
        referenceFrameRate = args.referenceFrameRate,
        playbackSpeed = args.playbackSpeed,
        onPlaybackSpeedChange = args.onPlaybackSpeedChange,
        holdSpeed = args.holdSpeed,
        onHoldSpeedChange = args.onHoldSpeedChange,
        onStepModeChange = args.onStepModeChange,
        displayMode = args.displayMode,
        onDisplayModeChange = args.onDisplayModeChange,
        resizeMode = args.resizeMode,
        onResizeModeChange = args.onResizeModeChange,
        offsetsMs = args.offsetsMs,
        loopDraftStartMs = args.loopDraftStartMs,
        loopDraftEndMs = args.loopDraftEndMs,
        loopRanges = args.loopRanges,
        activeLoopIndex = args.activeLoopIndex,
        onStartLoopRecording = args.onStartLoopRecording,
        onToggleLoop = args.onToggleLoop,
        onDeleteLoop = args.onDeleteLoop,
        onClearLoop = args.onClearLoop,
        pendingLoopDeletes = args.pendingLoopDeletes,
        onUndoLoopDelete = args.onUndoLoopDelete,
        pendingLoopClearCount = args.pendingLoopClearCount,
        onUndoLoopClear = args.onUndoLoopClear,
        sourceCount = args.sourceCount,
        onUpdateLoop = args.onUpdateLoop,
        panelMessage = args.panelMessage,
        panelMessageAction = args.panelMessageAction,
        panelMessageSection = args.panelMessageSection,
        onPanelMessageAction = args.onPanelMessageAction,
        onStepChange = args.onStepChange,
        onStepFramesChange = args.onStepFramesChange,
        onOffsetChange = args.onOffsetChange,
        isVideoOverlayEnabled = args.isVideoOverlayEnabled,
        onVideoOverlayEnabledChange = args.onVideoOverlayEnabledChange,
        performanceOverlayEnabled = args.performanceOverlayEnabled,
        onPerformanceOverlayEnabledChange = args.onPerformanceOverlayEnabledChange,
        isFrameOperationRunning = args.isFrameOperationRunning,
        activeOperationMessage = args.activeOperationMessage,
        modifier = args.modifier,
        onClose = args.onClose,
    )
}
