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
    /**
     * @param correcting 该路当前是否正处于速度微调态。**必须由调用方从纠偏状态里取**：
     *   不传它时显示链按「全新开始」判档，滞回退化成单阈值——纠偏仍在追 60ms 时徽章已显示
     *   「已同步」，用户看到的档位与引擎真正在做的事不是同一件事。
     */
    fun update(
        driftMs: Long,
        @Suppress("UNUSED_PARAMETER") logicalPositionMs: Long,
        previousPeakDriftMs: Long,
        correcting: Boolean = false
    ): SyncTelemetry {
        val correction = SyncCorrection.forDrift(driftMs, correcting)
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
