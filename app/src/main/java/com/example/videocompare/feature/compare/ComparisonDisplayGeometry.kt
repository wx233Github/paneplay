package com.example.videocompare.feature.compare

import com.example.videocompare.analysis.NormalizedRoi

data class DisplayRegion(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float
        get() = right - left
    val height: Float
        get() = bottom - top
}

object ComparisonDisplayGeometry {
    fun regions(sourceCount: Int): List<DisplayRegion> = when (sourceCount) {
        2 -> listOf(
            DisplayRegion(0f, 0f, 0.5f, 1f),
            DisplayRegion(0.5f, 0f, 1f, 1f),
        )
        3 -> listOf(
            DisplayRegion(0f, 0f, 1f / 3f, 1f),
            DisplayRegion(1f / 3f, 0f, 2f / 3f, 1f),
            DisplayRegion(2f / 3f, 0f, 1f, 1f),
        )
        4 -> listOf(
            DisplayRegion(0f, 0f, 0.5f, 0.5f),
            DisplayRegion(0.5f, 0f, 1f, 0.5f),
            DisplayRegion(0f, 0.5f, 0.5f, 1f),
            DisplayRegion(0.5f, 0.5f, 1f, 1f),
        )
        else -> emptyList()
    }

    fun projectRoi(
        roi: NormalizedRoi?,
        sourceCount: Int,
        sourceIndex: Int,
        displayMode: ComparisonDisplayMode,
    ): NormalizedRoi? {
        if (roi == null) return null
        if (displayMode == ComparisonDisplayMode.SPLIT || displayMode == ComparisonDisplayMode.SAME_CANVAS_FULL) return normalized(roi)
        val region = regions(sourceCount).getOrNull(sourceIndex) ?: return null
        val left = maxOf(roi.left, region.left)
        val top = maxOf(roi.top, region.top)
        val right = minOf(roi.right, region.right)
        val bottom = minOf(roi.bottom, region.bottom)
        if (right <= left || bottom <= top || region.width <= 0f || region.height <= 0f) return null
        return NormalizedRoi(
            left = ((left - region.left) / region.width).coerceIn(0f, 1f),
            top = ((top - region.top) / region.height).coerceIn(0f, 1f),
            right = ((right - region.left) / region.width).coerceIn(0f, 1f),
            bottom = ((bottom - region.top) / region.height).coerceIn(0f, 1f),
        )
    }

    private fun normalized(roi: NormalizedRoi): NormalizedRoi = NormalizedRoi(
        roi.left.coerceIn(0f, 1f),
        roi.top.coerceIn(0f, 1f),
        roi.right.coerceIn(0f, 1f),
        roi.bottom.coerceIn(0f, 1f),
    )
}
