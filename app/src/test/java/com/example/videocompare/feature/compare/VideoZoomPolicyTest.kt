package com.example.videocompare.feature.compare

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoZoomPolicyTest {
    @Test
    fun clampsScaleToSupportedRange() {
        assertEquals(1f, VideoZoomPolicy.clampScale(0.4f), 0.001f)
        assertEquals(4f, VideoZoomPolicy.clampScale(6f), 0.001f)
        assertEquals(2f, VideoZoomPolicy.clampScale(2f), 0.001f)
    }
}
