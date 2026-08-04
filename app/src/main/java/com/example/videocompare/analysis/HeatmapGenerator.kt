package com.example.videocompare.analysis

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

    fun create(reference: Bitmap, target: Bitmap, roi: NormalizedRoi? = null): Bitmap? {
        if (reference.width != target.width || reference.height != target.height) return null
        val region = roi?.toPixels(reference.width, reference.height)
        val outputWidth = region?.width ?: reference.width
        val outputHeight = region?.height ?: reference.height
        val left = region?.left ?: 0
        val top = region?.top ?: 0
        val count = outputWidth * outputHeight
        val referencePixels = IntArray(count)
        val targetPixels = IntArray(count)
        val outputPixels = IntArray(count)
        reference.getPixels(referencePixels, 0, outputWidth, left, top, outputWidth, outputHeight)
        target.getPixels(targetPixels, 0, outputWidth, left, top, outputWidth, outputHeight)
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
