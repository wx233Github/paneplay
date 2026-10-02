package com.guanlan.compare.feature.compare

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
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
 * 两帧各占满内容宽），false = 左右各一列。帧盒高度由 `pairLayerHeight` 与
 * `PairStackGap` 共同决定（`CompareScreen.VideoPane`），三处必须一致，否则帧会被卡片裁掉。
 *
 * [referenceAspect]/[targetAspect] 是两帧的**内容**画幅（`FramePair.referenceDisplayAspect`），
 * 只作用于 [InspectionMode.SPLIT]：对齐到同一像素网格时，宽高比不同的那一帧上下（或左右）被留了黑边，
 * 并排按内容画幅摆 + `ContentScale.Crop` 才能把黑边裁掉（2026-10-02 用户报障）。
 * 其余方式必须共用一张画布（叠加要叠得上、差异图/热力图要逐像素对得上、闪烁要同尺寸才好判），
 * 所以仍按共同画布比例渲染——那里留下的空边是「这帧就是矮一截」的如实表达，不是浪费。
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
    /** 参考帧内容画幅（宽/高）；见 `FramePair.referenceDisplayAspect`。 */
    referenceAspect: Float,
    /** 目标帧内容画幅（宽/高）。 */
    targetAspect: Float,
    mode: InspectionMode,
    overlayOpacity: Long,
    stacked: Boolean,
    modifier: Modifier,
    blinkIntervalMs: Long = 500L,
) {
    val frameAspect = reference.width.toFloat() / reference.height.coerceAtLeast(1)
    Box(modifier) {
        when (mode) {
            InspectionMode.SPLIT -> BoxWithConstraints(Modifier.fillMaxSize()) {
                // 两帧按各自**内容画幅**摆，尺寸全由内容决定（比例相同时 Crop 是恒等变换，不裁内容）。
                // 摆不下（可用高度容纳不了"整层"的自然高度）时把**整层**一起等比缩小：画面完整、
                // 两帧同尺度、相对几何不变——逐帧各自适配会把其中一帧压窄（横向就不可比），
                // 而按盒子裁切会把画面内容切掉（用户 2026-10-02 明确「宁可小、不要裁」）。
                // 必须用 `requiredHeight` 给出**自然高度**：`height()` 会被父约束夹回可用高度，
                // 结果是第一帧吃掉全部高度、第二帧拿到 0（实测下帧整块不画，缩小永远不会发生）。
                val naturalHeight = if (stacked) {
                    maxWidth / referenceAspect + PairStackGap + maxWidth / targetAspect
                } else {
                    maxWidth / (2f * minOf(referenceAspect, targetAspect))
                }
                val fit = pairLayerFitScale(naturalHeight, maxHeight)
                // 用 `wrapContentHeight(unbounded = true, align = Top)` 让内容按**自然尺寸**测量，
                // 同时把节点自身尺寸夹回盒高——节点尺寸＝盒高，父 Box 的落点与缩放的枢轴就都落在盒顶，
                // 缩小后的内容正好铺满盒子。🚫 不要改成 `requiredHeight(naturalHeight)`：那会让节点尺寸
                // 变成自然高度（远大于盒子），父 Box 的落点随之偏移，内容被画到盒子之外（实测整幅空白）。
                val scaleLayer = Modifier.graphicsLayer(
                    scaleX = fit,
                    scaleY = fit,
                    transformOrigin = TransformOrigin(0.5f, if (stacked) 0f else 0.5f),
                    // 裁剪到本节点：缩放比例按可用高度算好时内容正好铺满，但万一几何对不上
                    // （画幅变化、父约束异常），画面会画到状态行与工具条上——真机报障过
                    // 「五个对比遮住画面」，所以这里不让任何内容越界。
                    clip = true,
                )
                Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = if (stacked) Alignment.TopCenter else Alignment.Center,
                ) {
                    if (stacked) {
                        Column(
                            Modifier.fillMaxWidth()
                                .wrapContentHeight(unbounded = true, align = Alignment.Top)
                                .then(scaleLayer),
                        ) {
                            Image(
                                reference.asImageBitmap(),
                                "参考帧",
                                Modifier.fillMaxWidth().aspectRatio(referenceAspect),
                                contentScale = ContentScale.Crop,
                            )
                            // 帧间隙显式铺卡片底色：不铺的话这 4dp 会漏出下层视频表面的一道亮条
                            // （帧盒高度按两行算，视频表面在盒内垂直居中，正好被中间这条缝隙切到）
                            Box(Modifier.fillMaxWidth().height(PairStackGap).background(MaterialTheme.colorScheme.surfaceContainer))
                            Image(
                                target.asImageBitmap(),
                                "对比帧",
                                Modifier.fillMaxWidth().aspectRatio(targetAspect),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    } else {
                        // 整行高度取较高的一列（= 2×min(两帧画幅) 的倒数），矮的那一列居中，
                        // 否则两帧比例不同时矮的一列会被拉伸或裁掉内容。
                        Row(
                            Modifier.fillMaxWidth()
                                .wrapContentHeight(unbounded = true, align = Alignment.Top)
                                .aspectRatio(2f * minOf(referenceAspect, targetAspect))
                                .then(scaleLayer),
                        ) {
                            Image(
                                reference.asImageBitmap(),
                                "参考帧",
                                Modifier.weight(1f).aspectRatio(referenceAspect).align(Alignment.CenterVertically),
                                contentScale = ContentScale.Crop,
                            )
                            Image(
                                target.asImageBitmap(),
                                "对比帧",
                                Modifier.weight(1f).aspectRatio(targetAspect).align(Alignment.CenterVertically),
                                contentScale = ContentScale.Crop,
                            )
                        }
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
