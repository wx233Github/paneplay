package com.example.videocompare.feature.compare

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.SettingsInputComponent
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.clip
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
    audioSource: String,
    audioVolumePercent: Long,
    stepMs: Long,
    stepMode: StepMode,
    referenceFrameRate: Float?,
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
    onAudioSourceChange: (String) -> Unit,
    onAudioVolumeChange: (Long) -> Unit,
    onStepChange: (Long) -> Unit,
    onReferenceSourceChange: (String) -> Unit,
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
        DrawerGroup(Icons.Default.Sync, "同步") {
            DrawerChoiceRow(
                label = "参考路",
                value = videos.firstOrNull { it.isReference }?.let(::videoLabel) ?: "视频 1",
                options = videos.map { it.id to videoLabel(it) },
                onSelect = onReferenceSourceChange,
            )
            videos.filterNot { it.isReference }.forEach { video ->
                val offset = offsetsMs[video.id] ?: 0L
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${videoLabel(video)} · ${formatOffset(offset)}",
                        Modifier.weight(1f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        DrawerAction("提前100") { onOffsetChange(video.id, offset - 100L) }
                        DrawerAction("延后100") { onOffsetChange(video.id, offset + 100L) }
                        DrawerAction("自定义") {
                            offsetDraft = offset.toString()
                            customOffsetIndex = video.id
                        }
                    }
                }
            }
            val loopValue = when {
                loopStartMs >= 0L && loopEndMs > loopStartMs -> "${formatTime(loopStartMs)} → ${formatTime(loopEndMs)}"
                loopStartMs >= 0L -> "起点 ${formatTime(loopStartMs)}"
                else -> "未设置"
            }
            Text("循环播放", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            Text(loopValue, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = FontFamily.Monospace)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DrawerAction("设起点", selected = loopStartMs >= 0L, onClick = onSetLoopStart)
                DrawerAction("设终点", selected = loopEndMs > loopStartMs && loopStartMs >= 0L, onClick = onSetLoopEnd)
                DrawerAction("清除", onClick = onClearLoop)
            }
        }

        DrawerGroup(Icons.Default.Tune, "播放与画面") {
            DrawerChoiceRow(
                label = "显示布局",
                value = displayMode.label,
                options = ComparisonDisplayMode.entries.map { it to it.label },
                onSelect = onDisplayModeChange,
            )
            DrawerChoiceRow(
                label = "比较方式",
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

        DrawerGroup(Icons.Default.Visibility, "画面覆盖") {
            DrawerSwitchRow("视频标识与参数", isVideoOverlayEnabled, onVideoOverlayEnabledChange)
            DrawerSwitchRow("性能覆盖", performanceOverlayEnabled, onPerformanceOverlayEnabledChange)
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

        DrawerGroup(Icons.Default.Headphones, "音频") {
            DrawerChoiceRow(
                label = "监听音频源",
                value = videos.firstOrNull { it.id == audioSource }?.let(::videoLabel) ?: "视频 1",
                options = videos.map { it.id to videoLabel(it) },
                onSelect = onAudioSourceChange,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("音量 $audioVolumePercent%", Modifier.weight(1f), fontSize = 11.sp)
                Slider(
                    value = audioVolumePercent.toFloat(),
                    onValueChange = { onAudioVolumeChange(it.toLong()) },
                    valueRange = 0f..100f,
                    modifier = Modifier.width(140.dp),
                )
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
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        content()
    }
}

@Composable
private fun DrawerAction(label: String, selected: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .height(36.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(if (selected) 999.dp else 6.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
            .border(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(if (selected) 999.dp else 6.dp))
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun <T> DrawerChoiceRow(
    label: String,
    value: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(
                Modifier.height(36.dp).clip(RoundedCornerShape(7.dp)).clickable { expanded = true }.padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(value, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(" ▾", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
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
}

@Composable
private fun DrawerSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 13.sp)
        Box(
            Modifier.size(48.dp).clickable { onChange(!checked) },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.width(36.dp).height(20.dp).clip(RoundedCornerShape(999.dp)).background(
                    if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                ).border(1.dp, if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(999.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 3.dp),
                    horizontalArrangement = if (checked) Arrangement.End else Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(14.dp).clip(RoundedCornerShape(999.dp)).background(if (checked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.outline))
                }
            }
        }
    }
}

@Composable
private fun DrawerStatRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
    }
}

private fun videoLabel(video: CompareVideo): String {
    val number = video.id.substringAfterLast('-').toIntOrNull()?.plus(1) ?: 1
    return "视频 $number · ${if (video.isReference) "参考" else video.role.label}"
}

private fun metadataLabel(video: CompareVideo): String = video.metadata?.let {
    "${it.width}×${it.height} · ${VideoMetadataLabel.format(it.width, it.height, it.mimeType, it.frameRate, it.bitrateBps)}"
} ?: "媒体信息未知"

private fun formatOffset(value: Long): String = if (value >= 0L) "+${value}ms" else "${value}ms"
private fun formatStepValue(value: Long): String = if (value >= 1_000L) "${value / 1_000L}s" else "${value}ms"
private fun formatTime(value: Long): String {
    val totalSeconds = value.coerceAtLeast(0L) / 1_000L
    return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
