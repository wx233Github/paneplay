package com.example.videocompare.analysis

data class NormalizedRoi(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

data class PixelRegion(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int
        get() = (right - left).coerceAtLeast(1)

    val height: Int
        get() = (bottom - top).coerceAtLeast(1)
}

fun NormalizedRoi.toPixels(width: Int, height: Int): PixelRegion {
    val safeWidth = width.coerceAtLeast(1)
    val safeHeight = height.coerceAtLeast(1)
    val left = (left.coerceIn(0f, 1f) * safeWidth).toInt().coerceIn(0, safeWidth - 1)
    val top = (top.coerceIn(0f, 1f) * safeHeight).toInt().coerceIn(0, safeHeight - 1)
    val right = (right.coerceIn(0f, 1f) * safeWidth).toInt().coerceIn(left + 1, safeWidth)
    val bottom = (bottom.coerceIn(0f, 1f) * safeHeight).toInt().coerceIn(top + 1, safeHeight)
    return PixelRegion(left, top, right, bottom)
}
