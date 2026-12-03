package com.paneplay.playback

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 显示档位必须等于纠偏档位。
 *
 * 这是原先缺的那条门：滞回是**有状态的**（`forDrift(drift, correcting)`），而显示链曾经
 * 不传 `correcting`，等于每帧都按「全新开始」判。后果出现在退出段——纠偏已经从 120ms
 * 追到 60ms、速度仍是 0.97x，徽章却显示「已同步」。用户据徽章判断同步状态时会读错。
 */
class SyncTelemetryMatchesCorrectionTest {
    private fun stateAt(driftMs: Long, correcting: Boolean): SyncCorrectionState =
        SyncTelemetryCalculator.update(
            driftMs = driftMs,
            logicalPositionMs = 0L,
            previousPeakDriftMs = 0L,
            correcting = correcting,
        ).correctionState

    private fun expectedState(driftMs: Long, correcting: Boolean): SyncCorrectionState =
        when (val c = SyncCorrection.forDrift(driftMs, correcting)) {
            SyncCorrection.None -> SyncCorrectionState.NONE
            is SyncCorrection.Speed -> if (c.value < 1f) SyncCorrectionState.SLOW_DOWN else SyncCorrectionState.SPEED_UP
            SyncCorrection.Reseek -> SyncCorrectionState.RESEEK
        }

    @Test
    fun displayStateEqualsEngineDecisionAcrossTheHysteresisBand() {
        // 60ms 正好落在 40~120 的滞回带里：这是唯一能区分「传不传 correcting」的取值
        for (drift in listOf(-300L, -250L, -200L, -120L, -100L, -60L, -40L, -39L, 0L, 39L, 40L, 60L, 100L, 120L, 200L, 250L, 300L)) {
            for (correcting in listOf(false, true)) {
                assertEquals(
                    "drift=$drift correcting=$correcting 时显示档位必须与引擎判决一致",
                    expectedState(drift, correcting),
                    stateAt(drift, correcting),
                )
            }
        }
    }

    @Test
    fun stillCorrectingBelowEnterThresholdKeepsShowingTheSpeed() {
        // 回归点：纠偏中、漂移 60ms（低于进入阈值 120ms）不许显示「已同步」
        assertEquals(SyncCorrectionState.SLOW_DOWN, stateAt(60, correcting = true))
        assertEquals(SyncCorrectionState.SPEED_UP, stateAt(-60, correcting = true))
        // 追进退出阈值才归零
        assertEquals(SyncCorrectionState.NONE, stateAt(40, correcting = true))
    }
}
