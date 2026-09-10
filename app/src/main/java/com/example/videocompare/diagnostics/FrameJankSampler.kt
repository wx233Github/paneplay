package com.example.videocompare.diagnostics

import android.os.SystemClock
import android.view.Choreographer
import kotlin.math.max

/**
 * 运行时帧耗时采样器：Choreographer 逐帧测距。
 * 掉帧（>32ms）按「当前界面 tag + 连续 burst」合并记录为
 * `jank[@panel] x3 max=52ms`——既精确定位「在哪滑掉帧」，又不刷屏淹没其它日志。
 */
object FrameJankSampler {
    /** 60Hz 一帧 16.7ms；>32ms 即至少掉 1 帧 */
    private const val JANK_THRESHOLD_MS = 32L

    /** 超过此长度不算掉帧，而是采样中断（进程被冻结/息屏/日志开关关闭） */
    private const val GAP_THRESHOLD_MS = 2_000L

    /** 当前界面上下文：由 Compose 面板/设置页打开关闭时更新 */
    @Volatile
    var currentSurface: String = "idle"

    @Volatile private var running = false
    private var lastFrameNanos = 0L

    // burst 聚合
    private var burstSurface = ""
    private var burstCount = 0
    private var burstMaxMs = 0

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (lastFrameNanos != 0L) {
                val durMs = (frameTimeNanos - lastFrameNanos) / 1_000_000L
                if (durMs > GAP_THRESHOLD_MS) {
                    // 日志缺口定性：帧回调真停了（进程被冻结/息屏）还是日志开关被关。
                    // 判据——真机日志里出现过 18.5s 一段「一行都没有」，连 50ms 位置循环的
                    // hb 心跳也消失；只看日志无法区分「帧停了」和「日志关了」。
                    // 帧真停时这里会打一行；只是开关被关则 lastFrameNanos 照常更新、不触发本分支。
                    RuntimeLog.log("frame-gap ${durMs}ms surface=$currentSurface")
                    flushBurst()
                    lastFrameNanos = frameTimeNanos
                    if (running) Choreographer.getInstance().postFrameCallback(this)
                    return
                }
                if (durMs > JANK_THRESHOLD_MS) {
                    // 归属变化则先结算上一 burst
                    if (burstSurface.isNotEmpty() && burstSurface != currentSurface) flushBurst()
                    burstSurface = currentSurface
                    burstCount++
                    burstMaxMs = max(burstMaxMs, durMs.toInt())
                } else {
                    // 连续帧恢复则当前 burst 结算
                    if (burstCount > 0) flushBurst()
                }
            }
            lastFrameNanos = frameTimeNanos
            if (running) Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private fun flushBurst() {
        if (burstCount > 0) {
            // 附堆用量：本机无 adb/无法取 logcat，GC 只能靠日志里「堆量爬升→骤降且与 jank 同点」
            // 的锯齿判定。只在结算时算一次，不进逐帧路径。
            val rt = Runtime.getRuntime()
            val usedMb = (rt.totalMemory() - rt.freeMemory()) shr 20
            val maxMb = rt.maxMemory() shr 20
            RuntimeLog.log("jank[@${burstSurface}] x$burstCount max=${burstMaxMs}ms heap=${usedMb}M/${maxMb}M")
        }
        burstSurface = ""
        burstCount = 0
        burstMaxMs = 0
    }

    fun start() {
        if (running) return
        running = true
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    fun stop() {
        running = false
        flushBurst()
    }
}