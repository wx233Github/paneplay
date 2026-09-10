package com.example.videocompare.playback

import androidx.media3.exoplayer.DecoderCounters

class PlaybackPerformanceTracker {
    private var firstFrameAtMs: Long = 0L
    private var renderedFrames = 0L
    private var droppedFrames = 0L
    private var lastFrameAtMs: Long = 0L
    private var lastRenderedFps: Float? = null
    private var lastSampleAtMs: Long = 0L
    private var lastSampleRendered = 0L

    @Synchronized
    fun record(nowMs: Long) {
        if (firstFrameAtMs == 0L) firstFrameAtMs = nowMs
        lastFrameAtMs = nowMs
        renderedFrames += 1L
    }

    /** 最近一次真正渲染出帧的时刻（返回预测滑出前用它等工作区预热，见 SURFACE_WARM_TIMEOUT_MS） */
    @Synchronized
    fun lastRenderAtMs(): Long = lastFrameAtMs

    @Synchronized
    fun setDroppedFrames(value: Long) {
        droppedFrames = maxOf(droppedFrames, value)
    }

    @Synchronized
    fun snapshot(
        nowMs: Long,
        counters: DecoderCounters?,
        isBuffering: Boolean,
        errorMessage: String?,
        decoderName: String? = null,
        isHardwareDecoder: Boolean? = null,
    ): PlaybackTelemetry {
        counters?.ensureUpdated()
        val rendered = maxOf(renderedFrames, counters?.renderedOutputBufferCount?.toLong() ?: 0L)
        if (firstFrameAtMs == 0L && rendered > 0L) firstFrameAtMs = nowMs
        val dropped = maxOf(droppedFrames, counters?.droppedBufferCount?.toLong() ?: 0L)
        val skipped = counters?.skippedOutputBufferCount?.toLong() ?: 0L
        val fps = computeFps(nowMs, rendered)
        return PlaybackTelemetry(
            renderedFrames = rendered,
            droppedFrames = dropped,
            skippedFrames = skipped,
            renderedFps = fps,
            isBuffering = isBuffering,
            errorMessage = errorMessage,
            decoderName = decoderName,
            isHardwareDecoder = isHardwareDecoder,
        )
    }

    private fun computeFps(nowMs: Long, rendered: Long): Float? {
        if (lastSampleAtMs == 0L) {
            lastSampleAtMs = if (lastFrameAtMs > 0L) lastFrameAtMs else nowMs
            lastSampleRendered = 0L
        }
        val deltaRendered = (rendered - lastSampleRendered).coerceAtLeast(0L)
        if (deltaRendered > 0L) {
            val deltaMs = (nowMs - lastSampleAtMs).coerceAtLeast(1L)
            val instant = deltaRendered * 1_000f / deltaMs
            lastRenderedFps = if (lastRenderedFps == null) {
                instant
            } else {
                lastRenderedFps!! * SMOOTHING_WEIGHT + instant * (1f - SMOOTHING_WEIGHT)
            }
            lastSampleAtMs = nowMs
            lastSampleRendered = rendered
            return lastRenderedFps
        }
        if (nowMs - lastFrameAtMs > STALE_AFTER_MS) {
            lastRenderedFps = null
        }
        return lastRenderedFps
    }

    private companion object {
        const val STALE_AFTER_MS = 1_500L
        const val SMOOTHING_WEIGHT = 0.7f
    }
}
