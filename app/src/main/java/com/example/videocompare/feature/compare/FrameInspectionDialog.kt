package com.example.videocompare.feature.compare

import android.graphics.Bitmap
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.example.videocompare.analysis.HeatmapGenerator
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.videocompare.analysis.NormalizedRoi
import com.example.videocompare.analysis.toPixels
import com.example.videocompare.ui.theme.MediaTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FrameInspectionDialog(
    reference: Bitmap,
    target: Bitmap,
    mode: InspectionMode,
    overlayOpacity: Long,
    wipePosition: Long,
    onModeChange: (InspectionMode) -> Unit,
    onOverlayOpacityChange: (Long) -> Unit,
    onWipePositionChange: (Long) -> Unit,
    onDismiss: () -> Unit,
    roi: NormalizedRoi? = null,
    blinkIntervalMs: Long = 500L,
    moreMenuContent: @Composable (close: () -> Unit) -> Unit = {},
) {
    var moreExpanded by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Row {
                Box {
                    TextButton(onClick = { moreExpanded = true }) { Text("更多操作") }
                    DropdownMenu(expanded = moreExpanded, onDismissRequest = { moreExpanded = false }) {
                        moreMenuContent { moreExpanded = false }
                    }
                }
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Compare,
                    null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(" 暂停帧检查", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            }
        },
        shape = RoundedCornerShape(14.dp),
        text = {
            Column {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(InspectionMode.SPLIT, InspectionMode.BLINK, InspectionMode.OVERLAY, InspectionMode.WIPE, InspectionMode.HEATMAP).forEach { option ->
                        FilterChip(
                            selected = mode == option,
                            onClick = { onModeChange(option) },
                            label = { Text(option.label) },
                            modifier = Modifier.padding(end = 4.dp),
                            colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = MaterialTheme.colorScheme.onPrimary),
                        )
                    }
                }
                FrameInspectionImage(reference, target, mode, overlayOpacity, wipePosition, roi, blinkIntervalMs)
                if (mode == InspectionMode.OVERLAY) {
                    Text("对比帧透明度：$overlayOpacity%")
                    Slider(overlayOpacity.toFloat(), { onOverlayOpacityChange(it.toLong()) }, valueRange = 0f..100f)
                }
                if (mode == InspectionMode.WIPE) {
                    Text("擦除位置：$wipePosition%")
                    Slider(wipePosition.toFloat(), { onWipePositionChange(it.toLong()) }, valueRange = 0f..100f)
                }
            }
        },
    )
}

@Composable
internal fun FrameInspectionImage(
    reference: Bitmap,
    target: Bitmap,
    mode: InspectionMode,
    overlayOpacity: Long,
    wipePosition: Long,
    roi: NormalizedRoi? = null,
    blinkIntervalMs: Long = 500L,
) {
    val frameAspect = reference.width.toFloat() / reference.height.coerceAtLeast(1)
    when (mode) {
        InspectionMode.SPLIT -> {
            Row(Modifier.fillMaxWidth().aspectRatio(frameAspect)) {
                RoiImage(reference, "参考帧", roi, Modifier.weight(1f).fillMaxSize())
                RoiImage(target, "对比帧", roi, Modifier.weight(1f).fillMaxSize())
            }
        }
        InspectionMode.OVERLAY -> Box(Modifier.fillMaxWidth().aspectRatio(frameAspect).background(Color.Black)) {
            Image(reference.asImageBitmap(), "参考帧", Modifier.fillMaxSize())
            Image(target.asImageBitmap(), "对比帧", Modifier.fillMaxSize().graphicsLayer(alpha = overlayOpacity / 100f))
            RoiOutline(roi)
        }
        InspectionMode.WIPE -> BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(frameAspect).background(Color.Black)) {
            Image(reference.asImageBitmap(), "参考帧", Modifier.fillMaxSize())
            Box(Modifier.width(maxWidth * (wipePosition / 100f)).fillMaxSize()) {
                Image(target.asImageBitmap(), "对比帧", Modifier.fillMaxSize())
            }
            RoiOutline(roi)
        }
        InspectionMode.HEATMAP -> {
            // 全尺寸像素遍历较慢，放 IO 线程异步生成，避免主线程卡顿
            var heatmap by remember(reference, target) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(reference, target) {
                heatmap = withContext(Dispatchers.Default) { HeatmapGenerator.create(reference, target) }
            }
            if (heatmap != null) {
                val map = heatmap
                if (map != null) {
                    Box(Modifier.fillMaxWidth().aspectRatio(map.width.toFloat() / map.height.coerceAtLeast(1))) {
                        Image(map.asImageBitmap(), "差异热力图", Modifier.fillMaxSize())
                        RoiOutline(roi)
                    }
                }
            } else {
                Box(Modifier.fillMaxWidth().aspectRatio(frameAspect).background(Color.Black), contentAlignment = Alignment.Center) {
                    Text("正在生成热力图…", color = Color.White)
                }
            }
        }
        InspectionMode.BLINK -> {
            var showReference by remember { mutableStateOf(true) }
            LaunchedEffect(blinkIntervalMs) {
                while (true) {
                    delay(blinkIntervalMs)
                    showReference = !showReference
                }
            }
            Box(Modifier.fillMaxWidth().aspectRatio(frameAspect).background(Color.Black)) {
                Image(
                    (if (showReference) reference else target).asImageBitmap(),
                    if (showReference) "参考帧" else "对比帧",
                    Modifier.fillMaxSize(),
                )
                RoiOutline(roi)
            }
        }
    }
    if (roi != null) {
        RoiDetail(reference, target, roi)
    }
}

@Composable
private fun RoiImage(bitmap: Bitmap, description: String, roi: NormalizedRoi?, modifier: Modifier) {
    Box(modifier) {
        Image(bitmap.asImageBitmap(), description, Modifier.fillMaxSize())
        RoiOutline(roi)
    }
}

@Composable
private fun RoiOutline(roi: NormalizedRoi?) {
    if (roi == null) return
    Canvas(Modifier.fillMaxSize()) {
        drawRect(
            color = MediaTokens.markerDot,
            topLeft = Offset(roi.left.coerceIn(0f, 1f) * size.width, roi.top.coerceIn(0f, 1f) * size.height),
            size = androidx.compose.ui.geometry.Size(
                (roi.right - roi.left).coerceIn(0f, 1f) * size.width,
                (roi.bottom - roi.top).coerceIn(0f, 1f) * size.height,
            ),
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

@Composable
private fun RoiDetail(reference: Bitmap, target: Bitmap, roi: NormalizedRoi) {
    val referenceCrop = remember(reference, roi) { crop(reference, roi) }
    val targetCrop = remember(target, roi) { crop(target, roi) }
    if (referenceCrop == null || targetCrop == null) return
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text("ROI 局部放大")
        Row(Modifier.fillMaxWidth()) {
            Image(
                referenceCrop.asImageBitmap(),
                "参考帧 ROI",
                Modifier.weight(1f).aspectRatio(referenceCrop.width.toFloat() / referenceCrop.height.coerceAtLeast(1)),
            )
            Image(
                targetCrop.asImageBitmap(),
                "对比帧 ROI",
                Modifier.weight(1f).aspectRatio(targetCrop.width.toFloat() / targetCrop.height.coerceAtLeast(1)),
            )
        }
    }
}

private fun crop(bitmap: Bitmap, roi: NormalizedRoi): Bitmap? = runCatching {
    val region = roi.toPixels(bitmap.width, bitmap.height)
    Bitmap.createBitmap(bitmap, region.left, region.top, region.width, region.height)
}.getOrNull()
