package com.example.videocompare.feature.compare

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SettingsInputComponent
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.videocompare.media.VideoMetadataLabel
import com.example.videocompare.playback.BufferingStats
import com.example.videocompare.playback.FrameStepPolicy
import com.example.videocompare.playback.InspectionSettings
import com.example.videocompare.playback.PerformanceSessionState
import com.example.videocompare.playback.PlaybackTelemetry
import com.example.videocompare.playback.SourceRole
import com.example.videocompare.playback.StepMode
import com.example.videocompare.playback.SyncTelemetry

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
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
    liveComparisonMode: LiveComparisonMode,
    onLiveComparisonModeChange: (LiveComparisonMode) -> Unit,
    blinkIntervalMs: Long,
    onBlinkIntervalChange: (Long) -> Unit,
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

    Column(
        modifier.fillMaxWidth()
            // 面板滚动不用 LazyColumn：这里只有 5 个粗 item（一个 item 就是一整组，一屏重），
            // 惰性没有收益，反而条目进出视口就要重测一整屏——真机探针实测滑动期
            // panelLayout avg 10~17ms / max 38~45ms，单发就吃掉 120Hz 一帧的预算。
            // Column + verticalScroll 只在首次/尺寸变化时测量，滚动本身只是平移。
            .verticalScroll(rememberScrollState())
            // 布局耗时探针：滑动时组合不重跑（recomp 计数已证），但布局每帧都会跑。
            // 用来区分「Compose 测量/布局慢」与「绘制或 RenderThread 慢」。
            .layout { measurable, constraints ->
                val startedAt = System.nanoTime()
                val placeable = measurable.measure(constraints)
                RecompositionProbe.recordTime("panelLayout", System.nanoTime() - startedAt)
                layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
            }
            // 原 contentPadding(bottom = 12dp) 与容器 padding 合并到内容侧
            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 下面五个 run 块原为 LazyColumn 的 item{}（惰性收益为零，改普通块后测量一次到位）
        run {
            // 标题随内容滚动（拍板：不固定，回到旧行为）
            Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("控制面板", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Box(
                    // 48dp = Material 最小触控目标（原 40dp 偏小）
                    Modifier.size(48.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp))
                        .clickable { onClose() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(androidx.compose.material.icons.Icons.Default.Close, "关闭控制面板", modifier = Modifier.size(20.dp))
                }
            }
        }
        run {
            if (isFrameOperationRunning || activeOperationMessage != null) {
                Text(activeOperationMessage ?: "正在处理当前帧…", style = MaterialTheme.typography.labelMedium)
            }
        }
        run {
        DrawerGroup(Icons.Default.Sync, "同步", desc = "以参考路（REF）为锚点，其余路按各自偏移对齐") {
            SettingInlineRow(
                label = "参考路",
                hint = "逻辑时间轴锚点",
                value = "视频 ${videos.firstOrNull { it.isReference }?.let(::videoNumber) ?: 1} · REF",
            )
            videos.filterNot { it.isReference }.forEach { video ->
                val offset = offsetsMs[video.id] ?: 0L
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
                        Text("视频 ${videoNumber(video)} 偏移", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            " ${formatOffset(offset)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    IconButton(onClick = { onOffsetChange(video.id, offset - 10L) }) {
                        Icon(Icons.Default.ChevronLeft, "提前 10ms", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onOffsetChange(video.id, offset + 10L) }) {
                        Icon(Icons.Default.ChevronRight, "延后 10ms", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                    DrawerIconAction(Icons.Default.Edit, "自定义偏移（手数毫秒）") {
                        offsetDraft = offset.toString()
                        customOffsetIndex = video.id
                    }
                }
            }
            // 区间循环（A-B）：手动进入/退出（拍板）。旗标设起点/终点 → + 入列表 → 行内 Repeat 切换激活。
            // 操作反馈走面板内嵌状态行（panelMessage）：Snackbar 会被 BottomSheet 盖住，不可用
            // 命名：叫「区间循环」以区别工具栏的「自动重播」（autoReplay，播完回到片头），
            // 两者都叫「视频循环」时一个名字指两个功能。
            val draftSet = loopDraftStartMs >= 0L
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text("区间循环", style = MaterialTheme.typography.bodyMedium)
                    if (draftSet) {
                        Text(
                            "  ${formatTime(loopDraftStartMs)} → " + if (loopDraftEndMs > loopDraftStartMs) formatTime(loopDraftEndMs) else "--:--",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = FontFamily.Monospace,
                        )
                    } else {
                        // 空态：淡色波浪占位（不再用「未设置」文字）
                        Icon(
                            Icons.Default.Waves,
                            contentDescription = "未设置循环",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.padding(start = 8.dp).size(18.dp),
                        )
                    }
                }
                LoopIconButton(Icons.Default.Flag, "设循环起点为当前时间", onClick = onSetLoopStart)
                LoopIconButton(Icons.Default.SportsScore, "设循环终点为当前时间", onClick = onSetLoopEnd)
                LoopIconButton(Icons.Default.Add, "把当前区间加入列表", onClick = onAddLoop)
            }
            // 列表增删/反馈行出现只在局部做高度动画：根容器包全量内容会在滚动时
            // 拖累绘制（面板长列表非 lazy，测量比较每帧发生，真机掉帧实锤）
            Column(
                Modifier.fillMaxWidth().animateContentSize(
                    animationSpec = if (rememberReducedMotion()) snap() else tween(250),
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
            loopRanges.forEachIndexed { index, loop ->
                val isActive = index == activeLoopIndex
                var targetMenu by remember(loop) { mutableStateOf(false) }
                val targetLabel = loop.target?.let { "视频 ${it.substringAfterLast('-').toIntOrNull()?.plus(1) ?: it}" } ?: "整体"
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${index + 1}. ${formatTime(loop.startMs)} → ${formatTime(loop.endMs)}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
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
                        // 循环/停止同一颗键：激活态用主色着色表达，不再用文字切换
                        LoopIconButton(
                            Icons.Default.Repeat,
                            if (isActive) "停止该循环" else "循环该区间",
                            onClick = { onToggleLoop(index) },
                            tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LoopIconButton(Icons.Default.Close, "删除该预设", onClick = { onDeleteLoop(index) })
                    }
                    // 循环备注（拖动/输入即存，经 onUpdateLoop 写回会话）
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
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        " 清除全部预设并退出循环",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    LoopIconButton(Icons.Default.DeleteSweep, "清除全部预设并退出循环", onClick = onClearLoop)
                }
            }
            panelMessage?.let { message ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        message,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).padding(start = 6.dp),
                    )
                    panelMessageAction?.let { actionLabel ->
                        TextButton(onClick = onPanelMessageAction) { Text(actionLabel) }
                    }
                }
            }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
                    Text("同步恢复", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        " 全部路重新对齐到逻辑位置",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        // 窄屏（320dp）下这行会与按钮互相压住：提示文字必须可截断
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                // 按钮文案与上方分组标题、工具栏的恢复图标三者别重名：分组叫「同步」，
                // 动作叫「恢复对齐」
                OutlinedButton(onClick = onSyncRestore) { Text("恢复对齐") }
            }
        }

        }
        run {
        DrawerGroup(Icons.Default.Tune, "播放与显示") {
            DrawerSegRow(
                label = "布局",
                options = ComparisonDisplayMode.entries.map { it to it.label },
                selected = displayMode,
                onSelect = onDisplayModeChange,
            )
            DrawerSegRow(
                label = "播放方式",
                options = LiveComparisonMode.entries.map { it to it.label },
                selected = liveComparisonMode,
                onSelect = onLiveComparisonModeChange,
                // 闪烁只在恰好 2 路时生效（画面交替），非 2 路直接禁用避免静默无效
                optionEnabled = { it != LiveComparisonMode.BLINK || videos.size == 2 },
            )
            if (liveComparisonMode == LiveComparisonMode.BLINK) {
                if (videos.size == 2) {
                    DrawerSegRow(
                        label = "闪烁频率",
                        options = listOf(250L, 500L, 1_000L).map { it to "${it}ms" },
                        selected = blinkIntervalMs,
                        onSelect = onBlinkIntervalChange,
                    )
                } else {
                    Text(
                        "闪烁仅支持 2 路对比，当前 ${videos.size} 路",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            DrawerSegRow(
                label = "步进模式",
                options = listOf(StepMode.TIME to "时间", StepMode.FRAME to "逐帧"),
                selected = stepMode,
                onSelect = onStepModeChange,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (stepMode == StepMode.TIME) {
                    DrawerSegRow(
                        label = "步长",
                        options = InspectionSettings.stepTimeOptionsMs.map { it to formatStepValue(it) },
                        selected = stepMs,
                        onSelect = { onStepChange(it) },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    DrawerSegRow(
                        label = "步长",
                        options = InspectionSettings.stepFrameOptions.map { it to "${it} 帧" },
                        selected = stepFrames,
                        onSelect = { onStepFramesChange(it) },
                        modifier = Modifier.weight(1f),
                    )
                }
                IconButton(
                    onClick = {
                        stepDraft = if (stepMode == StepMode.TIME) (stepMs / 1_000L).toString() else stepFrames.toString()
                        customStepVisible = true
                    },
                ) {
                    Icon(Icons.Default.MoreHoriz, "自定义步长")
                }
            }
            // 播放速度：两层（功能名+当前值 | 滑块），统一个位数滑块样式
            DrawerSliderRow(
                label = "速度",
                value = playbackSpeed,
                onValueChange = onPlaybackSpeedChange,
                valueRange = 0.5f..2f,
                steps = 2,
            )
            // 长按快进速度：前进变速倍率，后退回看跳幅
            DrawerSliderRow(
                label = "长按快进速度",
                value = holdSpeed,
                onValueChange = onHoldSpeedChange,
                valueRange = 2f..8f,
                steps = 5,
            )
        }

        }
        run {
        DrawerGroup(Icons.Default.Visibility, "画面覆盖", desc = "关闭只隐藏覆盖层，不改变画面尺寸与网格位置") {
            DrawerSwitchRow("视频标识与参数", hint = "角色、分辨率、编码", checked = isVideoOverlayEnabled, onChange = onVideoOverlayEnabledChange)
            DrawerSwitchRow("性能覆盖", hint = "fps 与漂移", checked = performanceOverlayEnabled, onChange = onPerformanceOverlayEnabledChange)
            DrawerSwitchRow("缓冲统计", hint = "重缓冲次数与时长", checked = bufferDetailsVisible, onChange = { bufferDetailsVisible = it })
            if (bufferDetailsVisible) {
                videos.forEach { video ->
                    val stats = bufferingStats[video.id]
                    val count = stats?.count ?: 0
                    val seconds = stats?.totalSeconds ?: 0L
                    DrawerStatRow("${videoLabel(video)} · ${metadataLabel(video)}", if (count > 0) "$count 次 / ${seconds}s" else "READY · 缓冲 0 次")
                }
            }
        }

        }
        run {
            // 重置统计：重置的是全局性能/缓冲遥测，不限于当前显示哪几个覆盖层，
            // 因此不属于「画面覆盖」分组（放在组内会让它看起来只重置覆盖层）
            Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "重置统计",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DrawerAction("重置", onClick = onResetPerformance, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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

@Composable
private fun DrawerGroup(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    desc: String = "",
    content: @Composable () -> Unit,
) {
    RecompositionProbe.hit("group")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 6.dp))
        }
        if (desc.isNotEmpty()) {
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        content()
    }
}

@Composable
private fun DrawerAction(
    label: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    TextButton(onClick = onClick) { Text(label, color = tint) }
}

/** 行内图标钮：与文字钮同高（48dp 触控），用于把「自定义」这类列压窄。 */
@Composable
private fun DrawerIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        Icon(icon, contentDescription, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
    }
}

/** 循环区行内图标钮：统一小尺寸（图标 16dp），保持 40dp 最小触控目标。 */
@Composable
private fun LoopIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(16.dp))
    }
}

