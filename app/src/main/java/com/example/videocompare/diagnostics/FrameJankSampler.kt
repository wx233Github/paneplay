package com.example.videocompare.diagnostics

import android.os.SystemClock
import android.view.Choreographer
import kotlin.math.max
import kotlin.math.min

/**
 * 运行时帧耗时采样器：Choreographer 逐帧测距，每 [WINDOW_MS] 汇总一行。
 *
 * 为什么不是「超过 32ms 就记一笔」：32ms 是**按 60Hz 猜的**阈值，而这台机器是 120Hz
 * （V2 面板），按 120Hz 算一帧只有 8.3ms，同一个阈值既漏判又误导。用户报的正是
 * 「与手机刷新率不匹配」，所以必须同时给出：显示刷新率、UI 实际帧率、帧耗时分布。
 * 现在每行输出 `ui=<实测fps>(<显示Hz>) p50/p90/p99/max slow=n/m
 * | <界面> n=<慢帧数> max=<最慢帧>`——既能量到「到底几帧」，也能定位在哪一屏。
 */
object FrameJankSampler {
    /** 汇总窗口：2.5s 与位置循环心跳同频，便于交叉比对 heap/重建 */
    private const val WINDOW_MS = 2_500L

    /** 超过此长度不算掉帧，而是采样中断（进程被冻结/息屏） */
    private const val GAP_THRESHOLD_MS = 2_000L

    /** 帧耗时直方图桶：1ms 一档，0..255ms；上限以上并入最后一档 */
    private const val BUCKET_COUNT = 256

    private const val FALLBACK_REFRESH_HZ = 60f

    /** 当前界面上下文：由 Compose 面板/设置页打开关闭时更新 */
    @Volatile
    var currentSurface: String = "idle"

    @Volatile private var running = false
    /**
     * 慢帧阈值用的刷新率：不是启动时的名义值，而是上一窗口实测到的主导刷新率。
     * 名义值在系统自适应降频后会把每一帧都判成慢帧（真机实测：显示掉到 60Hz 的
     * 十个窗口全是 `ui=60fps(120Hz) … slow=151/151`，阈值还是 120Hz 的 15ms，
     * 而 60Hz 下一帧本来就是 16ms）。
     */
    private var effectiveRefreshHz = FALLBACK_REFRESH_HZ
    /** 逐帧实际刷新率采样：判定「显示是否稳定在 120Hz」，而不是每次切模式时蹦一下 */
    private var refreshSample: () -> Float = { 0f }
    /** 刷新率缓存：Display.getRefreshRate() 是 Binder 调用，逐帧调它本身就是主要开销 */
    @Volatile private var cachedRefreshHz = 0f
    private var cachedRefreshAtMs = 0L
    private var lastFrameNanos = 0L

    // 统计窗口
    private var frameCount = 0
    private val buckets = IntArray(BUCKET_COUNT)
    private val surfaceSlow = HashMap<String, Int>()
    private val surfaceMax = HashMap<String, Int>()
    private val observedRates = HashMap<Int, Int>()
    private var windowStartMs = 0L

    /** 慢帧阈值：约 2 个 vsync（60Hz→31ms，120Hz→15ms），按实测刷新率算 */
    private val slowThresholdMs: Int
        get() = max(2, (1_000f / effectiveRefreshHz * 1.9f).toInt())

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            val nowMs = SystemClock.elapsedRealtime()
            if (lastFrameNanos != 0L) {
                val durMs = (frameTimeNanos - lastFrameNanos) / 1_000_000L
                if (durMs > GAP_THRESHOLD_MS) {
                    // 日志缺口定性：帧回调真停了（进程被冻结/息屏）还是日志开关被关。
                    // 判据——真机日志出现过 18.5s 一段「一行都没有」，连 50ms 位置循环的
                    // hb 心跳也消失；只看日志无法区分。帧真停时这里会打一行；只是开关被关
                    // 则 lastFrameNanos 照常更新、不触发本分支。
                    RuntimeLog.log("frame-gap ${durMs}ms surface=$currentSurface")
                    resetWindow()
                } else {
                    record(durMs, nowMs)
                }
            }
            lastFrameNanos = frameTimeNanos
            maybeReport(nowMs)
            if (running) Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private fun record(durMs: Long, nowMs: Long) {
        frameCount++
        buckets[min(durMs, (BUCKET_COUNT - 1).toLong()).toInt()]++
        if (durMs > slowThresholdMs) {
            surfaceSlow[currentSurface] = (surfaceSlow[currentSurface] ?: 0) + 1
        }
        if (durMs > (surfaceMax[currentSurface] ?: 0)) {
            surfaceMax[currentSurface] = durMs.toInt()
        }
        // 刷新率每秒采一次就够。逐帧采样时这里是主线程热点之一（Display.getRefreshRate 是 Binder
        // 调用，且会被 addViewOnFrame/configuration 变更触发），探针不该抬升被测量的对象。
        if (nowMs - cachedRefreshAtMs >= 1_000L) {
            cachedRefreshAtMs = nowMs
            cachedRefreshHz = refreshSample()
        }
        val rate = cachedRefreshHz.toInt()
        if (rate > 0) observedRates[rate] = (observedRates[rate] ?: 0) + 1
    }

