package com.guanlan.compare.feature.compare

import android.content.res.Configuration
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme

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
import com.guanlan.compare.ui.theme.ChoicePillGroup
import com.guanlan.compare.ui.theme.ChoicePillItem
import com.guanlan.compare.ui.theme.ScrollFadeBox
import com.guanlan.compare.ui.theme.Spacing
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    inspectionMode: InspectionMode,
    onInspectionModeChange: (InspectionMode) -> Unit,
    /** 并排对比的摆放方向：自动（竖屏上下/横屏左右）、上下、左右 */
    pairOrientation: PairOrientation,
    onPairOrientationChange: (PairOrientation) -> Unit,
    blinkIntervalMs: Long,
    onBlinkIntervalChange: (Long) -> Unit,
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
    inspectionPositionMs: Long,
    isFrameOperationRunning: Boolean,
    markers: List<com.guanlan.compare.session.ObservationMarker>,
    /** 在**冻结位置**建标记：位置由本页回传，存储/反馈/撤销复用 MainActivity 那套 */
    onAddMarkerAtPosition: (Long) -> Unit,
    onDeleteMarker: (Int) -> Unit,
    onUpdateMarkerNote: (Int, String) -> Unit,
    onSeekMarker: (Long) -> Unit,
    onSaveObservation: () -> Unit,
) {
    var editingMarker by remember { mutableStateOf<Pair<Int, String>?>(null) }
    val referenceVideo = videos.firstOrNull { it.isReference }
    // 基准检查页恒单列整页滚动，宽屏只放宽内容宽度（账本 UI-14）

    // 检查页只呈现「参考帧 vs 目标帧」：对比层本身就把两帧画在同一格里，其余路再各自成格
    // 只会把控制区推到几屏之外（4 路竖屏单列要滚过 4 个 16:9）。无目标时退回参考路单格，
    // 由「检查方式」处的提示说明未选目标。
    val pairRoute = videos.firstOrNull { it.id == analysisTargetSource } ?: referenceVideo ?: videos.firstOrNull()
    val pairRoutes = listOfNotNull(pairRoute)
    // 排列方向：自动档跟随屏幕形状（竖屏上下、横屏左右），显式选择优先
    val pairStacked = resolvePairStacked(
        pairOrientation,
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT,
    )

    val visual: @Composable () -> Unit = {
        Column {
            FreezeBar(inspectionPositionMs, videos.size)
            InspectionVisual(
                videos = pairRoutes,
            isSeeking = isSeeking,
            inspectionMode = inspectionMode,
            inspectionPair = inspectionPair,
            pairStacked = pairStacked,
            overlayOpacity = overlayOpacity,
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
            isFrameOperationRunning = isFrameOperationRunning,
        )
        }
    }
    val tools: @Composable () -> Unit = {
        InspectionTools(
            videos = videos,
            inspectionMode = inspectionMode,
            onInspectionModeChange = onInspectionModeChange,
            pairOrientation = pairOrientation,
            onPairOrientationChange = onPairOrientationChange,
            blinkIntervalMs = blinkIntervalMs,
            onBlinkIntervalChange = onBlinkIntervalChange,
            overlayOpacity = overlayOpacity,
            analysisTargetSource = analysisTargetSource,
            onAnalysisTargetChange = onAnalysisTargetChange,
            onOverlayOpacityChange = onOverlayOpacityChange,
            isFrameOperationRunning = isFrameOperationRunning,
            markers = markers,
            onAddMarkerAtFrozenPosition = { onAddMarkerAtPosition(inspectionPositionMs) },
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
    inspectionMode: InspectionMode,
    inspectionPair: com.guanlan.compare.analysis.FramePair?,
    pairStacked: Boolean,
    overlayOpacity: Long,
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
    analysisTargetSource: String?,
    isFrameOperationRunning: Boolean,
) {
    Column(
        Modifier.padding(Spacing.page),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        InspectionFrameStatusLine(inspectionPair, isFrameOperationRunning)
        SharedComparisonSurface(
                videos = videos,
                isSeeking = isSeeking,
                // 检查页固定整帧单列：工作区的滚动/同屏/裁剪分格在冻结帧对比下没有意义
                // （裁剪档会把整帧切成局部），对比层自己决定画面怎么排。
                displayMode = ComparisonDisplayMode.SPLIT,
                inspectionMode = inspectionMode,
                inspectionPair = inspectionPair,
                pairStacked = pairStacked,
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
                analysisTargetSource = analysisTargetSource,
                controls = PerVideoControls.disabled(),
                // 检查页只留双指缩放/平移（冻结帧要看像素级细节），其余手势显式关——
                // 不靠参数默认值：默认值会把音量/进退/双击都打开（真机报障「全关了依旧能用」
                // 的同一根因）。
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
 * 检查页画面区的状态行（冻结条与画面之间），三态互斥：
 *
 * - 提取中（pair 为空且操作在跑）→「正在提取对比帧…」
 * - 提取失败（pair 为空且操作已停）→ 明确失败态 + 原因。**必须与上一态分开**：
 *   旧实现在画面内只写死「正在提取对比帧…」，抽帧失败时 pair 恒为 null，界面就永久停在这一句，
 *   用户看到的是一次不存在的中转等待，而不是失败。
 * - 已就绪且对齐时升采样过 → 常驻显示 `resampleNote`（方向、尺寸、滤波器名）：
 *   不说明的话看的人会把插值痕迹当成算法表现。
 */
@Composable
private fun InspectionFrameStatusLine(
    pair: com.guanlan.compare.analysis.FramePair?,
    isFrameOperationRunning: Boolean,
) {
    val text: String?
    val isFailure: Boolean
    when {
        pair == null && isFrameOperationRunning -> {
            text = "正在提取对比帧…"
            isFailure = false
        }
        pair == null -> {
            text = "无法提取对比帧：两路视频必须能抽取该时刻的帧"
            isFailure = true
        }
        else -> {
            text = pair.resampleNote
            isFailure = false
        }
    }
    if (text == null) return
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = if (isFailure) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * 检查页的手势开关：**只留双指缩放/平移**。
 *
 * 冻结帧要看清晰度与伪影，必须能放大到像素级；两帧画在同一格里，缩放天然同步
 * （放大参考帧时目标帧跟到同一区域），因此不需要另做联动开关。
 * 音量/亮度/进退/双击属播放期工具，这里**显式关掉而不是靠默认值**——默认值恰好把
 * 音量/进退/双击都打开，这正是「设置里全关了依旧能用」那个 bug 的同源陷阱。
 */
private val InspectionGestureSettings = com.guanlan.compare.playback.GestureSettings(
    volumeEnabled = false,
    brightnessEnabled = false,
    seekEnabled = false,
    pinchZoomEnabled = true,
    doubleTapSeekEnabled = false,
    doubleTapPlayEnabled = false,
    // 双击在播放页被进退/播放占用；本页两者都关，双击空闲 → 用它复位缩放（回 1.0x 居中），
    // 否则捏大了只能反向捏回（像素级检视没有复位入口等于没有退出手段）。
    doubleTapZoomResetEnabled = true,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InspectionTools(
    videos: List<CompareVideo>,
    inspectionMode: InspectionMode,
    onInspectionModeChange: (InspectionMode) -> Unit,
    pairOrientation: PairOrientation,
    onPairOrientationChange: (PairOrientation) -> Unit,
    blinkIntervalMs: Long,
    onBlinkIntervalChange: (Long) -> Unit,
    overlayOpacity: Long,
    analysisTargetSource: String?,
    onAnalysisTargetChange: (String) -> Unit,
    onOverlayOpacityChange: (Long) -> Unit,
    isFrameOperationRunning: Boolean,
    markers: List<com.guanlan.compare.session.ObservationMarker>,
    /** 在冻结位置建标记（冻结毫秒由调用方 InspectionPage 绑定）；存储/反馈/撤销复用 MainActivity 那套 */
    onAddMarkerAtFrozenPosition: () -> Unit,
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
            // 只有并排需要选摆放方向：上下（竖屏默认）每帧占满内容宽，左右省纵向空间
            if (inspectionMode == InspectionMode.SPLIT) {
                Text("排列", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                    PairOrientation.entries.forEach { option ->
                        CompactInspectionChip(option.label, selected = pairOrientation == option) { onPairOrientationChange(option) }
                    }
                }
            }
            // 叠加的可调数值（与暂停帧弹窗同一状态，这里直接生效在冻结 tile 对比层）
            if (inspectionMode == InspectionMode.OVERLAY) {
                SliderRow(
                    label = "对比帧透明度",
                    value = overlayOpacity.toFloat(),
                    onValueChange = { onOverlayOpacityChange(it.toLong()) },
                    valueLabel = "${overlayOpacity}%",
                )
            }
        }
        HorizontalDivider()
        InspectSection("分析目标") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("分析目标", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                videos.filterNot { it.isReference }.forEach { video ->
                    CompactInspectionChip(inspectionVideoLabel(video), selected = video.id == analysisTargetSource) { onAnalysisTargetChange(video.id) }
                }
            }
            // 对齐方式选择器已于 2026-10-01 移除：对齐恒为「朝高分辨率那一路自动对齐」，
            // 没有可选项，也就没有需要用户归因的档位（原先「严格/自动」两档会让同一对帧
            // 算出两组不可比的读数）。
            // ROI 行与框选入口已于 2026-10-01 随页面收窄移除：「放大看局部」由双指缩放承担，
            // 剩下的唯一用途（限定指标统计区域）随指标区一起消失（见 `docs/design-log.md`）。
        }
        HorizontalDivider()
        InspectSection("观察标记") {
            Text("${markers.size} 个", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // 冻结位置建标记：这是一次「看到问题就把位置钉下来」的动作，位置取当前冻结毫秒，
            // 与冻结条同精度显示（见下面标记行）；不加 enabled 门——建标记不依赖帧操作的成败
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Button(onClick = onAddMarkerAtFrozenPosition) { Text("在此帧添加标记") }
            }
                if (markers.isEmpty()) {
                    Text("暂无标记", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                markers.forEachIndexed { index, marker ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        // 与冻结条同格式（mm:ss.SSS）：冻结位置可以逐帧微调，秒级精度看不出相邻标记差别
                        Text(formatInspectMs(marker.positionMs), style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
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

private fun inspectionVideoLabel(video: CompareVideo): String = video.displayLabelWithRole()

/** 冻结条与标记行共用的时间格式：`mm:ss.SSS`（检查页的定位精度到毫秒）。 */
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
