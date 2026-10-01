package com.guanlan.compare.analysis

import android.graphics.Bitmap
import kotlin.math.roundToInt

object HeatmapGenerator {
    fun colorForDifference(difference: Int): Int {
        val value = difference.coerceIn(0, 255)
        val t = value / 255f
        val (start, end, localT) = when {
            t < 1f / 3f -> Triple(intArrayOf(20, 40, 160), intArrayOf(20, 210, 255), t * 3f)
            t < 2f / 3f -> Triple(intArrayOf(20, 210, 255), intArrayOf(255, 230, 30), (t - 1f / 3f) * 3f)
            else -> Triple(intArrayOf(255, 230, 30), intArrayOf(255, 31, 31), (t - 2f / 3f) * 3f)
        }
        val red = interpolate(start[0], end[0], localT)
        val green = interpolate(start[1], end[1], localT)
        val blue = interpolate(start[2], end[2], localT)
        return (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
    }

    private fun interpolate(start: Int, end: Int, fraction: Float): Int =
        (start + (end - start) * fraction.coerceIn(0f, 1f)).roundToInt()

    /**
     * 全帧热力图：两帧尺寸不一致（如 4K 参考 vs 1080p 目标）时返回 null，由调用方与「还在生成」分开。
     *
     * 原 `roi: NormalizedRoi?` 参数与「只算 ROI 区域」分支已删（2026-10-01）：ROI 框选入口随检查页
     * 收窄移除，两处调用（检查页热力图、导出证据热力图）都不再传区域；留着该参数等于留一条
     * 永远走不到的局部统计路径（`docs/rules-playback.md`「ROI 已无任何入口」）。
     */
    fun create(reference: Bitmap, target: Bitmap): Bitmap? {
        if (reference.width != target.width || reference.height != target.height) return null
        val outputWidth = reference.width
        val outputHeight = reference.height
        val count = outputWidth * outputHeight
        val referencePixels = IntArray(count)
        val targetPixels = IntArray(count)
        val outputPixels = IntArray(count)
        reference.getPixels(referencePixels, 0, outputWidth, 0, 0, outputWidth, outputHeight)
        target.getPixels(targetPixels, 0, outputWidth, 0, 0, outputWidth, outputHeight)
        referencePixels.indices.forEach { index ->
            outputPixels[index] = HeatmapGenerator.colorForDifference(
                DifferenceImageGenerator.maxChannelDifference(referencePixels[index], targetPixels[index]),
            )
        }
        return Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888).also {
            it.setPixels(outputPixels, 0, outputWidth, 0, 0, outputWidth, outputHeight)
        }
    }
}
