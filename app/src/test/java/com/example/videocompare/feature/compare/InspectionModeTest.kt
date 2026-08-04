package com.example.videocompare.feature.compare

import org.junit.Assert.assertEquals
import org.junit.Test

class InspectionModeTest {
    @Test
    fun twoVideoComparisonOffersAllInspectionModes() {
        assertEquals(
            listOf(InspectionMode.SPLIT, InspectionMode.BLINK, InspectionMode.OVERLAY, InspectionMode.WIPE, InspectionMode.HEATMAP),
            InspectionMode.entries,
        )
    }
}
