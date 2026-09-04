package com.example.videocompare.playback

data class PerformanceDisplay(
    val actualFps: String,
    val sourceFps: String,
    val droppedFrames: String,
    val skippedFrames: String,
    val drift: String,
    val peakDrift: String,
    val correction: String,
    val state: String,
)

object PerformanceDisplayPolicy {
    fun build(
        performance: PerformanceSessionState?,
        telemetry: PlaybackTelemetry,
        sync: SyncTelemetry,
        sourceFps: Float?,
        isReady: Boolean,
        isPlaying: Boolean,
    ): PerformanceDisplay {
        val status = performance?.status ?: PerformanceStatus.NORMAL
        val hasFrameData = telemetry.renderedFrames > 0L || telemetry.renderedFps != null || performance?.totalRenderedFrames ?: 0L > 0L
        val liveSync = isReady && isPlaying && !sync.detached
        val state = when {
            telemetry.errorMessage != null -> "错误"
            telemetry.isBuffering -> "缓冲"
            !isReady -> "未就绪"
            status == PerformanceStatus.ERROR -> "异常"
            status == PerformanceStatus.WARNING -> "注意"
            !isPlaying -> "暂停"
            else -> "正常"
        }
        return PerformanceDisplay(
            actualFps = if (hasFrameData) {
                (telemetry.renderedFps ?: performance?.averageActualFps)?.let { "%.1f".format(it) } ?: "--"
            } else "--",
            sourceFps = sourceFps?.let { "%.0f".format(it) } ?: "--",
            droppedFrames = if (hasFrameData) (performance?.totalDroppedFrames ?: telemetry.droppedFrames).toString() else "--",
            skippedFrames = if (hasFrameData) telemetry.skippedFrames.toString() else "--",
            drift = when {
                liveSync -> formatSignedMs(sync.driftMs)
                sync.detached -> "独立"
                else -> "--"
            },
            peakDrift = if (liveSync) formatSignedMs(sync.peakDriftMs) else "--",
            correction = if (liveSync) correctionLabel(sync.correctionState) else "--",
            state = state,
        )
    }

    private fun formatSignedMs(value: Long): String = if (value >= 0L) "+${value}ms" else "${value}ms"

    private fun correctionLabel(state: SyncCorrectionState): String = when (state) {
        SyncCorrectionState.NONE -> "无纠偏"
        SyncCorrectionState.SPEED_UP -> "加速纠偏"
        SyncCorrectionState.SLOW_DOWN -> "减速纠偏"
        SyncCorrectionState.RESEEK -> "重新定位"
    }
}
