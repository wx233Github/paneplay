package com.example.videocompare.playback

data class PerformanceSample(
    val atMs: Long,
    val actualFps: Float? = null,
    val sourceFps: Float? = null,
    val renderedFrames: Long = 0L,
    val droppedFrames: Long = 0L,
    val driftMs: Long = 0L,
    val buffering: Boolean = false,
    val error: Boolean = false,
)

enum class PerformanceStatus {
    NORMAL,
    WARNING,
    ERROR,
}

/** 本会话累计缓冲统计：次数 + 总时长（毫秒）。 */
data class BufferingStats(
    val count: Int = 0,
    val totalMs: Long = 0L,
) {
    val totalSeconds: Long
        get() = totalMs / 1_000L
}

data class PerformanceSessionState(
    val samples: List<PerformanceSample> = emptyList(),
    val totalRenderedFrames: Long = 0L,
    val totalDroppedFrames: Long = 0L,
    val status: PerformanceStatus = PerformanceStatus.NORMAL,
    private val lastDroppedFrameCounter: Long = 0L,
    private val lastRenderedFrameCounter: Long = 0L,
    private val abnormalSinceMs: Long? = null,
    private val normalSinceMs: Long? = null,
) {
    val averageActualFps: Float?
        get() = samples.lastOrNull()?.actualFps

    val latestDriftMs: Long
        get() = samples.lastOrNull()?.driftMs ?: 0L

    fun record(sample: PerformanceSample): PerformanceSessionState {
        val nextSamples = (samples + sample).filter { it.atMs >= sample.atMs - WINDOW_MS }
        val abnormal = sample.isAbnormal()
        val nextAbnormalSince = when {
            !abnormal -> null
            abnormalSinceMs != null -> abnormalSinceMs
            else -> sample.atMs
        }
        val nextNormalSince = if (abnormal) null else normalSinceMs ?: sample.atMs
        val abnormalDuration = nextAbnormalSince?.let { sample.atMs - it } ?: 0L
        val normalDuration = nextNormalSince?.let { sample.atMs - it } ?: 0L
        val nextStatus = when {
            abnormal && abnormalDuration >= WINDOW_MS && sample.isErrorLevel() -> PerformanceStatus.ERROR
            abnormal && abnormalDuration >= WINDOW_MS -> PerformanceStatus.WARNING
            !abnormal && status != PerformanceStatus.NORMAL && normalDuration < WINDOW_MS -> status
            else -> PerformanceStatus.NORMAL
        }
        val droppedDelta = (sample.droppedFrames - lastDroppedFrameCounter).coerceAtLeast(0L)
        val renderedDelta = (sample.renderedFrames - lastRenderedFrameCounter).coerceAtLeast(0L)
        return copy(
            samples = nextSamples,
            totalRenderedFrames = totalRenderedFrames + renderedDelta,
            totalDroppedFrames = totalDroppedFrames + droppedDelta,
            status = nextStatus,
            lastDroppedFrameCounter = maxOf(lastDroppedFrameCounter, sample.droppedFrames),
            lastRenderedFrameCounter = maxOf(lastRenderedFrameCounter, sample.renderedFrames),
            abnormalSinceMs = nextAbnormalSince,
            // 恢复正常后保留计时起点：下一样本继续累积 normalDuration；
            // 之前在保持非 NORMAL 状态时清空，导致起点每样重置、normalDuration 恒为 0，
            // 异常状态永不回归（直到 reset）
            normalSinceMs = nextNormalSince,
        )
    }

    fun reset(): PerformanceSessionState = PerformanceSessionState()

    private fun PerformanceSample.isAbnormal(): Boolean =
        error || buffering || driftMs >= 100L ||
            (actualFps != null && sourceFps != null && actualFps < sourceFps * 0.9f)

    private fun PerformanceSample.isErrorLevel(): Boolean =
        error || buffering || driftMs >= 100L

    private companion object {
        const val WINDOW_MS = 2_000L
    }
}
