package com.example.videocompare.diagnostics

import android.os.SystemClock
import android.view.Choreographer
import kotlin.math.max

/**
 * 运行时帧耗时采样器：Choreographer 逐帧测距。
 * 每帧若渲染超过 [JANK_THRESHOLD_MS]（掉帧）就记一条 RuntimeLog，附带当前界面
 * tag（panel/settings/toolbar/idle），精确抓「在哪个界面掉帧」——比汇总更能定位。
 */
object FrameJankSampler {
    /** 60Hz 一帧 16.7ms；>32ms 即至少掉 1 帧 */
    private const val JANK_THRESHOLD_MS = 32L

    /** 当前界面上下文：由 Compose 面板/设置页打开关闭时更新 */
    @Volatile
    var currentSurface: String = "idle"

    @Volatile private var running = false
    private var lastFrameNanos = 0L
    private var maxJankMs = 0

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (lastFrameNanos != 0L) {
                val durMs = (frameTimeNanos - lastFrameNanos) / 1_000_000L
                if (durMs > JANK_THRESHOLD_MS) {
                    maxJankMs = max(maxJankMs, durMs.toInt())
                    RuntimeLog.log("jank[@${currentSurface}] ${durMs}ms")
                }
            }
            lastFrameNanos = frameTimeNanos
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