    private fun maybeReport(now: Long) {
        if (windowStartMs == 0L) {
            windowStartMs = now
            return
        }
        if (now - windowStartMs < WINDOW_MS) return
        report(now)
    }

    /** 汇总并清零；不足一帧的窗口不打行。 */
    private fun report(nowMs: Long) {
        if (frameCount > 0) {
            // 本窗主导刷新率既是这一行该报的 Hz，也是下一窗慢帧阈值的基准
            // （每窗一调，窗口内的帧已经按旧值记过分，跨模式切换时只有第一窗偏一档）
            observedRates.maxByOrNull { it.value }?.key?.takeIf { it > 0 }?.let {
                effectiveRefreshHz = it.toFloat()
            }
            val elapsed = (nowMs - windowStartMs).coerceAtLeast(1L)
            val fps = frameCount * 1_000f / elapsed
            val slow = surfaceSlow.values.sum()
            val rt = Runtime.getRuntime()
            val usedMb = (rt.totalMemory() - rt.freeMemory()) shr 20
            val maxMb = rt.maxMemory() shr 20
            val surfaces = surfaceSlow.entries
                .sortedByDescending { it.value }
                .joinToString(" ") { (tag, count) -> "$tag n=$count max=${surfaceMax[tag] ?: 0}" }
            // 显示刷新率分布：只用 p50 帧耗时推不出「模式是否稳定」，这里直接给逐帧采样结果
            val disp = observedRates.entries
                .sortedByDescending { it.value }
                .take(2)
                .joinToString("+") { (hz, count) -> "${hz}Hz${count * 100 / frameCount}%" }
            RuntimeLog.log(
                "frame ui=${"%.0f".format(fps)}fps(${"%.0f".format(effectiveRefreshHz)}Hz) " +
                    "p50=${percentile(0.50)} p90=${percentile(0.90)} p99=${percentile(0.99)} " +
                    "max=${buckets.indexOfLast { it > 0 }} slow=$slow/$frameCount heap=${usedMb}M/${maxMb}M" +
                    " disp=$disp" + if (surfaces.isEmpty()) "" else " | $surfaces",
            )
        }
        resetWindow()
    }

    /** 直方图分位：返回该分位所在毫秒桶。 */
    private fun percentile(fraction: Double): Int {
        if (frameCount == 0) return 0
        val target = (frameCount * fraction).toInt()
        var acc = 0
        for (i in buckets.indices) {
            acc += buckets[i]
            if (acc >= target) return i
        }
        return buckets.indexOfLast { it > 0 }
    }

    private fun resetWindow() {
        frameCount = 0
        buckets.fill(0)
        surfaceSlow.clear()
        surfaceMax.clear()
        observedRates.clear()
        windowStartMs = SystemClock.elapsedRealtime()
    }

    fun start(refreshSample: () -> Float) {
        if (running) return
        this.refreshSample = refreshSample
        val nominal = refreshSample()
        effectiveRefreshHz = if (nominal > 1f) nominal else FALLBACK_REFRESH_HZ
        running = true
        resetWindow()
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    fun stop() {
        running = false
        report(SystemClock.elapsedRealtime())
    }
}
