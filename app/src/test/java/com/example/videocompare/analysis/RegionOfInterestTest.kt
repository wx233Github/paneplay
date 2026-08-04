package com.example.videocompare.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class RegionOfInterestTest {
    @Test
    fun convertsNormalizedRegionToPixelBounds() {
        val region = NormalizedRoi(0.1f, 0.2f, 0.8f, 0.9f)

        assertEquals(PixelRegion(192, 216, 1536, 972), region.toPixels(1920, 1080))
    }

    @Test
    fun clampsCoordinatesBeforeConverting() {
        val region = NormalizedRoi(-0.2f, 0.8f, 1.4f, 1.2f)

        assertEquals(PixelRegion(0, 384, 640, 480), region.toPixels(640, 480))
    }
}
