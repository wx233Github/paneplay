package com.example.videocompare.analysis

import android.graphics.Bitmap
import kotlin.math.abs

object DifferenceImageGenerator {
    fun maxChannelDifference(reference: Int, target: Int): Int {
        val red = abs(((reference shr 16) and 0xFF) - ((target shr 16) and 0xFF))
        val green = abs(((reference shr 8) and 0xFF) - ((target shr 8) and 0xFF))
        val blue = abs((reference and 0xFF) - (target and 0xFF))
        return maxOf(red, green, blue)
    }

    fun absoluteDifference(reference: Int, target: Int): Int {
        val red = abs(((reference shr 16) and 0xFF) - ((target shr 16) and 0xFF))
        val green = abs(((reference shr 8) and 0xFF) - ((target shr 8) and 0xFF))
        val blue = abs((reference and 0xFF) - (target and 0xFF))
        return (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
    }

    /** 逐像素绝对差整图：作为观察证据的差异区（REF vs CMP）。尺寸不一致时返回 null。 */
    fun create(reference: Bitmap, target: Bitmap): Bitmap? = runCatching {
        val width = reference.width
        val height = reference.height
        if (target.width != width || target.height != height) return null
        val refPixels = IntArray(width * height)
        val tgtPixels = IntArray(width * height)
        reference.getPixels(refPixels, 0, width, 0, 0, width, height)
        target.getPixels(tgtPixels, 0, width, 0, 0, width, height)
        val diffPixels = IntArray(width * height) { index -> absoluteDifference(refPixels[index], tgtPixels[index]) }
        Bitmap.createBitmap(diffPixels, width, height, Bitmap.Config.ARGB_8888)
    }.getOrNull()
}
