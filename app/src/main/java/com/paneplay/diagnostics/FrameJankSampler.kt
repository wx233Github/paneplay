package com.paneplay.diagnostics

import android.os.SystemClock
import android.view.Choreographer
import kotlin.math.max

/** 帧耗时直方图桶：1ms 一档，0..255ms；上限以上并入最后一档 */
private const val BUCKET_COUNT = 256

/** 取不到实测刷新率时的回退值（60Hz 是保底，绝大多数设备不会更低） */
private const val FALLBACK_REFRESH_HZ = 60f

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

    /** 当前界面上下文：由 Compose 面板/设置页打开关闭时更新 */
    @Volatile
    var currentSurface: String = "idle"

    @Volatile private var running = false

    /** 逐帧实际刷新率采样：判定「显示是否稳定在 120Hz」，而不是每次切模式时蹦一下 */
    private var refreshSample: () -> Float = { 0f }

    /** 刷新率缓存：Display.getRefreshRate() 是 Binder 调用，逐帧调它本身就是主要开销 */
    @Volatile private var cachedRefreshHz = 0f
    private var cachedRefreshAtMs = 0L
    private var lastFrameNanos = 0L

    // 统计窗口：聚合与阈值判定全在 FrameJankWindow（纯 Kotlin，可单测）
    private val window = FrameJankWindow()
    private var windowStartMs = 0L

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
        // 刷新率每秒采一次就够。逐帧采样时这里是主线程热点之一（Display.getRefreshRate 是 Binder
        // 调用，且会被 addViewOnFrame/configuration 变更触发），探针不该抬升被测量的对象。
        if (nowMs - cachedRefreshAtMs >= 1_000L) {
            cachedRefreshAtMs = nowMs
            cachedRefreshHz = refreshSample()
        }
        window.add(durMs.toInt(), currentSurface, cachedRefreshHz.toInt())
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
        val s = window.summarize()
        if (s.frameCount > 0) {
            val elapsed = (nowMs - windowStartMs).coerceAtLeast(1L)
            val fps = s.frameCount * 1_000f / elapsed
            val rt = Runtime.getRuntime()
            val usedMb = (rt.totalMemory() - rt.freeMemory()) shr 20
            val maxMb = rt.maxMemory() shr 20
            val surfaces = s.surfaces
                .filter { it.slowCount > 0 }
                .joinToString(" ") { "${it.tag} n=${it.slowCount} max=${it.maxMs}" }
            // 显示刷新率分布：只用 p50 帧耗时推不出「模式是否稳定」，这里直接给逐帧采样结果
            val disp = s.rateDistribution
                .joinToString("+") { (hz, count) -> "${hz}Hz${count * 100 / s.frameCount}%" }
            // 多刷新率口径的窗口里阈值不唯一（LTPO 在进/退播放页会掉 60Hz），所以除了主口径
            // 的 threshold=，另报各口径下的慢帧数：`slow=4/281 threshold=15ms slow@60=0`。
            // 不报的话「slow 里有多少是被错阀的 60Hz 标准帧」只能靠事后估算。
            val byRate = if (s.slowByRate.size <= 1) "" else s.slowByRate.entries
                .sortedByDescending { it.value }
                .joinToString(" ") { "slow@${it.key}Hz=${it.value}" }
            RuntimeLog.log(
                "frame ui=${"%.0f".format(fps)}fps(${s.effectiveRefreshHz}Hz) " +
                    "p50=${s.p50} p90=${s.p90} p99=${s.p99} " +
                    "max=${s.maxMs} slow=${s.slowCount}/${s.frameCount} threshold=${s.slowThresholdMs}ms " +
                    (if (byRate.isEmpty()) "" else "$byRate ") +
                    "heap=${usedMb}M/${maxMb}M" +
                    " disp=$disp" + if (surfaces.isEmpty()) "" else " | $surfaces",
            )
        }
        resetWindow()
    }

    private fun resetWindow() {
        window.reset()
        windowStartMs = SystemClock.elapsedRealtime()
    }

    fun start(refreshSample: () -> Float) {
        if (running) return
        this.refreshSample = refreshSample
        running = true
        resetWindow()
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    fun stop() {
        running = false
        report(SystemClock.elapsedRealtime())
    }
}

/**
 * 一个汇总窗口内的帧样本聚合：直方图、分位、慢帧归属、刷新率分布。
 *
 * 抽成纯 Kotlin 类是为了钉住一条曾经的**同源缺陷**：慢帧阈值读的是「上一窗」的刷新率，
 * 而行尾打印的 Hz 读的是「本窗」主导刷新率。切刷新率的窗口于是系统性失真——真机日志
 * 出现过标签写 60Hz、p99=22ms，却 `slow=107/189`：按 60Hz 阈值（31ms）最多 2 帧能算慢，
 * 只有按上一窗的 120Hz 阈值（15ms）才解释得通。进/退播放页恰好就是切 60↔120Hz 的时刻，
 * 所以那两个窗口的 `slow=` 一直是废数。
 *
 * 现在两条口径都出自本窗主导刷新率：慢帧数在 [summarize] 时按同一阈值算，
 * 采样期间不做任何阈值判定——不存在「用旧阈值记、用新值打印」的缝。
 */
internal class FrameJankWindow {
    private var frameCount = 0
    private val buckets = IntArray(BUCKET_COUNT)

