package com.example.videocompare.playback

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
)

object SyncTelemetryCalculator {
    fun update(driftMs: Long, @Suppress("UNUSED_PARAMETER") logicalPositionMs: Long, previousPeakDriftMs: Long): SyncTelemetry {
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
