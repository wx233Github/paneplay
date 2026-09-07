package com.example.videocompare.diagnostics

import android.os.SystemClock
import android.view.Choreographer
import kotlin.math.max

/**
 * 运行时帧耗时采样器：Choreographer 逐帧测距，统计掉帧。
 * 目标：滑动任何界面（工具栏/设置页/控制面板）时掉帧的取证——
 * 每 5s 若有掉帧（单帧渲染 >FJANK_THRESHOLD_MS）就写一条 RuntimeLog 汇总。
 * 仅在 RuntimeLog.enabled 时产生有效输出（log() 内部判开关）。
 */
object FrameJankSampler {
    /** 60Hz 一帧 16.7ms；>32ms 即至少掉 1 帧 */
    private const val JANK_THRESHOLD_MS = 32L
    private const val SUMMARY_WINDOW_MS = 5_000L

    @Volatile private var running = false
    private var lastFrameNanos = 0L
    private var jankCount = 0L
    private var maxJankMs = 0
    private var windowFrames = 0L
    private var windowStartMs = 0L

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            val nowMs = SystemClock.uptimeMillis()
            if (lastFrameNanos != 0L) {
                val durMs = (frameTimeNanos - lastFrameNanos) / 1_000_000L
                if (durMs > JANK_THRESHOLD_MS) {
                    jankCount++
                    maxJankMs = max(maxJankMs, durMs.toInt())
                }
            }
            lastFrameNanos = frameTimeNanos
            if (windowStartMs == 0L) windowStartMs = nowMs
            windowFrames++
            if (nowMs - windowStartMs >= SUMMARY_WINDOW_MS) {
                if (jankCount > 0L) {
                    RuntimeLog.log("framejank ${jankCount}次 / ${windowFrames}帧 loss=${(jankCount * 100 / max(windowFrames, 1L))}% max=${maxJankMs}ms")
                }
                jankCount = 0; maxJankMs = 0; windowFrames = 0; windowStartMs = 0L
            }
            if (running) Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun start() {
        if (running) return
        running = true
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    fun stop() {
        running = false
    }
}