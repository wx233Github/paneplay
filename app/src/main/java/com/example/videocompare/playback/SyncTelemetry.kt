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
    /** 单路脱同步（detached）：位置独立，与逻辑时间轴的漂移无意义，显示层改为「独立」 */
    val detached: Boolean = false,
    /** 导航中（seek/hold/reseek 对齐期）：fps/漂移/状态瞬时值无意义，徽章整行冻结为「定位中」 */
    val navigating: Boolean = false,
    /** 导航期徽章标签（变速快进显示倍率，后退显示回看；YouTube 式长按反馈） */
    val navigatingLabel: String = "",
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
