package com.example.videocompare.feature.compare

import android.graphics.RectF
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.example.videocompare.ui.theme.Spacing
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.videocompare.export.ObservationMetricSnapshot
import com.example.videocompare.playback.PerformanceSessionState
import com.example.videocompare.playback.PlaybackTelemetry
import com.example.videocompare.playback.SourceRole
import com.example.videocompare.playback.SyncTelemetry

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InspectionPage(
    modifier: Modifier,
    videos: List<CompareVideo>,
    isPlaying: Boolean,
    isSeeking: Boolean,
    displayMode: ComparisonDisplayMode,
    inspectionMode: InspectionMode,
    onInspectionModeChange: (InspectionMode) -> Unit,
    blinkIntervalMs: Long,
    onBlinkIntervalChange: (Long) -> Unit,
    wipePosition: Long,
    isVideoOverlayEnabled: Boolean,
    performanceOverlayEnabled: Boolean,
    performanceStates: Map<String, PerformanceSessionState>,
    readyStates: Map<String, Boolean>,
    playbackTelemetry: Map<String, PlaybackTelemetry>,
    syncTelemetry: Map<String, SyncTelemetry>,
    blockedStates: Map<String, String>,
    offsetsMs: Map<String, Long>,
    onReferenceSourceChange: (String) -> Unit,
    onRoleChange: (String, SourceRole) -> Unit,
    onOffsetChange: (String, Long) -> Unit,
    analysisTargetSource: String?,
    onAnalysisTargetChange: (String) -> Unit,
    roiRect: RectF?,
    isRoiMode: Boolean,
    onRoiModeChange: (Boolean) -> Unit,
    onRoiChange: (RectF?) -> Unit,
    onOpenFrameInspection: () -> Unit,
    onAnalyzeFrame: () -> Unit,
    analysisMessage: String?,
    analysisMetricSnapshot: ObservationMetricSnapshot?,
    inspectionPositionMs: Long,
    isFrameOperationRunning: Boolean,
    markers: List<com.example.videocompare.session.ObservationMarker>,
    onDeleteMarker: (Int) -> Unit,
    onUpdateMarkerNote: (Int, String) -> Unit,
    onSeekMarker: (Long) -> Unit,
    onSaveObservation: () -> Unit,
) {
    var editingMarker by remember { mutableStateOf<Pair<Int, String>?>(null) }
    val target = videos.firstOrNull { it.id == analysisTargetSource }
    val targetLabel = target?.let(::inspectionVideoLabel) ?: "未选择目标"
    val metricMatchesTarget = analysisMetricSnapshot?.compareSource == analysisTargetSource &&
        analysisMetricSnapshot?.positionMs == inspectionPositionMs
    val isWide = LocalConfiguration.current.screenWidthDp >= 600

    val visual: @Composable () -> Unit = {
        Column {
            FreezeBar(inspectionPositionMs, videos.size)
            InspectionVisual(
                videos = videos,
            isPlaying = isPlaying,
            isSeeking = isSeeking,
            displayMode = displayMode,
            inspectionMode = inspectionMode,
            wipePosition = wipePosition,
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
            targetLabel = targetLabel,
            target = target,
            inspectionModeLabel = inspectionMode.label,
        )
        }
    }
    val tools: @Composable () -> Unit = {
        InspectionTools(
            videos = videos,
            inspectionMode = inspectionMode,
            onInspectionModeChange = onInspectionModeChange,
            blinkIntervalMs = blinkIntervalMs,
            onBlinkIntervalChange = onBlinkIntervalChange,
            analysisTargetSource = analysisTargetSource,
            onAnalysisTargetChange = onAnalysisTargetChange,
            roiRect = roiRect,
            isRoiMode = isRoiMode,
            onRoiModeChange = onRoiModeChange,
            onRoiChange = onRoiChange,
            onOpenFrameInspection = onOpenFrameInspection,
            onAnalyzeFrame = onAnalyzeFrame,
            analysisMessage = analysisMessage,
            analysisMetricSnapshot = analysisMetricSnapshot,
            metricMatchesTarget = metricMatchesTarget,
            targetLabel = targetLabel,
            isFrameOperationRunning = isFrameOperationRunning,
            markers = markers,
            onDeleteMarker = onDeleteMarker,
            onUpdateMarkerNote = onUpdateMarkerNote,
            onSeekMarker = onSeekMarker,
            onSaveObservation = onSaveObservation,
            onEditMarker = { index, note -> editingMarker = index to note },
        )
    }

    if (isWide) {
        Row(
            modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(15.dp),
        ) {
            Column(Modifier.weight(1.4f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                visual()
            }
            Column(Modifier.weight(0.6f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                tools()
            }
        }
    } else {
        Column(
            modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            visual()
            tools()
        }
    }

    editingMarker?.let { (index, initialNote) ->
        var note by remember(index, initialNote) { mutableStateOf(initialNote) }
        AlertDialog(
            onDismissRequest = { editingMarker = null },
            title = { Text("标记备注") },
            text = { androidx.compose.material3.OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("备注") }, minLines = 2) },
            confirmButton = { TextButton(onClick = { onUpdateMarkerNote(index, note); editingMarker = null }) { Text("保存") } },
            dismissButton = { TextButton(onClick = { editingMarker = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun InspectionVisual(
    videos: List<CompareVideo>,
    isPlaying: Boolean,
    isSeeking: Boolean,
    displayMode: ComparisonDisplayMode,
    inspectionMode: InspectionMode,
    wipePosition: Long,
    blinkIntervalMs: Long,
    isVideoOverlayEnabled: Boolean,
    performanceOverlayEnabled: Boolean,
    performanceStates: Map<String, PerformanceSessionState>,
    readyStates: Map<String, Boolean>,
    playbackTelemetry: Map<String, PlaybackTelemetry>,
    syncTelemetry: Map<String, SyncTelemetry>,
    blockedStates: Map<String, String>,
    offsetsMs: Map<String, Long>,
    onReferenceSourceChange: (String) -> Unit,
    onRoleChange: (String, SourceRole) -> Unit,
    onOffsetChange: (String, Long) -> Unit,
    roiRect: RectF?,
    analysisTargetSource: String?,
    isRoiMode: Boolean,
    onRoiChange: (RectF?) -> Unit,
    targetLabel: String,
    target: CompareVideo?,
    inspectionModeLabel: String,
) {
    InspectionCard {
        Column(Modifier.padding(Spacing.page), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Visibility, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(
                    "当前帧 · ${videos.size} 路 · ${displayMode.label}",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Text(
                "分析目标：$targetLabel · ${target?.metadata?.width ?: "--"}×${target?.metadata?.height ?: "--"} · 对齐：严格 · $inspectionModeLabel",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            SharedComparisonSurface(
                videos = videos,
                isPlaying = isPlaying,
                isSeeking = isSeeking,
                displayMode = displayMode,
                inspectionMode = inspectionMode,
                wipePosition = wipePosition,
                liveComparisonMode = LiveComparisonMode.SYNC,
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
                controls = PerVideoControls(enabled = false),
                contentScrollable = false,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InspectionTools(
    videos: List<CompareVideo>,
    inspectionMode: InspectionMode,
    onInspectionModeChange: (InspectionMode) -> Unit,
    blinkIntervalMs: Long,
    onBlinkIntervalChange: (Long) -> Unit,
    analysisTargetSource: String?,
    onAnalysisTargetChange: (String) -> Unit,
    roiRect: RectF?,
    isRoiMode: Boolean,
    onRoiModeChange: (Boolean) -> Unit,
    onRoiChange: (RectF?) -> Unit,
    onOpenFrameInspection: () -> Unit,
    onAnalyzeFrame: () -> Unit,
    analysisMessage: String?,
    analysisMetricSnapshot: ObservationMetricSnapshot?,
    metricMatchesTarget: Boolean,
    targetLabel: String,
    isFrameOperationRunning: Boolean,
    markers: List<com.example.videocompare.session.ObservationMarker>,
    onDeleteMarker: (Int) -> Unit,
    onUpdateMarkerNote: (Int, String) -> Unit,
    onSeekMarker: (Long) -> Unit,
    onSaveObservation: () -> Unit,
    onEditMarker: (Int, String) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        InspectionCard {
            Column(Modifier.padding(Spacing.page), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("检查方式", style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp), fontWeight = FontWeight.SemiBold)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    InspectionMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = inspectionMode == mode,
                            onClick = { onInspectionModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = InspectionMode.entries.size),
                        ) { Text(mode.label) }
                    }
                }
                if (inspectionMode == InspectionMode.BLINK) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(300L, 500L, 800L, 1_200L).forEach { interval ->
                            CompactInspectionChip("${interval}ms", selected = blinkIntervalMs == interval) { onBlinkIntervalChange(interval) }
                        }
                    }
                }
                Text("分析目标", style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp), modifier = Modifier.padding(top = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    videos.filterNot { it.isReference }.forEach { video ->
                        CompactInspectionChip(inspectionVideoLabel(video), selected = video.id == analysisTargetSource) { onAnalysisTargetChange(video.id) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("ROI", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp))
                    Text(
                        when {
                            roiRect != null -> "已设置 · 拖动调整"
                            isRoiMode -> "拖动框选中"
                            else -> "未设置"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    CompactInspectionTextAction(if (isRoiMode) "结束框选" else "框选 ROI") { onRoiModeChange(!isRoiMode) }
                }
                if (roiRect != null) {
                    CompactInspectionTextAction("清除 ROI") { onRoiChange(null); onRoiModeChange(false) }
                }
                InspectionActionButton(
                    label = "打开暂停帧检查",
                    icon = Icons.Default.PhotoCamera,
                    primary = false,
                    enabled = !isFrameOperationRunning,
                    onClick = onOpenFrameInspection,
                )
                InspectionActionButton(
                    label = if (isFrameOperationRunning) "正在分析当前帧…" else "分析当前帧 · PSNR / SSIM",
                    icon = Icons.Default.Analytics,
                    primary = true,
                    enabled = !isFrameOperationRunning,
                    onClick = onAnalyzeFrame,
                )
            }
        }

        InspectionCard {
            Column(Modifier.padding(Spacing.page), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("当前帧指标", style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(targetLabel, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                when {
                    isFrameOperationRunning -> Text("正在提取当前帧并计算指标…", color = MaterialTheme.colorScheme.primary)
                    metricMatchesTarget && analysisMetricSnapshot != null -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricValue("PSNR", if (analysisMetricSnapshot.psnrDb.isInfinite()) "∞" else "%.2f dB".format(analysisMetricSnapshot.psnrDb), Modifier.weight(1f))
                            MetricValue("SSIM", "%.4f".format(analysisMetricSnapshot.ssim), Modifier.weight(1f))
                        }
                        Text("分析结果已生成，可保存当前观察证据。", style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    analysisMessage != null -> Text(analysisMessage, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), fontFamily = FontFamily.Monospace)
                    else -> Text("尚未生成指标。选择分析目标后执行当前帧分析。", style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                InspectionActionButton(
                    label = "保存观察",
                    icon = Icons.Default.Check,
                    primary = true,
                    enabled = !isFrameOperationRunning,
                    onClick = onSaveObservation,
                )
            }
        }

        InspectionCard {
            Column(Modifier.padding(Spacing.page), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("观察标记", style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("${markers.size} 个", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (markers.isEmpty()) {
                    Text("暂无标记", style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                markers.forEachIndexed { index, marker ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(formatInspectionTime(marker.positionMs), style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp), fontFamily = FontFamily.Monospace)
                        Text(
                            marker.note.ifBlank { marker.label },
                            Modifier.weight(1f).padding(horizontal = 8.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        )
                        TextButton(onClick = { onSeekMarker(marker.positionMs) }) { Text("定位") }
                        TextButton(onClick = { onEditMarker(index, marker.note) }) { Text("编辑") }
                        TextButton(onClick = { onDeleteMarker(index) }) { Text("删除") }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenFrameInspection) { Text("查看像素") }
                }
            }
        }
    }
}

@Composable
private fun InspectionCard(content: @Composable () -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
    ) {
        content()
    }
}

@Composable
private fun CompactInspectionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

@Composable
private fun CompactInspectionTextAction(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(label) }
}

@Composable
private fun InspectionActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    primary: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val content: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, modifier = Modifier.size(17.dp))
            Text(label, fontWeight = FontWeight.Bold)
        }
    }
    if (primary) {
        Button(enabled = enabled, onClick = onClick, modifier = Modifier.fillMaxWidth()) { content() }
    } else {
        OutlinedButton(enabled = enabled, onClick = onClick, modifier = Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
private fun MetricValue(label: String, value: String, modifier: Modifier) {
    Surface(
        modifier.widthIn(min = 0.dp),
        shape = RoundedCornerShape(9.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(10.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp), fontFamily = FontFamily.Monospace)
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun inspectionVideoLabel(video: CompareVideo): String {
    val number = video.id.substringAfterLast('-').toIntOrNull()?.plus(1) ?: 1
    return "视频 $number · ${if (video.isReference) "参考" else video.role.label}"
}

private fun formatInspectionTime(positionMs: Long): String {
    val totalSeconds = positionMs.coerceAtLeast(0L) / 1_000L
    return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}

private fun formatInspectMs(positionMs: Long): String {
    val ms = positionMs.coerceAtLeast(0L)
    return "%02d:%02d.%03d".format(ms / 60_000L, (ms / 1_000L) % 60L, ms % 1_000L)
}

@Composable
internal fun FreezeBar(positionMs: Long, routeCount: Int) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            Text(
                "冻结位置 ${formatInspectMs(positionMs)}",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(start = 6.dp),
            )
            Text(
                "$routeCount 路已暂停",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}
