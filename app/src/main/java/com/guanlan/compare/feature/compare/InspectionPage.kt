package com.guanlan.compare.feature.compare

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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton

import androidx.compose.material3.Slider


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
import com.guanlan.compare.analysis.AlignmentMode
import com.guanlan.compare.ui.theme.ChoicePillGroup
import com.guanlan.compare.ui.theme.ChoicePillItem
import com.guanlan.compare.ui.theme.ScrollFadeBox
import com.guanlan.compare.ui.theme.Spacing
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guanlan.compare.export.ObservationMetricSnapshot
import com.guanlan.compare.playback.PerformanceSessionState
import com.guanlan.compare.playback.PlaybackTelemetry
import com.guanlan.compare.playback.SourceRole
import com.guanlan.compare.playback.VideoDynamicRange
import com.guanlan.compare.playback.SyncTelemetry

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InspectionPage(
    modifier: Modifier,
    videos: List<CompareVideo>,
    isSeeking: Boolean,
    displayMode: ComparisonDisplayMode,
    inspectionMode: InspectionMode,
    onInspectionModeChange: (InspectionMode) -> Unit,
    blinkIntervalMs: Long,
    onBlinkIntervalChange: (Long) -> Unit,
    wipePosition: Long,
    overlayOpacity: Long,
    inspectionPair: com.guanlan.compare.analysis.FramePair?,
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
    onOverlayOpacityChange: (Long) -> Unit,
    onWipePositionChange: (Long) -> Unit,
    roiRect: RectF?,
    isRoiMode: Boolean,
    onRoiModeChange: (Boolean) -> Unit,
    onRoiChange: (RectF?) -> Unit,
    alignmentMode: AlignmentMode,
    onAlignmentModeChange: (AlignmentMode) -> Unit,
    onAnalyzeFrame: () -> Unit,
    analysisMessage: String?,
    analysisMetricSnapshot: ObservationMetricSnapshot?,
    inspectionPositionMs: Long,
    isFrameOperationRunning: Boolean,
    markers: List<com.guanlan.compare.session.ObservationMarker>,
    onDeleteMarker: (Int) -> Unit,
    onUpdateMarkerNote: (Int, String) -> Unit,
    onSeekMarker: (Long) -> Unit,
    onSaveObservation: () -> Unit,
) {
    var editingMarker by remember { mutableStateOf<Pair<Int, String>?>(null) }
    val target = videos.firstOrNull { it.id == analysisTargetSource }
    val targetLabel = target?.let(::inspectionVideoLabel) ?: "未选择目标"
    // 两路动态范围不一致时 PSNR/SSIM 的 Y 通道语义不同（PQ vs BT.709 gamma），数值不可比
    val referenceVideo = videos.firstOrNull { it.isReference }
    val rangeMismatch = referenceVideo != null && target != null &&
        target.metadata != null && referenceVideo.metadata != null &&
        referenceVideo.metadata.dynamicRange != target.metadata.dynamicRange
    val rangeMismatchText = if (rangeMismatch) {
        "两路动态范围不一致（参考路 ${referenceVideo?.metadata?.dynamicRange?.name} / 目标路 ${target?.metadata?.dynamicRange?.name}），亮度曲线不同，PSNR/SSIM 数值不可直接比较"
    } else null
    val metricMatchesTarget = analysisMetricSnapshot?.compareSource == analysisTargetSource &&
        analysisMetricSnapshot?.positionMs == inspectionPositionMs
    // 基准检查页恒单列整页滚动，宽屏只放宽内容宽度（账本 UI-14）

    val visual: @Composable () -> Unit = {
        Column {
            FreezeBar(inspectionPositionMs, videos.size)
            InspectionVisual(
                videos = videos,
            isSeeking = isSeeking,
            displayMode = displayMode,
            inspectionMode = inspectionMode,
            inspectionPair = inspectionPair,
            overlayOpacity = overlayOpacity,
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
            overlayOpacity = overlayOpacity,
            wipePosition = wipePosition,
            analysisTargetSource = analysisTargetSource,
            onAnalysisTargetChange = onAnalysisTargetChange,
            onOverlayOpacityChange = onOverlayOpacityChange,
            onWipePositionChange = onWipePositionChange,
            roiRect = roiRect,
            isRoiMode = isRoiMode,
            alignmentMode = alignmentMode,
                onAlignmentModeChange = onAlignmentModeChange,
                onRoiModeChange = onRoiModeChange,
            onRoiChange = onRoiChange,
            onAnalyzeFrame = onAnalyzeFrame,
            analysisMessage = analysisMessage,
            analysisMetricSnapshot = analysisMetricSnapshot,
            metricMatchesTarget = metricMatchesTarget,
            rangeMismatchText = rangeMismatchText,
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

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        visual()
        tools()
    }

    editingMarker?.let { (index, initialNote) ->
        var note by remember(index, initialNote) { mutableStateOf(initialNote) }
        AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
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
    isSeeking: Boolean,
    displayMode: ComparisonDisplayMode,
    inspectionMode: InspectionMode,
    inspectionPair: com.guanlan.compare.analysis.FramePair?,
    overlayOpacity: Long,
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
) {
    Column(
        Modifier.padding(Spacing.page),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SharedComparisonSurface(
                videos = videos,
                isSeeking = isSeeking,
                displayMode = displayMode,
                inspectionMode = inspectionMode,
                inspectionPair = inspectionPair,
                wipePosition = wipePosition,
                blinkIntervalMs = blinkIntervalMs,
                overlayOpacity = overlayOpacity,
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
                controls = PerVideoControls.disabled(),
                // 检查页不提供视频表面手势（那是播放页的观察工具；检查页是冻结帧工作区，
                // 页面内拖动留给 ROI/擦除）。这里显式传「全关」而不是让参数取默认值——
                // 默认值会把音量/进退/双击都打开（真机报障「全关了依旧能用」的同一根因）。
                gestures = InspectionGestureSettings,
                contentScrollable = false,
                // 检查页是冻结帧观察，画面比例固定适配（原来是 SharedComparisonSurface 的默认值）
                resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT,
                onResizeModeChange = {},
                onReloadSource = {},
            )
    }
}

/**
 * 检查页的手势开关：**全关**。
 *
 * 检查页是冻结帧工作区，拖动留给 ROI 框选与擦除对比；视频表面手势（音量/亮度/进退/双击/缩放）
 * 属播放期观察工具。这里显式声明全关，避免依赖「参数默认值」——默认值恰好把
 * 音量/进退/双击都打开，这正是「设置里全关了依旧能用」那个 bug 的同源陷阱。
 */
private val InspectionGestureSettings = com.guanlan.compare.playback.GestureSettings(
    volumeEnabled = false,
    brightnessEnabled = false,
    seekEnabled = false,
    pinchZoomEnabled = false,
    doubleTapSeekEnabled = false,
    doubleTapPlayEnabled = false,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InspectionTools(
    videos: List<CompareVideo>,
    inspectionMode: InspectionMode,
    onInspectionModeChange: (InspectionMode) -> Unit,
    blinkIntervalMs: Long,
    onBlinkIntervalChange: (Long) -> Unit,
    overlayOpacity: Long,
    wipePosition: Long,
    analysisTargetSource: String?,
    onAnalysisTargetChange: (String) -> Unit,
    onOverlayOpacityChange: (Long) -> Unit,
    onWipePositionChange: (Long) -> Unit,
    roiRect: RectF?,
    isRoiMode: Boolean,
    alignmentMode: AlignmentMode,
    onAlignmentModeChange: (AlignmentMode) -> Unit,
    onRoiModeChange: (Boolean) -> Unit,
    onRoiChange: (RectF?) -> Unit,
    onAnalyzeFrame: () -> Unit,
    analysisMessage: String?,
    analysisMetricSnapshot: ObservationMetricSnapshot?,
    metricMatchesTarget: Boolean,
    /** 参考路与分析目标路动态范围不一致时的提示文案（null=一致或信息不足） */
    rangeMismatchText: String? = null,
    targetLabel: String,
    isFrameOperationRunning: Boolean,
    markers: List<com.guanlan.compare.session.ObservationMarker>,
    onDeleteMarker: (Int) -> Unit,
    onUpdateMarkerNote: (Int, String) -> Unit,
    onSeekMarker: (Long) -> Unit,
    onSaveObservation: () -> Unit,
    onEditMarker: (Int, String) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        InspectSection("检查方式") {
            // 320dp 下 5 项放不下：允许横向滚动保证每项可操作（账本 UI-11）。
            // 横向滚动时不能用 weight 均分（无限宽约束下 weight 恒为 0，见 Compose 测量陷阱），
            // 因此这里给每项固定最小宽度，由 ChoicePillGroup 的 minItemWidth 承担。
            // 两侧渐隐走统一实现 ScrollFadeBox（与设置页各横滚段同一套提示）。
            ScrollFadeBox(scrollState = rememberScrollState(), fadeHeight = 44.dp) { rowModifier ->
                ChoicePillGroup(rowModifier, distribute = false, itemMinWidth = 76.dp) {
                    InspectionMode.entries.forEach { mode ->
                        ChoicePill(
                            label = mode.label,
                            selected = inspectionMode == mode,
                            onClick = { onInspectionModeChange(mode) },
                        )
                    }
                }
            }
            if (analysisTargetSource == null) {
                Text(
                    "未选择分析目标，检查方式无生效对象",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (inspectionMode == InspectionMode.BLINK) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                    listOf(250L, 500L, 1_000L).forEach { interval ->
                        CompactInspectionChip("${interval}ms", selected = blinkIntervalMs == interval) { onBlinkIntervalChange(interval) }
                    }
                }
            }
            // 叠加/擦除的可调数值（与暂停帧弹窗同一状态，这里直接生效在冻结 tile 对比层）
            when (inspectionMode) {
                InspectionMode.OVERLAY -> SliderRow(
                    label = "对比帧透明度",
                    value = overlayOpacity.toFloat(),
                    onValueChange = { onOverlayOpacityChange(it.toLong()) },
                    valueLabel = "${overlayOpacity}%",
                )
                InspectionMode.WIPE -> SliderRow(
                    label = "擦除位置",
                    value = wipePosition.toFloat(),
                    onValueChange = { onWipePositionChange(it.toLong()) },
                    valueLabel = "${wipePosition}%",
                )
                else -> Unit
            }
        }
        HorizontalDivider()
        InspectSection("分析目标与 ROI") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("分析目标", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                videos.filterNot { it.isReference }.forEach { video ->
                    CompactInspectionChip(inspectionVideoLabel(video), selected = video.id == analysisTargetSource) { onAnalysisTargetChange(video.id) }
                }
            }
            // 对齐方式：此前是**死设置**——MainActivity 持久化它、还写进导出证据的「对齐：…」，
            // 界面上却没有入口，用户改不了、只能吃默认值（STRICT）。它直接决定 PSNR/SSIM 的配对方式，
            // 必须让用户看得见、改得动，否则分析读数无法归因。
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text("对齐方式", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                AlignmentMode.entries.forEach { mode ->
                    CompactInspectionChip(mode.displayName, selected = mode == alignmentMode) { onAlignmentModeChange(mode) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text("ROI", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                Text(
                    when {
                        roiRect != null -> "已设置 · 拖动调整"
                        isRoiMode -> "拖动框选中"
                        else -> "未设置"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // 框选模式切换：单钮两态着色（激活=框选中），不再用文字换态
                IconButton(onClick = { onRoiModeChange(!isRoiMode) }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.CropFree,
                        contentDescription = if (isRoiMode) "结束框选" else "框选 ROI",
                        tint = if (isRoiMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            if (roiRect != null) {
                IconButton(onClick = { onRoiChange(null); onRoiModeChange(false) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "清除 ROI", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                }
            }
        }
        HorizontalDivider()
        InspectSection("辅助指标") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(targetLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            rangeMismatchText?.let { mismatch ->
                Text(
                    mismatch,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
                when {
                    isFrameOperationRunning -> Text("正在提取当前帧并计算指标…", color = MaterialTheme.colorScheme.primary)
                    metricMatchesTarget && analysisMetricSnapshot != null -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricValue("PSNR", if (analysisMetricSnapshot.psnrDb.isInfinite()) "∞" else "%.2f dB".format(analysisMetricSnapshot.psnrDb), Modifier.weight(1f))
                            MetricValue("SSIM", "%.4f".format(analysisMetricSnapshot.ssim), Modifier.weight(1f))
                        }
                        Text("分析结果已生成，可保存当前观察证据。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    analysisMessage != null -> Text(analysisMessage, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                    else -> Text("尚未生成指标。选择分析目标后执行当前帧分析。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InspectionActionButton(
                        label = if (isFrameOperationRunning) "正在分析当前帧…" else "分析当前帧",
                        icon = Icons.Default.Analytics,
                        primary = true,
                        enabled = !isFrameOperationRunning,
                        onClick = onAnalyzeFrame,
                    )
                }
        }
        HorizontalDivider()
        InspectSection("观察标记") {
            Text("${markers.size} 个", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (markers.isEmpty()) {
                    Text("暂无标记", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                markers.forEachIndexed { index, marker ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(formatInspectionTime(marker.positionMs), style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                        Text(
                            marker.note.ifBlank { marker.label },
                            Modifier.weight(1f).padding(horizontal = 8.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall,
                        )
                        IconButton(onClick = { onSeekMarker(marker.positionMs) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.MyLocation, "定位到该标记", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { onEditMarker(index, marker.note) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Edit, "编辑标记备注", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { onDeleteMarker(index) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Close, "删除标记", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onSaveObservation, enabled = !isFrameOperationRunning) { Text("保存观察") }
                }
        }
    }
}

/** 基准 inspect-section：无卡片、primary 14sp bold 标题、组间用 HorizontalDivider */
@Composable
private fun InspectSection(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(
            title,
            // 分组标题：labelLarge/Medium 已由 Type.kt 定义，不再就地加粗（检查页曾是全项目
            // 唯一把按钮与分组标题都加粗的页面，同语义比其他页面重一档）
            style = MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.primary),
            modifier = Modifier.padding(bottom = 8.dp),
        )
        content()
    }
}

@Composable
private fun CompactInspectionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    // 统一到全项目选择器形态（原 M3 FilterChip：带描边的胶囊，选中态靠描边+浅底区分）
    ChoicePillItem(label = label, selected = selected, onClick = onClick)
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
            Text(label)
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
            // 18sp 是「大数值」的设计意图，但硬编码 sp 全项目只此一处：改成 titleLarge 角色
            // （22sp/Bold），超出的宽度由外层卡片自适应——不留无出处的例外值
            Text(value, style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun inspectionVideoLabel(video: CompareVideo): String {
    val number = video.id.substringAfterLast('-').toIntOrNull()?.plus(1) ?: 1
    return "视频 $number" + when (video.role) {
        SourceRole.REF -> " · 参考"
        SourceRole.UNASSIGNED -> ""
        else -> " · ${video.role.label}"
    }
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
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(start = 6.dp),
            )
            Text(
                "$routeCount 路已暂停",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/** 检查方式数值滑杆行：label 左、mono 百分比右，与控制面板行风格一致 */
@Composable
private fun SliderRow(label: String, value: Float, onValueChange: (Float) -> Unit, valueLabel: String) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Text(valueLabel, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = 0f..100f)
    }
}
