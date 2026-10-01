package com.guanlan.compare.feature.compare

import org.junit.Assert.assertEquals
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

    // projectRoi() 的两个用例已随该方法删除（2026-10-01）：ROI 框选链路整体移除，
    // 裁剪/整帧路径直接用 regions()/adaptiveRegions() 的整格坐标。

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
