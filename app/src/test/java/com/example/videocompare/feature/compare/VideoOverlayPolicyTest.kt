package com.example.videocompare.feature.compare

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoOverlayPolicyTest {
    @Test
    fun showsMetadataWhenOverlayEnabled() {
        assertTrue(VideoOverlayPolicy.shouldShow(isEnabled = true))
    }

    @Test
    fun hidesMetadataWhenOverlayDisabled() {
        assertFalse(VideoOverlayPolicy.shouldShow(isEnabled = false))
    }
}
