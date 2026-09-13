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
            // 首个样本的窗口起点取**首帧时刻**，不能取「最近一帧时刻」：tracker 重建后
            // rendered 是从 0 重新累计的，若拿最近一帧当起点，deltaMs 会塔成 1ms，
            // 而 deltaRendered 是重建后已渲染的全部帧 → 报出 800000fps 这种假值
            // （真机日志 buffer:start ... fps=800000，性能覆盖层会显示它）。
            lastSampleAtMs = if (firstFrameAtMs > 0L) firstFrameAtMs else nowMs
            lastSampleRendered = 0L
        }
        val deltaRendered = (rendered - lastSampleRendered).coerceAtLeast(0L)
        if (deltaRendered > 0L) {
            val deltaMs = (nowMs - lastSampleAtMs).coerceAtLeast(1L)
            // 窗口太短时样本无意义（一帧/几毫秒算出几百 fps），保留上一次的平滑值
            if (deltaMs < MIN_SAMPLE_WINDOW_MS) return lastRenderedFps
            val instant = deltaRendered * 1_000f / deltaMs
            // 用局部量而不是 `lastRenderedFps!!`：这个字段是可变的（下面的 stale 分支会置 null），
            // 「先判空再非空断言」在字段被并发改写时仍会抛 NPE。
            val previous = lastRenderedFps
            lastRenderedFps = if (previous == null) instant
            else previous * SMOOTHING_WEIGHT + instant * (1f - SMOOTHING_WEIGHT)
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

        /** 首个样本的最小有效窗口：低于此值的 deltaMs 会把 fps 放大成无意义的大数 */
        const val MIN_SAMPLE_WINDOW_MS = 500L
    }
}