/** 基准同步组 inline 行：标签+灰字提示一行靠左，值/操作靠右。 */
@Composable
private fun SettingInlineRow(label: String, hint: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(" $hint", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> DrawerSegRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    optionEnabled: ((T) -> Boolean)? = null,
    modifier: Modifier = Modifier,
) {
    RecompositionProbe.hit("seg")
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (option, optionLabel) ->
                SegmentedButton(
                    selected = option == selected,
                    enabled = optionEnabled?.invoke(option) != false,
                    onClick = { onSelect(option) },
                    // 选中态不显示默认勾图标（用户拍板：全应用选中态去勾）
                    icon = { },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                ) { Text(optionLabel, style = MaterialTheme.typography.bodySmall, maxLines = 1) }
            }
        }
    }
}

@Composable
private fun DrawerSwitchRow(label: String, hint: String = "", checked: Boolean, onChange: (Boolean) -> Unit) {
    // heightIn 而非 height：48dp 是下限不是上限——200% 字阶下固定 48dp 会把
    // 提示行裁掉一半（离线图 panel-font200.png 坐实）
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 4.dp),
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
private fun DrawerStatRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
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

/**
 * 倍数/速度配置统一两层样式：第一层 功能名(左)+当前值(右)，第二层 滑块。
 * 项目所有「倍速」设置共用此形态（AGENTS：统一倍数功能样式）。
 */
@Composable
private fun DrawerSliderRow(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
) {
    RecompositionProbe.hit("slider")
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun formatTime(value: Long): String {
    val totalSeconds = value.coerceAtLeast(0L) / 1_000L
    return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
