package com.guanlan.compare.feature.compare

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

    /**
     * 自适应网格（列×行）：候选排布里选“每路内切 16:9 尺度”最大的（scale = min(格宽/16, 格高/9)）。
     * 仅用于整帧显示路径（滚动/整帧）；裁剪模式不适用（每格是复合画布切片，FILL 无黑边）。
     * 并列时按候选顺序优先（列排优先），只依赖容器长宽比与路数 → 旋转才重算、播放期稳定。
     */
    fun adaptiveGrid(sourceCount: Int, containerWidth: Float, containerHeight: Float): Pair<Int, Int> {
        val candidates: List<Pair<Int, Int>> = when (sourceCount) {
            2 -> listOf(2 to 1, 1 to 2)
            3 -> listOf(2 to 2, 3 to 1, 1 to 3)
            4 -> listOf(2 to 2, 4 to 1, 1 to 4)
            else -> return 1 to sourceCount.coerceAtLeast(1)
        }
        if (containerWidth <= 0f || containerHeight <= 0f) return candidates.first()
        return candidates.maxByOrNull { (cols, rows) ->
            minOf(containerWidth / cols / 16f, containerHeight / rows / 9f)
        } ?: candidates.first()
    }

    /** 自适应排布的区域列表（行主序，与路序一一对应；多余格留空） */
    fun adaptiveRegions(sourceCount: Int, containerWidth: Float, containerHeight: Float): List<DisplayRegion> {
        val (cols, rows) = adaptiveGrid(sourceCount, containerWidth, containerHeight)
        return (0 until sourceCount).map { i ->
            val col = i % cols
            val row = i / cols
            DisplayRegion(
                left = col.toFloat() / cols,
                top = row.toFloat() / rows,
                right = (col + 1f) / cols,
                bottom = (row + 1f) / rows,
            )
        }
    }

    // projectRoi()/normalized() 已删（2026-10-01）：ROI 框选链路整体移除，裁剪模式的画布切片
    // 直接用 regions()/adaptiveRegions() 的整格坐标（见 CroppedComparisonSurface），不再有
    // 「把 ROI 投影进某一格」的需求。留着的代价是每个调用点都要带一个恒 null 的参数。
}
