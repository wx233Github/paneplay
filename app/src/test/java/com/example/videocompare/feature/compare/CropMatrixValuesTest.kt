package com.example.videocompare.feature.compare

import com.example.videocompare.analysis.NormalizedRoi
import org.junit.Assert.assertEquals
import org.junit.Test

/** 同画布切片矩阵：区域→视图映射（平移必须是像素单位，归一化值曾致四块全显左上区域） */
class CropMatrixValuesTest {

    @Test
    fun topLeftRegionHasZeroTranslation() {
        val v = cropMatrixValues(NormalizedRoi(0f, 0f, 0.5f, 0.5f), 1000, 500)
        assertEquals(2f, v[0], 1e-6f) // scaleX = 1/0.5
        assertEquals(2f, v[4], 1e-6f) // scaleY
        assertEquals(0f, v[2], 1e-6f) // transX
        assertEquals(0f, v[5], 1e-6f) // transY
    }

    @Test
    fun topRightRegionShiftsLeftByHalfWidthInPixels() {
        val v = cropMatrixValues(NormalizedRoi(0.5f, 0f, 1f, 0.5f), 1000, 500)
        // buffer(500,0) 应映射到 view(0,0)：500*2 + tx = 0 → tx = -1000（像素）
        assertEquals(-1000f, v[2], 1e-6f)
        assertEquals(0f, v[5], 1e-6f)
        // 验证映射：buffer 区域左上角 (500,0) → view (0,0)
        assertEquals(0f, v[0] * 500f + v[2], 1e-4f)
    }

    @Test
    fun bottomLeftRegionShiftsUpByHalfHeightInPixels() {
        val v = cropMatrixValues(NormalizedRoi(0f, 0.5f, 0.5f, 1f), 1000, 500)
        assertEquals(0f, v[2], 1e-6f)
        // buffer(0,250) → view(0,0)：250*2 + ty = 0 → ty = -500（像素）
        assertEquals(-500f, v[5], 1e-6f)
        assertEquals(0f, v[4] * 250f + v[5], 1e-4f)
    }

    @Test
    fun bottomRightRegionMapsRegionOriginToViewOrigin() {
        val v = cropMatrixValues(NormalizedRoi(0.5f, 0.5f, 1f, 1f), 1000, 500)
        assertEquals(-1000f, v[2], 1e-6f)
        assertEquals(-500f, v[5], 1e-6f)
        // 区域原点 (500,250) → view(0,0)
        assertEquals(0f, v[0] * 500f + v[2], 1e-4f)
        assertEquals(0f, v[4] * 250f + v[5], 1e-4f)
    }

    @Test
    fun fullRegionIsIdentity() {
        val v = cropMatrixValues(NormalizedRoi(0f, 0f, 1f, 1f), 640, 360)
        assertEquals(1f, v[0], 1e-6f)
        assertEquals(1f, v[4], 1e-6f)
        assertEquals(0f, v[2], 1e-6f)
        assertEquals(0f, v[5], 1e-6f)
    }

    @Test
    fun invalidInputsReturnZeros() {
        assertEquals(9, cropMatrixValues(NormalizedRoi(0.5f, 0f, 0.5f, 0.5f), 100, 100).size)
        assertEquals(FloatArray(9).toList(), cropMatrixValues(NormalizedRoi(0.5f, 0f, 0.5f, 0.5f), 100, 100).toList())
        assertEquals(FloatArray(9).toList(), cropMatrixValues(NormalizedRoi(0f, 0f, 1f, 1f), 0, 100).toList())
    }
}