    /**
     * 每「界面 × 刷新率」一张直方图。
     *
     * 慢帧必须**按该帧自己的刷新率**判，不能按整窗主导刷新率判：LTPO 面板在进/退播放页
     * 那两拍会掉到 60Hz，而 60Hz 的标准帧长是 16.6ms——用整窗 120Hz 的阈值（15ms）去判，
     * 每一帧 60Hz 标准帧都被记成慢帧。真机日志里 `slow=37/243 disp=120Hz75%+60Hz24%`
     * 与 `slow=34/248 disp=120Hz83%+60Hz16%` 正是这种窗口，而它们恰好就是入场动画那两拍。
     */
    private val rateBuckets = HashMap<Int, HashMap<String, IntArray>>()

    /** 逐帧实际刷新率采样：判定「显示是否稳定」，而不是每次切模式时蹦一下 */
    private val observedRates = HashMap<Int, Int>()

    fun add(durMs: Int, surface: String, refreshHz: Int) {
        val bucket = durMs.coerceIn(0, BUCKET_COUNT - 1)
        frameCount++
        buckets[bucket]++
        rateBuckets.getOrPut(refreshHz) { HashMap() }
            .getOrPut(surface) { IntArray(BUCKET_COUNT) }[bucket]++
        if (refreshHz > 0) observedRates[refreshHz] = (observedRates[refreshHz] ?: 0) + 1
    }

    /** 该刷新率下的慢帧阈值；无采样（0）时回退到 60Hz 口径。 */
    private fun thresholdFor(refreshHz: Int): Int =
        slowThresholdMs((refreshHz.takeIf { it > 0 } ?: FALLBACK_REFRESH_HZ.toInt()).toFloat())

    fun summarize(): Summary {
        val hz = observedRates.maxByOrNull { it.value }?.key?.takeIf { it > 0 }
        // 阈值与行尾的 Hz 必须出自**同一个数**：以前前者读上一窗、后者读本窗，
        // 切刷新率的窗口（正好是进/退播放页那两拍）系统性失真。
        val effectiveHz = hz ?: FALLBACK_REFRESH_HZ.toInt()
        val threshold = slowThresholdMs(effectiveHz.toFloat())
        // 逐帧按自身刷新率判慢，再按界面归并
        val surfaceStats = HashMap<String, SurfaceStat>()
        // 只报有慢帧的刷新率口径，供读数自证（多口径窗口下阈值不唯一）
        val slowByRate = HashMap<Int, Int>()
        for ((rate, surfaces) in rateBuckets) {
            val th = thresholdFor(rate)
            for ((tag, hist) in surfaces) {
                val slow = (th + 1 until BUCKET_COUNT).sumOf { hist[it] }
                val maxMs = hist.indexOfLast { it > 0 }.coerceAtLeast(0)
                if (slow > 0) slowByRate[rate] = (slowByRate[rate] ?: 0) + slow
                val prev = surfaceStats[tag]
                surfaceStats[tag] = SurfaceStat(
                    tag = tag,
                    slowCount = (prev?.slowCount ?: 0) + slow,
                    maxMs = maxOf(prev?.maxMs ?: 0, maxMs),
                )
            }
        }
        val surfaces = surfaceStats.values.sortedByDescending { it.slowCount }
        return Summary(
            frameCount = frameCount,
            p50 = percentile(0.50),
            p90 = percentile(0.90),
            p99 = percentile(0.99),
            maxMs = buckets.indexOfLast { it > 0 }.coerceAtLeast(0),
            // 每帧只归一个界面，故逐界面相加即总数，与打印的分解自洽
            slowCount = surfaces.sumOf { it.slowCount },
            slowThresholdMs = threshold,
            // 打印用值：与阈值同源（见上）。无实测刷新率时回落 60Hz。
            effectiveRefreshHz = effectiveHz,
            surfaces = surfaces,
            slowByRate = slowByRate,
            rateDistribution = observedRates.entries
                .sortedByDescending { it.value }
                .take(2)
                .map { it.key to it.value },
        )
    }

    fun reset() {
        frameCount = 0
        buckets.fill(0)
        rateBuckets.clear()
        observedRates.clear()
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
        return buckets.indexOfLast { it > 0 }.coerceAtLeast(0)
    }

    internal data class SurfaceStat(
        val tag: String,
        val slowCount: Int,
        val maxMs: Int
    )

    internal data class Summary(
        val frameCount: Int,
        val p50: Int,
        val p90: Int,
        val p99: Int,
        val maxMs: Int,
        val slowCount: Int,
        val slowThresholdMs: Int,
        /**
         * 阈值与行尾 Hz 的**唯一来源**（无实测刷新率时为 [FALLBACK_REFRESH_HZ]）。
         *
         * 只留一个值不是省字段：以前「判定用上一窗主导 Hz」「打印用本窗主导 Hz」是两个值，
         * 切刷新率的窗口（进/退播放页）里两者不一致 → `slow=` 系统性虚高。
         */
        val effectiveRefreshHz: Int,
        val surfaces: List<SurfaceStat>,
        /**
         * 各刷新率口径下的慢帧数（只含有慢帧的口径）。
         *
         * 关掉「用整窗主导 Hz 判每一帧」之后，一个窗口里可能同时有 120Hz 与 60Hz 两种
         * 阈值，单报一个 `threshold=` 会再次变成误导——这张表就是让读数自证来源。
         */
        val slowByRate: Map<Int, Int>,
        val rateDistribution: List<Pair<Int, Int>>,
    )

    companion object {
        /** 慢帧阈值：约 2 个 vsync（60Hz→31ms，120Hz→15ms） */
        fun slowThresholdMs(refreshHz: Float): Int = max(2, (1_000f / refreshHz * 1.9f).toInt())
    }
}
