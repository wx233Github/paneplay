package com.example.videocompare.feature.compare

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import com.example.videocompare.ui.theme.rememberReducedMotion
import androidx.compose.ui.layout.layout
import com.example.videocompare.diagnostics.RecompositionProbe
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField



import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.videocompare.ui.theme.ChoicePillGroup
import com.example.videocompare.playback.FrameStepPolicy
import com.example.videocompare.playback.InspectionSettings
import com.example.videocompare.playback.PerformanceSessionState
import com.example.videocompare.playback.PlaybackTelemetry
import com.example.videocompare.playback.SourceRole
import com.example.videocompare.playback.StepMode
import com.example.videocompare.playback.SyncTelemetry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ControlDrawerPanel(
    videos: List<CompareVideo>,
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
    offsetsMs: Map<String, Long>,
    /** 循环草稿：起点/终点设完点「添加」入列表 */
    loopDraftStartMs: Long,
    loopDraftEndMs: Long,
    /** 多循环预设列表；激活态互斥，-1=未循环 */
    loopRanges: List<com.example.videocompare.session.LoopRange>,
    activeLoopIndex: Int,
    onSetLoopStart: () -> Unit,
    onSetLoopEnd: () -> Unit,
    onAddLoop: () -> Unit,
    onToggleLoop: (Int) -> Unit,
    onDeleteLoop: (Int) -> Unit,
    onClearLoop: () -> Unit,
    /** 单路/整体循环目标 + 备注编辑 */
    sourceCount: Int = 0,
    onUpdateLoop: (Int, com.example.videocompare.session.LoopRange) -> Unit = { _, _ -> },
    /** 循环区操作反馈：面板内嵌状态行（Snackbar 被 Sheet 遮挡不可用） */
    panelMessage: String?,
    panelMessageAction: String?,
    onPanelMessageAction: () -> Unit,
    onStepChange: (Long) -> Unit,
    /** 逐帧模式步进帧数变化 */
    onStepFramesChange: (Int) -> Unit,
    onOffsetChange: (String, Long) -> Unit,
    isVideoOverlayEnabled: Boolean,
    onVideoOverlayEnabledChange: (Boolean) -> Unit,
    performanceOverlayEnabled: Boolean,
    onPerformanceOverlayEnabledChange: (Boolean) -> Unit,
    /** 视频表面手势开关（全局偏好） */
    gestureSettings: com.example.videocompare.playback.GestureSettings = com.example.videocompare.playback.GestureSettings(),
    onGestureSettingsChange: (com.example.videocompare.playback.GestureSettings) -> Unit = {},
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
    var stepDraft by remember { mutableStateOf(stepMs.toString()) }
    RecompositionProbe.hit("panel")
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // 窄屏（<380dp）或大字号（≥1.3x）分段控件与标签同行会挤爆，
        // 退回「标签在上、控件满宽」；宽屏且正常字号才走行内布局
        val inline = maxWidth >= 380.dp && LocalDensity.current.fontScale < 1.3f
        // 折叠分组状态：可同时展开多个（默认只开「同步」）。属界面状态，不持久化。
        var expandedSections by remember { mutableStateOf(setOf(0)) }
        val reducedMotion = rememberReducedMotion()
        Column(
            Modifier
                .fillMaxWidth()
                // 面板滚动不用 LazyColumn：条目数少且每条都重，惰性只会让进出视口重测一整屏
                // （真机探针实测滑动期 panelLayout avg 10~17ms）。Column + verticalScroll
                // 只在首次/尺寸变化时测量，滚动本身只是平移。
                .verticalScroll(rememberScrollState())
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

            // ---------------------------------------------------------------- 同步
            FoldSection(
                title = "同步",
                icon = Icons.Default.Sync,
                desc = "以参考路（REF）为锚点，其余路按各自偏移对齐",
                expanded = 0 in expandedSections,
                onToggle = { expandedSections = expandedSections.toggle(0) },
            ) {
            SettingRow("参考路") {
                Text(
                    "视频 ${videos.firstOrNull { it.isReference }?.let(::videoNumber) ?: 1} · REF",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
            videos.filterNot { it.isReference }.forEach { video ->
                val offset = offsetsMs[video.id] ?: 0L
                SettingRow("视频 ${videoNumber(video)}") {
                    RowIconButton(Icons.Default.ChevronLeft, "提前 10ms") { onOffsetChange(video.id, offset - 10L) }
                    RowIconButton(Icons.Default.ChevronRight, "延后 10ms") { onOffsetChange(video.id, offset + 10L) }
                    RowIconButton(Icons.Default.Edit, "自定义偏移（手数毫秒）") {
                        offsetDraft = offset.toString()
                        customOffsetIndex = video.id
                    }
                }
            }
            // 区间循环（A-B）：旗标设起点/终点 → + 入列表 → 行内 Repeat 切换激活。
            // 命名：叫「区间循环」以区别工具栏的自动重播（autoReplay，播完回到片头）
            val draftSet = loopDraftStartMs >= 0L
            SettingRow("区间循环") {
                if (draftSet) {
                    Text(
                        formatTime(loopDraftStartMs) + " → " +
                            if (loopDraftEndMs > loopDraftStartMs) formatTime(loopDraftEndMs) else "--:--",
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
                RowIconButton(Icons.Default.Flag, "设循环起点为当前时间", onClick = onSetLoopStart)
                RowIconButton(Icons.Default.SportsScore, "设循环终点为当前时间", onClick = onSetLoopEnd)
                RowIconButton(Icons.Default.Add, "把当前区间加入列表", onClick = onAddLoop)
            }
            // 列表增删/反馈行只在局部做高度动画：根容器包全量内容会在滚动时拖累绘制
            Column(
                Modifier.fillMaxWidth().animateContentSize(
                    animationSpec = if (rememberReducedMotion()) snap() else tween(250),
                ),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                loopRanges.forEachIndexed { index, loop ->
                    val isActive = index == activeLoopIndex
                    var targetMenu by remember(loop) { mutableStateOf(false) }
                    val targetLabel = loop.target?.let { "视频 ${it.substringAfterLast('-').toIntOrNull()?.plus(1) ?: it}" } ?: "整体"
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 40.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${index + 1}. ${formatTime(loop.startMs)} → ${formatTime(loop.endMs)}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            // 目标路：整体 / 具体某路
                            Box {
                                TextButton(
                                    onClick = { targetMenu = true },
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                ) { Text(targetLabel, style = MaterialTheme.typography.labelSmall) }
                                DropdownMenu(expanded = targetMenu, onDismissRequest = { targetMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("整体（同步集合）") },
                                        onClick = { targetMenu = false; onUpdateLoop(index, loop.copy(target = null)) },
                                    )
                                    (0 until videos.size).forEach { i ->
                                        val sid = "video-$i"
                                        DropdownMenuItem(
                                            text = { Text("视频 ${i + 1}") },
                                            onClick = { targetMenu = false; onUpdateLoop(index, loop.copy(target = sid)) },
                                        )
                                    }
                                }
                            }
                            // 循环/停止同一颗键：激活态用主色着色表达，不用文字切换
                            RowIconButton(
                                Icons.Default.Repeat,
                                if (isActive) "停止该循环" else "循环该区间",
                                tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                onClick = { onToggleLoop(index) },
                            )
                            RowIconButton(Icons.Default.Close, "删除该预设", onClick = { onDeleteLoop(index) })
                            RowIconButton(Icons.Default.Edit, if (loop.note.isEmpty()) "添加循环备注" else "编辑循环备注") {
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
                // 反馈行回到最初版位置：同步区最下层（循环列表 + 清除行之后）。
                // 不放卡片之内是因为折叠卡是垂直顺序布局，插在列表中间一出现就把后续内容推下去。
                panelMessage?.let { message ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 40.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            message,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f).padding(start = 6.dp),
                        )
                        panelMessageAction?.let { actionLabel ->
                            TextButton(onClick = onPanelMessageAction) {
                                Text(actionLabel, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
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
                    options = preset.map { it to "${it} 帧" },
                    selected = stepFrames,
                    onSelect = { onStepFramesChange(it) },
                    inline = inline,
                    trailing = stepCustomButton,
                    extraOption = custom?.let { it to "${it} 帧" },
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

            // ---------------------------------------------------------------- 手势
            // 第四张卡：视频表面的触摸手势开关（形态照参考清单，逐项可关）
            FoldSection(
                title = "手势",
                icon = Icons.Default.TouchApp,
                desc = "视频画面上的触摸操作；关掉即完全让位给默认点击（显隐控制层）",
                expanded = 3 in expandedSections,
                onToggle = { expandedSections = expandedSections.toggle(3) },
            ) {
                SwitchSetting(
                    "音量手势",
                    hint = "右半屏上下滑动调该路音量",
                    checked = gestureSettings.volumeEnabled,
                    onChange = { onGestureSettingsChange(gestureSettings.copy(volumeEnabled = it)) },
                )
                SwitchSetting(
                    "亮度手势",
                    hint = "左半屏上下滑动调屏幕亮度",
                    checked = gestureSettings.brightnessEnabled,
                    onChange = { onGestureSettingsChange(gestureSettings.copy(brightnessEnabled = it)) },
                )
                SwitchSetting(
                    "记住亮度级别",
                    hint = "下次启动沿用亮度（默认不记，亮度是运行时工具）",
                    checked = gestureSettings.rememberBrightness,
                    onChange = { onGestureSettingsChange(gestureSettings.copy(rememberBrightness = it)) },
                )
                SwitchSetting(
                    "滑动可进退",
                    hint = "左右滑动控制进度",
                    checked = gestureSettings.seekEnabled,
                    onChange = { onGestureSettingsChange(gestureSettings.copy(seekEnabled = it)) },
                )
                SwitchSetting(
                    "双指缩放",
                    hint = "两根手指放大/缩小画面",
                    checked = gestureSettings.pinchZoomEnabled,
                    onChange = { onGestureSettingsChange(gestureSettings.copy(pinchZoomEnabled = it)) },
                )
                SwitchSetting(
                    "轻按两下可进退",
                    hint = "双击屏幕左右边缘快退/快进",
                    checked = gestureSettings.doubleTapSeekEnabled,
                    onChange = { onGestureSettingsChange(gestureSettings.copy(doubleTapSeekEnabled = it)) },
                )
                SettingRow("轻按两下的时间延迟") {
                    ChoicePillGroup(Modifier.weight(1f)) {
                        com.example.videocompare.playback.GestureSettings.doubleTapSeekOptionsSec.forEach { sec ->
                            ChoicePill(
                                "$sec 秒",
                                selected = gestureSettings.doubleTapSeekMs == sec * 1000L,
                                onClick = { onGestureSettingsChange(gestureSettings.copy(doubleTapSeekMs = sec * 1000L)) },
                            )
                        }
                    }
                }
                SwitchSetting(
                    "轻按两下可播放 / 暂停",
                    hint = "双击屏幕中央切换播放状态",
                    checked = gestureSettings.doubleTapPlayEnabled,
                    onChange = { onGestureSettingsChange(gestureSettings.copy(doubleTapPlayEnabled = it)) },
                )
            }
        }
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
            title = { Text("自定义偏移") },
            text = {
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
    Column(
        Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainer),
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

/**
 * 行内设置行：左侧 72dp 标签列、右侧控件。
 *
 * 标签列固定宽度是为了让各行的控件左缘对齐（此前靠空格前缀凑，字体一变就散），
 * 但高度只给 `min`——字阶放大到 200% 时标签折行、行随之变高，不裁剪。
 */
@Composable
private fun SettingRow(label: String, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    // 标签列随字号等比变宽（上限 1.3x）：125%/150% 字阶下标签不折行，
    // 超过 1.5x 时会挤到右侧控件，但 200% 字阶下仍优于标签折行
    val labelWidth = 72.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp),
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
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(18.dp))
    }
}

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
        SettingRow(label) {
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
        Switch(checked = checked, onCheckedChange = onChange)
    }
}


/**
 * 滑块设置行：第一层 功能名(左) + 当前值(右)，第二层滑块（项目所有倍速设置共用此形态）。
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

private fun videoNumber(video: CompareVideo): Int = video.id.substringAfterLast('-').toIntOrNull()?.plus(1) ?: 1

private fun formatOffset(value: Long): String = if (value >= 0L) "+${value}ms" else "${value}ms"
private fun formatStepValue(value: Long): String = if (value >= 1_000L) "${value / 1_000L}s" else "${value}ms"
private fun formatSpeed(value: Float): String = "%.1fx".format(value)

private fun formatTime(value: Long): String {
    val totalSeconds = value.coerceAtLeast(0L) / 1_000L
    return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
