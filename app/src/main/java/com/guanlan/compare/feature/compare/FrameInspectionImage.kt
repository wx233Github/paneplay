package com.guanlan.compare.feature.compare

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.graphicsLayer
import com.guanlan.compare.analysis.DifferenceImageGenerator
import com.guanlan.compare.analysis.HeatmapGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 检查页/暂停帧共用的冻结帧对比渲染：五种检查方式（并排/闪烁/叠加/差异图/热力图）。
 * 原属 FrameInspectionDialog，弹窗入口移除后检查页直接使用（2026-09-04）。
 *
 * [stacked] 只作用于 [InspectionMode.SPLIT]：true = 参考帧在上、目标帧在下（竖屏默认，
 * 两帧各占满内容宽），false = 左右各一列。帧盒高度由 `pairRowFactor` 与
 * `PairStackGap` 共同决定（`CompareScreen.VideoPane`），三处必须一致，否则帧会被卡片裁掉。
 *
 * [modifier] **必传**：冻结帧对比层才是检查页真正显示的画面（视频表面被它整块盖住），
 * 所以双指缩放的 `graphicsLayer` 必须由调用方挂在这里——挂在视频表面上时用户捏的是
 * 被盖住的那一层，肉眼看不到任何效果（2026-10-01 真机报障的根因）。
 *
 * 原 `roi: NormalizedRoi?` 参数及其 ROI 描边（[RoiOutline] 之类）、「ROI 局部放大」条
 * （[RoiDetail]）已删（2026-10-01）：ROI 框选入口随检查页收窄移除，参数永远为 null，
 * 「放大看局部」由双指缩放承担。删掉而不是留成可选参数——留着的代价是每次渲染都要挂一层
 * 透明 Canvas 与一条永不渲染的详情行，还会让后来的人以为页面还有 ROI 入口。
 */
@Composable
internal fun FrameInspectionImage(
    reference: Bitmap,
    target: Bitmap,
    mode: InspectionMode,
    overlayOpacity: Long,
    stacked: Boolean,
    modifier: Modifier,
    blinkIntervalMs: Long = 500L,
) {
    val frameAspect = reference.width.toFloat() / reference.height.coerceAtLeast(1)
    Box(modifier) {
        when (mode) {
            InspectionMode.SPLIT -> {
                // 并排两帧：整行是 2 倍宽（frameAspect×2），整列是 2 倍高。
                // 原先左右排列按**单帧**比例给定高度，于是每帧在自己的 16:9 盒子里上下各留一条空底
                // （真机实测上下各约 41dp，两帧合计白扔约 82dp 高度）。
                if (stacked) {
                    Column(Modifier.fillMaxWidth()) {
                        Image(reference.asImageBitmap(), "参考帧", Modifier.fillMaxWidth().aspectRatio(frameAspect))
                        // 帧间隙显式铺卡片底色：不铺的话这 4dp 会漏出下层视频表面的一道亮条
                        // （帧盒高度按两行算，视频表面在盒内垂直居中，正好被中间这条缝隙切到）
                        Box(Modifier.fillMaxWidth().height(PairStackGap).background(MaterialTheme.colorScheme.surfaceContainer))
                        Image(target.asImageBitmap(), "对比帧", Modifier.fillMaxWidth().aspectRatio(frameAspect))
                    }
                } else {
                    Row(Modifier.fillMaxWidth().aspectRatio(frameAspect * 2f)) {
                        Image(reference.asImageBitmap(), "参考帧", Modifier.weight(1f).fillMaxSize())
                        Image(target.asImageBitmap(), "对比帧", Modifier.weight(1f).fillMaxSize())
                    }
                }
            }
            InspectionMode.OVERLAY -> Box(Modifier.fillMaxWidth().aspectRatio(frameAspect).background(Color.Black)) {
                Image(reference.asImageBitmap(), "参考帧", Modifier.fillMaxSize())
                Image(target.asImageBitmap(), "对比帧", Modifier.fillMaxSize().graphicsLayer(alpha = overlayOpacity / 100f))
            }
            InspectionMode.DIFF -> {
                // 逐像素绝对差（与「保存差异图」同一算法）：相同处为黑、差异越大越亮。
                // create() 在两帧尺寸不一致（如 4K 参考 vs 1080p 目标）时返回 null，
                // 必须与「还在生成」分开，否则会永远停在进度文案上。
                var diff by remember(reference, target) { mutableStateOf<Bitmap?>(null) }
                var unsupported by remember(reference, target) { mutableStateOf(false) }
                LaunchedEffect(reference, target) {
                    val created = withContext(Dispatchers.Default) { DifferenceImageGenerator.create(reference, target) }
                    unsupported = created == null
                    diff = created
                }
                val map = diff
                Box(
                    Modifier.fillMaxWidth().aspectRatio(frameAspect).background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    if (map != null) {
                        Image(map.asImageBitmap(), "差异图", Modifier.fillMaxSize())
                    } else {
                        Text(
                            if (unsupported) "两帧尺寸不一致，无法生成差异图" else "正在生成差异图…",
                            color = Color.White,
                        )
                    }
                }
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
                }
            }
        }
    }
}
