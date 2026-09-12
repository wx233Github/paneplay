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

    // 「独立」标识三态：标识开则常显；标识关则跟控件显隐；非独立路永不显示
    @Test
    fun detachedBadgeFollowsMetadataOverlayWhenEnabled() {
        assertTrue(VideoOverlayPolicy.shouldShowDetachedBadge(isEnabled = true, detached = true, controlsVisible = false))
        assertTrue(VideoOverlayPolicy.shouldShowDetachedBadge(isEnabled = true, detached = true, controlsVisible = true))
    }

    @Test
    fun detachedBadgeFollowsControlsWhenMetadataOverlayDisabled() {
        assertTrue(VideoOverlayPolicy.shouldShowDetachedBadge(isEnabled = false, detached = true, controlsVisible = true))
        assertFalse(VideoOverlayPolicy.shouldShowDetachedBadge(isEnabled = false, detached = true, controlsVisible = false))
    }

    @Test
    fun detachedBadgeHiddenForSynchronizedSource() {
        assertFalse(VideoOverlayPolicy.shouldShowDetachedBadge(isEnabled = true, detached = false, controlsVisible = true))
        assertFalse(VideoOverlayPolicy.shouldShowDetachedBadge(isEnabled = false, detached = false, controlsVisible = true))
    }
}
