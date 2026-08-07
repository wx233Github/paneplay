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
}
