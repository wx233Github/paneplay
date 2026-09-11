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
import androidx.compose.material.icons.filled.Repeat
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import com.example.videocompare.media.VideoMetadataLabel
import com.example.videocompare.playback.BufferingStats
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
    onSyncRestore: () -> Unit,
    onStepChange: (Long) -> Unit,
    /** 逐帧模式步进帧数变化 */
    onStepFramesChange: (Int) -> Unit,
    onOffsetChange: (String, Long) -> Unit,
    bufferingStats: Map<String, BufferingStats>,
    onResetPerformance: () -> Unit,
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
    var bufferDetailsVisible by remember { mutableStateOf(false) }
    var offsetDraft by remember { mutableStateOf("") }
    var stepDraft by remember { mutableStateOf(stepMs.toString()) }
    RecompositionProbe.hit("panel")
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // 窄屏（<380dp）或大字号（≥1.3x）分段控件与标签同行会挤爆，
        // 退回「标签在上、控件满宽」；宽屏且正常字号才走行内布局
        val inline = maxWidth >= 380.dp && LocalDensity.current.fontScale < 1.3f
        // 折叠分组状态：可同时展开多个（默认只开「同步」）。属界面状态，不持久化。
        var expandedSections by remember { mutableStateOf(setOf(0)) }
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
                    Text(
                        formatOffset(offset),
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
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
                        }
                        // 循环备注（输入即存，经 onUpdateLoop 写回会话）
                        OutlinedTextField(
                            value = loop.note,
                            onValueChange = { onUpdateLoop(index, loop.copy(note = it)) },
                            placeholder = { Text("循环备注", style = MaterialTheme.typography.bodySmall) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth(),
                        )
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
                panelMessage?.let { message ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            message,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        panelMessageAction?.let { actionLabel ->
                            TextButton(onClick = onPanelMessageAction) {
                                Text(actionLabel, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
            // 这一行原先左侧写「同步恢复」、右侧按钮写「恢复对齐」——两处说同一件事。
            // 改成左侧给范围说明、右侧给动作。
            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "全部路重新对齐到逻辑位置",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = onSyncRestore,
                    contentPadding = PaddingValues(horizontal = 14.dp),
                ) { Text("恢复对齐", style = MaterialTheme.typography.labelLarge) }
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
            if (stepMode == StepMode.TIME) {
                SegSettingRow(
                    label = "步长",
                    options = InspectionSettings.stepTimeOptionsMs.map { it to formatStepValue(it) },
                    selected = stepMs,
                    onSelect = { onStepChange(it) },
                    inline = inline,
                    trailing = stepCustomButton,
                )
            } else {
                SegSettingRow(
                    label = "步长",
                    options = InspectionSettings.stepFrameOptions.map { it to "${it} 帧" },
                    selected = stepFrames,
                    onSelect = { onStepFramesChange(it) },
                    inline = inline,
                    trailing = stepCustomButton,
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
                title = "覆盖与统计",
                icon = Icons.Default.Visibility,
                desc = "关闭只隐藏覆盖层，不改变画面尺寸与网格位置",
                expanded = 2 in expandedSections,
                onToggle = { expandedSections = expandedSections.toggle(2) },
            ) {
            SwitchSetting("视频标识与参数", hint = "角色、分辨率、编码", checked = isVideoOverlayEnabled, onChange = onVideoOverlayEnabledChange)
            SwitchSetting("性能覆盖", hint = "fps 与漂移", checked = performanceOverlayEnabled, onChange = onPerformanceOverlayEnabledChange)
            SwitchSetting("缓冲统计", hint = "重缓冲次数与时长", checked = bufferDetailsVisible, onChange = { bufferDetailsVisible = it })
            if (bufferDetailsVisible) {
                videos.forEach { video ->
                    val stats = bufferingStats[video.id]
                    val count = stats?.count ?: 0
                    val seconds = stats?.totalSeconds ?: 0L
                    StatRow("${videoLabel(video)} · ${metadataLabel(video)}", if (count > 0) "$count 次 / ${seconds}s" else "READY · 缓冲 0 次")
                }
            }
            // 重置统计：重置的是全局性能/缓冲遥测，不属「画面覆盖」分组（放组内会让人以为只重置覆盖层），
            // 因此放到面板末尾独立一行
            // 同样去重：「重置统计」与按钮「重置」是一回事，左侧改给说明
            Row(
                Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "性能与缓冲统计",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onResetPerformance) {
                    Text("重置", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            }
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
) {
    RecompositionProbe.hit("seg")
    val segments: @Composable (Modifier) -> Unit = { rowModifier ->
        SingleChoiceSegmentedButtonRow(rowModifier) {
            options.forEachIndexed { index, (option, optionLabel) ->
                SegmentedButton(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    // 选中态不显示默认勾图标（用户拍板：全应用选中态去勾）
                    icon = { },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                ) { Text(optionLabel, style = MaterialTheme.typography.bodySmall, maxLines = 1) }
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

@Composable
private fun StatRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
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

private fun videoLabel(video: CompareVideo): String {
    val number = videoNumber(video)
    return "视频 $number" + when (video.role) {
        SourceRole.REF -> " · 参考"
        SourceRole.UNASSIGNED -> ""
        else -> " · ${video.role.label}"
    }
}

private fun metadataLabel(video: CompareVideo): String {
    val metadata = video.metadata ?: return "媒体信息未知"
    // 元数据部分读取失败（0×0）与完全缺失同样视为未知，不显示误导性 0×0
    if (metadata.width <= 0 || metadata.height <= 0) return "媒体信息未知"
    return "${metadata.width}×${metadata.height} · ${VideoMetadataLabel.format(metadata.width, metadata.height, metadata.mimeType, metadata.frameRate, metadata.bitrateBps)}"
}

private fun formatOffset(value: Long): String = if (value >= 0L) "+${value}ms" else "${value}ms"
private fun formatStepValue(value: Long): String = if (value >= 1_000L) "${value / 1_000L}s" else "${value}ms"
private fun formatSpeed(value: Float): String = "%.1fx".format(value)

private fun formatTime(value: Long): String {
    val totalSeconds = value.coerceAtLeast(0L) / 1_000L
    return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
