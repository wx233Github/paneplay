package com.example.videocompare.diagnostics

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * 重组/布局计数与计时探针（诊断用，定位「哪一层在每帧付出代价」）。
 *
 * 本机无 Android 设备、取不到 Layout Inspector 与 recomposition 计数，而 `heap=` 只能量到
 * 「面板滑动 5MB/s、纯播放 0.7MB/s」这种总量级，指不到具体层。计数用 [hit]、
 * 计时用 [recordTime]，由位置循环按心跳把结果打进运行日志：
 * - 计数 ≈ 采样周期 × 帧率 → 该层每帧在重组；
 * - 计时给的是 **布局耗时**，用于区分「Compose 测量/布局慢」与「绘制/RenderThread 慢」。
 *
 * 计数器是**普通 Atomic**（非 Compose state），读取不会引入新的失效。定位完成后整体移除。
 */
object RecompositionProbe {
    private class Timer {
        val count = AtomicInteger()
        val totalNanos = AtomicLong()
        val maxNanos = AtomicLong()
    }

    private val counters = ConcurrentHashMap<String, AtomicInteger>(16)
    private val timers = ConcurrentHashMap<String, Timer>(4)

    /** 在 composable 体内调用：每次重组记一次。 */
    fun hit(tag: String) {
        counters.computeIfAbsent(tag) { AtomicInteger() }?.incrementAndGet()
    }

    /** 在 layout 修饰符里调用：记录一次测量+布局耗时。 */
    fun recordTime(tag: String, nanos: Long) {
        val timer = timers.computeIfAbsent(tag) { Timer() }
        timer.count.incrementAndGet()
        timer.totalNanos.addAndGet(nanos)
        var previous = timer.maxNanos.get()
        while (nanos > previous && !timer.maxNanos.compareAndSet(previous, nanos)) {
            previous = timer.maxNanos.get()
        }
    }

    /** 取走累计值并清零；无数据时返回 null。 */
    fun drain(): String? {
        val parts = StringBuilder()
        counters.forEach { (tag, counter) ->
            val value = counter.getAndSet(0)
            if (value > 0) {
                if (parts.isNotEmpty()) parts.append(' ')
                parts.append(tag).append('=').append(value)
            }
        }
        timers.forEach { (tag, timer) ->
            val count = timer.count.getAndSet(0)
            if (count > 0) {
                val avgMs = timer.totalNanos.getAndSet(0) / count / 1_000_000.0
                val maxMs = timer.maxNanos.getAndSet(0) / 1_000_000.0
                if (parts.isNotEmpty()) parts.append(' ')
                parts.append(tag).append(" n=").append(count)
                    .append(" avg=").append("%.1f".format(avgMs))
                    .append(" max=").append("%.1f".format(maxMs)).append("ms")
            }
        }
        return parts.ifEmpty { null }?.toString()
    }
}
