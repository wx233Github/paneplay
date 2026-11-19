package com.guanlan.compare.media.thumb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缩略图取帧策略的纯函数门（用户 2026-11-18 定案：只留「时长 50% 处」一档，内置避黑自愈）。
 *
 * 关键行为：
 * - 已知时长：候选序列以 `时长 × 50%` 打头，随后接兜底扫描点（黑场时继续扫到够亮的帧）；
 *   固定时间点、与分辨率无关 —— 这是「同片各分辨率缩略图一致」的逻辑保证。
 * - 未知时长（≤0，常见于 MPEG-TS）：只给兜底扫描点，退回按候选点扫描取最亮帧。
 */
class ThumbnailFramePolicyTest {

    @Test
    fun knownDurationLeadsWithHalfPosition() {
        val targets = ThumbnailFramePolicy.targetTimestampsMs(durationMs = 10_000L)
        assertEquals("50% 处那一帧必须排第一", 5_000L, targets.first())
        assertEquals(2_500L, ThumbnailFramePolicy.targetTimestampsMs(durationMs = 5_000L).first())
    }

    @Test
    fun knownDurationAppendsFallbackScanForDarkSelfHeal() {
        val targets = ThumbnailFramePolicy.targetTimestampsMs(durationMs = 10_000L)
        val candidates = ThumbnailFrameSelection.candidateTimestampsMs()
        assertEquals("位置帧之后必须接兜底扫描点（否则该处是黑场就无解）", candidates, targets.drop(1))
        assertEquals(1 + candidates.size, targets.size)
    }

    @Test
    fun unknownDurationFallsBackToCandidateScan() {
        val fallback = ThumbnailFramePolicy.targetTimestampsMs(durationMs = -1L)
        assertEquals(ThumbnailFrameSelection.candidateTimestampsMs(), fallback)
        assertTrue("兜底候选点不能为空", fallback.isNotEmpty())
    }

    @Test
    fun positionRatioIsHalf() {
        assertEquals("固定取时长的一半", 0.5f, ThumbnailFramePolicy.POSITION_RATIO, 0.0001f)
    }
}
