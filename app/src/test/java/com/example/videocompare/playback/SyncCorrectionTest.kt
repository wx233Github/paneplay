package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncCorrectionTest {
    @Test
    fun smallDriftNeedsNoCorrection() {
        assertEquals(SyncCorrection.None, SyncCorrection.forDrift(15L))
    }

    @Test
    fun mediumPositiveDriftSlowsTheLeadingPlayer() {
        assertEquals(SyncCorrection.Speed(0.97f), SyncCorrection.forDrift(50L))
    }

    @Test
    fun moderateDriftUsesSpeedCorrectionInsteadOfReseek() {
        // 150ms 属于速度微调区间，不触发 reseek（避免频繁缓冲）
        assertEquals(SyncCorrection.Speed(0.97f), SyncCorrection.forDrift(150L))
        assertEquals(SyncCorrection.Speed(1.03f), SyncCorrection.forDrift(-150L))
    }

    @Test
    fun largeDriftRequiresReseek() {
        assertEquals(SyncCorrection.Reseek, SyncCorrection.forDrift(300L))
    }
}
