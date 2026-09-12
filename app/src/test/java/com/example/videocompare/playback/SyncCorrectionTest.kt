package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncCorrectionTest {
    @Test
    fun smallDriftNeedsNoCorrection() {
        assertEquals(SyncCorrection.None, SyncCorrection.forDrift(15L))
    }

    /**
     * 死区 60ms（2026-09-12 由 20ms 放宽）：位置采样是按帧粒度的，60fps 下一帧就 16.7ms，
     * 20ms 的死区落在量化噪声里 → 漂移必然来回跨过阈值、速度反复改。
     * 真机日志 `skips` 以 7 次/秒持续增长即此抖动的读数，而每次改速都要排空音频管线 → 破音。
     */
    @Test
    fun deadZoneCoversFrameQuantisationNoise() {
        assertEquals(SyncCorrection.None, SyncCorrection.forDrift(50L))
        assertEquals(SyncCorrection.None, SyncCorrection.forDrift(-50L))
        assertEquals(SyncCorrection.None, SyncCorrection.forDrift(59L))
    }

    @Test
    fun mediumPositiveDriftSlowsTheLeadingPlayer() {
        assertEquals(SyncCorrection.Speed(0.97f), SyncCorrection.forDrift(61L))
        assertEquals(SyncCorrection.Speed(0.97f), SyncCorrection.forDrift(150L))
    }

    @Test
    fun moderateDriftUsesSpeedCorrectionInsteadOfReseek() {
        // 150ms 属于速度微调区间，不触发 reseek（避免频繁缓冲）
        assertEquals(SyncCorrection.Speed(1.03f), SyncCorrection.forDrift(-150L))
    }

    @Test
    fun largeDriftRequiresReseek() {
        assertEquals(SyncCorrection.Reseek, SyncCorrection.forDrift(300L))
    }
}
