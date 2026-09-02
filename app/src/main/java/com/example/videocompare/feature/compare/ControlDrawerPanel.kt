package com.example.videocompare.feature.compare

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.SettingsInputComponent
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
    referenceFrameRate: Float?,
    playbackSpeed: Float,
    onPlaybackSpeedChange: (Float) -> Unit,
    onStepModeChange: (StepMode) -> Unit,
    liveComparisonMode: LiveComparisonMode,
    onLiveComparisonModeChange: (LiveComparisonMode) -> Unit,
    blinkIntervalMs: Long,
    onBlinkIntervalChange: (Long) -> Unit,
    displayMode: ComparisonDisplayMode,
    onDisplayModeChange: (ComparisonDisplayMode) -> Unit,
    offsetsMs: Map<String, Long>,
    loopStartMs: Long,
    loopEndMs: Long,
    onSetLoopStart: () -> Unit,
    onSetLoopEnd: () -> Unit,
    onClearLoop: () -> Unit,
    onSyncRestore: () -> Unit,
    onStepChange: (Long) -> Unit,
    onOffsetChange: (String, Long) -> Unit,
    performanceStates: Map<String, PerformanceSessionState>,
    bufferingStats: Map<String, BufferingStats>,
    playbackTelemetry: Map<String, PlaybackTelemetry>,
    onResetPerformance: () -> Unit,
    isVideoOverlayEnabled: Boolean,
    onVideoOverlayEnabledChange: (Boolean) -> Unit,
    performanceOverlayEnabled: Boolean,
    onPerformanceOverlayEnabledChange: (Boolean) -> Unit,
    isFrameOperationRunning: Boolean,
    activeOperationMessage: String?,
) {
    var customOffsetIndex by remember { mutableStateOf<String?>(null) }
    var customStepVisible by remember { mutableStateOf(false) }
    var bufferDetailsVisible by remember { mutableStateOf(false) }
    var offsetDraft by remember { mutableStateOf("") }
    var stepDraft by remember { mutableStateOf(stepMs.toString()) }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (isFrameOperationRunning || activeOperationMessage != null) {
            Text(activeOperationMessage ?: "正在处理当前帧…", style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp))
        }
        DrawerGroup(Icons.Default.Sync, "同步", desc = "以参考路（REF）为锚点，其余路按各自偏移对齐") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("参考路", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("逻辑时间轴锚点", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    "视频 ${videos.firstOrNull { it.isReference }?.let(::videoNumber) ?: 1} · REF",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            videos.filterNot { it.isReference }.forEach { video ->
                val offset = offsetsMs[video.id] ?: 0L
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("视频 ${videoNumber(video)} 偏移", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(formatOffset(offset), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = FontFamily.Monospace)
                    }
                    IconButton(onClick = { onOffsetChange(video.id, offset - 100L) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.ChevronLeft, "提前 100ms", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onOffsetChange(video.id, offset + 100L) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.ChevronRight, "延后 100ms", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                    DrawerAction("自定义") {
                        offsetDraft = offset.toString()
                        customOffsetIndex = video.id
                    }
                }
            }
            val loopValue = when {
                loopStartMs >= 0L && loopEndMs > loopStartMs -> "${formatTime(loopStartMs)} → ${formatTime(loopEndMs)}"
                loopStartMs >= 0L -> "起点 ${formatTime(loopStartMs)}"
                else -> "未设置"
            }
            Text("A-B 循环", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            Text(loopValue, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = FontFamily.Monospace)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DrawerAction("设起点", selected = loopStartMs >= 0L, onClick = onSetLoopStart)
                DrawerAction("设终点", selected = loopEndMs > loopStartMs && loopStartMs >= 0L, onClick = onSetLoopEnd)
                DrawerAction("清除", onClick = onClearLoop)
            }
            Text("同步恢复", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            Text("全部路重新对齐到逻辑位置", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            DrawerAction("同步恢复", onClick = onSyncRestore)
        }

        DrawerGroup(Icons.Default.Tune, "播放与显示") {
            DrawerChoiceRow(
                label = "显示布局",
                value = displayMode.label,
                options = ComparisonDisplayMode.entries.map { it to it.label },
                onSelect = onDisplayModeChange,
            )
            DrawerChoiceRow(
                label = "播放方式",
                value = liveComparisonMode.label,
                options = LiveComparisonMode.entries.map { it to it.label },
                onSelect = onLiveComparisonModeChange,
            )
            if (liveComparisonMode == LiveComparisonMode.BLINK) {
                DrawerChoiceRow(
                    label = "闪烁频率",
                    value = "${blinkIntervalMs}ms",
                    options = listOf(300L, 500L, 800L, 1_200L).map { it to "${it}ms" },
                    onSelect = onBlinkIntervalChange,
                )
            }
            DrawerChoiceRow(
                label = "播放速度",
                value = formatSpeed(playbackSpeed),
                options = listOf(0.5f, 1f, 2f).map { it to formatSpeed(it) },
                onSelect = onPlaybackSpeedChange,
            )
            val stepLabel = if (stepMode == StepMode.FRAME) {
                "逐帧${referenceFrameRate?.let { " · ${it.toInt()}fps" }.orEmpty()}"
            } else {
                "时间 · ${formatStepValue(stepMs)}"
            }
            DrawerChoiceRow(
                label = "步进",
                value = stepLabel,
                options = listOf(StepMode.TIME to "时间模式", StepMode.FRAME to "逐帧模式"),
                onSelect = onStepModeChange,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                InspectionSettings.stepOptionsMs.forEach { option ->
                    DrawerAction(
                        formatStepValue(option),
                        selected = stepMode == StepMode.TIME && stepMs == option,
                        onClick = { onStepChange(option) },
                    )
                }
                DrawerAction("自定义", onClick = { stepDraft = stepMs.toString(); customStepVisible = true })
            }
        }

        DrawerGroup(Icons.Default.Visibility, "画面覆盖", desc = "关闭只隐藏覆盖层，不改变画面尺寸与网格位置") {
            DrawerSwitchRow("视频标识与参数", hint = "角色、分辨率、编码", checked = isVideoOverlayEnabled, onChange = onVideoOverlayEnabledChange)
            DrawerSwitchRow("性能覆盖", hint = "fps 与漂移", checked = performanceOverlayEnabled, onChange = onPerformanceOverlayEnabledChange)
            DrawerAction(if (bufferDetailsVisible) "收起缓冲统计" else "缓冲统计 · ${videos.size} 路", onClick = { bufferDetailsVisible = !bufferDetailsVisible })
            if (bufferDetailsVisible) {
                videos.forEach { video ->
                    val stats = bufferingStats[video.id]
                    val count = stats?.count ?: 0
                    val seconds = stats?.totalSeconds ?: 0L
                    DrawerStatRow("${videoLabel(video)} · ${metadataLabel(video)}", if (count > 0) "$count 次 / ${seconds}s" else "READY · 缓冲 0 次")
                }
                DrawerAction("重置统计", onClick = onResetPerformance)
            }
        }

    }

    customOffsetIndex?.let { videoId ->
        AlertDialog(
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
            onDismissRequest = { customStepVisible = false },
            title = { Text("自定义步长") },
            text = {
                OutlinedTextField(
                    value = stepDraft,
                    onValueChange = { stepDraft = it },
                    label = { Text("毫秒") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    stepDraft.toLongOrNull()?.takeIf { it > 0 }?.let(onStepChange)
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
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp))
        }
        if (desc.isNotEmpty()) {
            Text(desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        content()
    }
}

@Composable
private fun DrawerAction(label: String, selected: Boolean = false, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> DrawerChoiceRow(
    label: String,
    value: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded },
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = {},
                readOnly = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .height(48.dp),
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { (option, optionLabel) ->
                    DropdownMenuItem(
                        text = { Text(optionLabel, fontSize = 13.sp) },
                        onClick = { onSelect(option); expanded = false },
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerSwitchRow(label: String, hint: String = "", checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 13.sp)
            if (hint.isNotEmpty()) {
                Text(hint, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun DrawerStatRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
    }
}

private fun videoNumber(video: CompareVideo): Int = video.id.substringAfterLast('-').toIntOrNull()?.plus(1) ?: 1

private fun videoLabel(video: CompareVideo): String {
    val number = videoNumber(video)
    return "视频 $number · ${if (video.isReference) "参考" else video.role.label}"
}

private fun metadataLabel(video: CompareVideo): String = video.metadata?.let {
    "${it.width}×${it.height} · ${VideoMetadataLabel.format(it.width, it.height, it.mimeType, it.frameRate, it.bitrateBps)}"
} ?: "媒体信息未知"

private fun formatOffset(value: Long): String = if (value >= 0L) "+${value}ms" else "${value}ms"
private fun formatStepValue(value: Long): String = if (value >= 1_000L) "${value / 1_000L}s" else "${value}ms"
private fun formatSpeed(value: Float): String = "%.1fx".format(value)
private fun formatTime(value: Long): String {
    val totalSeconds = value.coerceAtLeast(0L) / 1_000L
    return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
