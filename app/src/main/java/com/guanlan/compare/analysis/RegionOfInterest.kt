package com.guanlan.compare.analysis

/**
 * 归一化的矩形区域（左上/右下均为 0..1 比例）。
 *
 * 名字里的 ROI 是历史包袱：ROI 框选链路已于 2026-10-01 随检查页收窄整体删除（`isRoiMode`/`roiRect`/
 * `onRoiChange`/ROI 描边与局部放大条/证据里的 ROI 裁剪与标签都没了）。本类型之所以保留，是因为
 * **裁剪模式**（`ComparisonDisplayMode.SAME_CANVAS*`）复用它表达「本格显示画布的哪一块」——
 * 消费者是 `CompareScreen.cropMatrixValues`、`CompareScreen.VideoPreview(cropRegion)` 与
 * `ComparisonDisplaySurface.CroppedVideoPane`，与框选语义无关。
 *
 * 同文件原先还有 `PixelRegion` 与 `NormalizedRoi.toPixels()`：它们只服务 ROI 裁剪/热力图局部统计，
 * 随本次清理失去全部消费者，一并删除（不要因为「万一以后要用」而留）。
 */
data class NormalizedRoi(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)
