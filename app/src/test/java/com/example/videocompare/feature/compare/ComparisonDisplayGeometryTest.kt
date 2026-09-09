package com.example.videocompare.feature.compare

import com.example.videocompare.analysis.NormalizedRoi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComparisonDisplayGeometryTest {
    @Test
    fun regionsUseExpectedLayoutsForTwoToFourSources() {
        assertEquals(2, ComparisonDisplayGeometry.regions(2).size)
        assertEquals(DisplayRegion(0f, 0f, 0.5f, 1f), ComparisonDisplayGeometry.regions(2)[0])
        assertEquals(3, ComparisonDisplayGeometry.regions(3).size)
        assertEquals(DisplayRegion(0f, 0f, 0.5f, 0.5f), ComparisonDisplayGeometry.regions(4)[0])
        assertEquals(0, ComparisonDisplayGeometry.regions(1).size)
    }

    @Test
    fun splitRoiKeepsSourceCoordinates() {
        val roi = NormalizedRoi(0.1f, 0.2f, 0.8f, 0.9f)
        assertEquals(
            roi,
            ComparisonDisplayGeometry.projectRoi(roi, 3, 1, ComparisonDisplayMode.SPLIT),
        )
    }

    @Test
    fun canvasRoiProjectsVisibleIntersectionIntoRegion() {
        val roi = NormalizedRoi(0.4f, 0.2f, 0.8f, 0.7f)
        val projected = ComparisonDisplayGeometry.projectRoi(roi, 4, 0, ComparisonDisplayMode.SAME_CANVAS)
        requireNotNull(projected)
        assertEquals(0.8f, projected.left, 0.0001f)
        assertEquals(0.4f, projected.top, 0.0001f)
        assertEquals(1f, projected.right, 0.0001f)
        assertEquals(1f, projected.bottom, 0.0001f)
        assertNull(
            ComparisonDisplayGeometry.projectRoi(
                NormalizedRoi(0.6f, 0.6f, 0.9f, 0.9f),
                4,
                0,
                ComparisonDisplayMode.SAME_CANVAS,
            ),
        )
    }

    // ---- 自适应排布：候选网格选“每路内切 16:9 尺度”最大（仅整帧路径） ----

    @Test
    fun adaptiveGridTwoSourcesWideContainerUsesColumns() {
        // 780×340（2.3:1）：两列 scale=24.4 > 两行 18.9
        assertEquals(2 to 1, ComparisonDisplayGeometry.adaptiveGrid(2, 780f, 340f))
        val regions = ComparisonDisplayGeometry.adaptiveRegions(2, 780f, 340f)
        assertEquals(DisplayRegion(0f, 0f, 0.5f, 1f), regions[0])
        assertEquals(DisplayRegion(0.5f, 0f, 1f, 1f), regions[1])
    }

    @Test
    fun adaptiveGridTwoSourcesTallContainerUsesRows() {
        // 390×700（竖屏）：两行 scale=24.4 > 两列 12.2
        assertEquals(1 to 2, ComparisonDisplayGeometry.adaptiveGrid(2, 390f, 700f))
    }

    @Test
    fun adaptiveGridThreeSourcesLandscapeUses2x2WithEmptyCell() {
        // 780×340：2×2 scale=18.9 > 三列 16.25
        assertEquals(2 to 2, ComparisonDisplayGeometry.adaptiveGrid(3, 780f, 340f))
        val regions = ComparisonDisplayGeometry.adaptiveRegions(3, 780f, 340f)
        assertEquals(3, regions.size)
        assertEquals(DisplayRegion(0f, 0f, 0.5f, 0.5f), regions[0])
        assertEquals(DisplayRegion(0.5f, 0f, 1f, 0.5f), regions[1])
        assertEquals(DisplayRegion(0f, 0.5f, 0.5f, 1f), regions[2])
    }

    @Test
    fun adaptiveGridThreeSourcesPortraitUsesThreeRows() {
        // 390×700：三行 scale=24.4 > 2×2 12.2
        assertEquals(1 to 3, ComparisonDisplayGeometry.adaptiveGrid(3, 390f, 700f))
    }

    @Test
    fun adaptiveGridFourSourcesMatches2x2LandscapeAndRowsPortrait() {
        assertEquals(2 to 2, ComparisonDisplayGeometry.adaptiveGrid(4, 780f, 340f))
        // 竖屏：四行 scale=19.4 > 2×2 12.2（与现状单列一致）
        assertEquals(1 to 4, ComparisonDisplayGeometry.adaptiveGrid(4, 390f, 700f))
        // 横屏 2×2 与固定 regions 等价
        assertEquals(ComparisonDisplayGeometry.regions(4), ComparisonDisplayGeometry.adaptiveRegions(4, 780f, 340f))
    }

    @Test
    fun adaptiveGridDegenerateInputsFallBackSafely() {
        // 退化尺寸回退候选首选（列排优先），不抛异常
        assertEquals(2 to 1, ComparisonDisplayGeometry.adaptiveGrid(2, 0f, 0f))
        assertEquals(1 to 1, ComparisonDisplayGeometry.adaptiveGrid(1, 780f, 340f))
    }
}
