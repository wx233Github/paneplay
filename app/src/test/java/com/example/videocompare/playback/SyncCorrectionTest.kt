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
        assertEquals(SyncCorrection.None, SyncCorrection.forDrift(119L))
        // 真机实测的 ±73~78ms 周期台阶必须落在死区内：它就是上一轮反复改速的来源，
        // 而它并非累积漂移（按心跳位算增速只有 0.9ms/s，9 秒攒不出 70ms）。
        assertEquals(SyncCorrection.None, SyncCorrection.forDrift(73L))
        assertEquals(SyncCorrection.None, SyncCorrection.forDrift(-78L))
    }

    /**
     * 滞回（2026-09-12）：单阈值必然产生极限环——追到 60ms 内就停 → 恢复 1.0x →
     * 漂移再涨过 60ms → 又追。真机实测 60ms 单阈值仍有 0.25 次/秒改速（79 秒 20 次），
     * 每次改速都动音频参数（破音）。双阈值把一趟漂移固定成 1 次开 + 1 次关。
     */
    @Test
    fun correctionLatchesUntilDriftFallsBelowExitThreshold() {
        // 未纠偏：121ms 进入纠偏
        assertEquals(SyncCorrection.Speed(0.97f), SyncCorrection.forDrift(121L, correcting = false))
        // 已纠偏：仍是 121ms（在 40~120 之间）→ 保持纠偏，不因落回 120 以内就松手
        assertEquals(SyncCorrection.Speed(0.97f), SyncCorrection.forDrift(121L, correcting = true))
        assertEquals(SyncCorrection.Speed(0.97f), SyncCorrection.forDrift(100L, correcting = true))
        assertEquals(SyncCorrection.Speed(0.97f), SyncCorrection.forDrift(60L, correcting = true))
        // 追到退出阈值以内才放行
        assertEquals(SyncCorrection.None, SyncCorrection.forDrift(40L, correcting = true))
        assertEquals(SyncCorrection.None, SyncCorrection.forDrift(5L, correcting = true))
    }

    @Test
    fun latchedCorrectionFollowsDriftSign() {
        // 纠偏中漂移反向（追过头）→ 换向，而不是无视
        assertEquals(SyncCorrection.Speed(1.03f), SyncCorrection.forDrift(-150L, correcting = true))
        assertEquals(SyncCorrection.Speed(0.97f), SyncCorrection.forDrift(150L, correcting = true))
    }

    @Test
    fun latchedCorrectionStillReseeksWhenDriftBlowsUp() {
        assertEquals(SyncCorrection.Reseek, SyncCorrection.forDrift(400L, correcting = true))
    }

    @Test
    fun mediumPositiveDriftSlowsTheLeadingPlayer() {
        assertEquals(SyncCorrection.Speed(0.97f), SyncCorrection.forDrift(121L))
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
