package com.example.videocompare.feature.compare

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.padding
import com.example.videocompare.analysis.HeatmapGenerator
import com.example.videocompare.analysis.NormalizedRoi
import com.example.videocompare.analysis.toPixels
import com.example.videocompare.ui.theme.MediaTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 检查页/暂停帧共用的冻结帧对比渲染：五种检查方式（并排/叠加/擦除/热力图/闪烁）。
 * 原属 FrameInspectionDialog，弹窗入口移除后检查页直接使用（2026-09-04）。
 */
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
