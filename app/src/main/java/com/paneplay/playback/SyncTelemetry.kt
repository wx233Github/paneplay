package com.paneplay.playback

enum class SyncCorrectionState {
    NONE,
    SPEED_UP,
    SLOW_DOWN,
    RESEEK,
}

data class SyncTelemetry(
    val driftMs: Long = 0L,
    val peakDriftMs: Long = 0L,
    val correctionState: SyncCorrectionState = SyncCorrectionState.NONE,
    /** 单路脱同步（detached）：位置独立，与逻辑时间轴的漂移无意义，显示层改为「独立」 */
    val detached: Boolean = false,
)

object SyncTelemetryCalculator {
    fun update(
        driftMs: Long,
        @Suppress("UNUSED_PARAMETER") logicalPositionMs: Long,
        previousPeakDriftMs: Long
    ): SyncTelemetry {
        val correction = SyncCorrection.forDrift(driftMs)
        val state = when (correction) {
            SyncCorrection.None -> SyncCorrectionState.NONE
            is SyncCorrection.Speed -> if (correction.value < 1f) {
                SyncCorrectionState.SLOW_DOWN
            } else {
                SyncCorrectionState.SPEED_UP
            }
            SyncCorrection.Reseek -> SyncCorrectionState.RESEEK
        }
        return SyncTelemetry(
            driftMs = driftMs,
            peakDriftMs = maxOf(kotlin.math.abs(driftMs), previousPeakDriftMs),
            correctionState = state,
        )
    }
}
