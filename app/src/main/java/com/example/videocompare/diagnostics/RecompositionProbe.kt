package com.example.videocompare.diagnostics

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * 重组/绘制计数探针（诊断用，定位「哪一层在每帧重组」）。
 *
 * 本机无 Android 设备、取不到 Layout Inspector 与 recomposition 计数，而
 * `heap=` 只能量到「面板滑动 7.4MB/s、纯播放 0.5MB/s」这种总量级，指不到具体层。
 * 在待查 composable 体里调 [hit]，由位置循环按心跳把计数打进运行日志：
 * 计数 ≈ 采样周期 × 帧率 即说明该层每帧都在重组。
 *
 * 计数器是**普通 int**（非 Compose state），读取不会引入新的失效。定位完成后应整体移除。
 */
object RecompositionProbe {
    private val counters = ConcurrentHashMap<String, AtomicInteger>(16)

    /** 在 composable 体内调用：每次重组记一次。 */
    fun hit(tag: String) {
        counters.computeIfAbsent(tag) { AtomicInteger() }?.incrementAndGet()
    }

    /** 取走累计值并清零；返回 `panel=150 group=12` 形式，空时返回 null。 */
    fun drain(): String? {
        if (counters.isEmpty()) return null
        val parts = StringBuilder()
        counters.forEach { (tag, counter) ->
            val value = counter.getAndSet(0)
            if (value > 0) {
                if (parts.isNotEmpty()) parts.append(' ')
                parts.append(tag).append('=').append(value)
            }
        }
        return parts.ifEmpty { null }?.toString()
    }
}
