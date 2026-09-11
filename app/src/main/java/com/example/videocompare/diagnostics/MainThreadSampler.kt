package com.example.videocompare.diagnostics

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * 主线程栈采样器（诊断用）：后台线程按固定间隔抓主线程调用栈，统计热点帧。
 *
 * 为什么需要它：本机无 Android 设备，拿不到 Studio Profiler；而运行日志只能证明
 * 「组合没重跑、堆在涨」，证明不了**时间花在哪个函数**。真机排查已连续多轮靠假设
 * 推进，全部被自己采到的数据否证——这个采样器把「时间花在哪」变成直接读数：
 * - 若热点是 `LayoutNode.measure` / `Paragraph` / `LazyLayout` → 代价在测量或文本布局；
 * - 若热点是 `Recomposer` / composable → 代价在组合；
 * - 若热点是绘制（`DrawScope`/`RenderNode`）或**样本几乎为空** → 主线程没干活，
 *   代价在 RenderThread/GPU 侧，方向要换。
 *
 * 只在日志开关打开时工作，开销为零成本路径。
 */
object MainThreadSampler {
    /** 采样间隔：10ms ≈ 每窗口 250 个样本 */
    private const val INTERVAL_MS = 10L

    /** 每窗口输出的热点条数 */
    private const val TOP_N = 6

    private val mainThread: Thread? = android.os.Looper.getMainLooper()?.thread

    /** 只保留我们自己代码 + Compose 关键框架帧，避免 java/art 噪声淹没 */
    private val interestingPrefixes = listOf(
        "com.example.videocompare",
        "androidx.compose.ui.node.",
        "androidx.compose.ui.text.",
        "androidx.compose.foundation.lazy.",
        "androidx.compose.ui.platform.",
    )

    /**
     * 探针自身的类不算热点：它们是被测对象之外的开销，混进来会挤掉真实热点
     * （真机日志里 FrameJankSampler 自己占 0.9~5.6%）。
     */
    private val selfClassNames = setOf(
        "com.example.videocompare.diagnostics.FrameJankSampler",
        "com.example.videocompare.diagnostics.MainThreadSampler",
        "com.example.videocompare.diagnostics.RecompositionProbe",
        "com.example.videocompare.diagnostics.RuntimeLog",
    )

    private fun isInteresting(frame: StackTraceElement): Boolean =
        frame.className !in selfClassNames && interestingPrefixes.any { frame.className.startsWith(it) }

    private fun shortName(frame: StackTraceElement): String =
        frame.className.substringAfterLast('.') + "." + frame.methodName

    private val hits = ConcurrentHashMap<String, AtomicInteger>(64)
    @Volatile private var running = false
    private var worker: Thread? = null

    fun start() {
        if (running) return
        val target = mainThread ?: return
        running = true
        worker = Thread({
            while (running) {
                if (RuntimeLog.enabled) {
                    runCatching { sample(target) }
                }
                runCatching { Thread.sleep(INTERVAL_MS) }
            }
        }, "main-thread-sampler").apply { isDaemon = true; start() }
    }

    private fun sample(target: Thread) {
        val stack = target.stackTrace
        if (stack.isEmpty()) return
        // 输出「叶子 ⟸ 中段 ⟸ 最外层兴趣帧」三段：
        // - 叶子 = 当下在干什么；
        // - 中段（向上第 3 帧）= 跳掉 mapBounds/getMatrix 这类同包包装层；
        // - 最外层 = **谁发起的**（上一轮只给固定深度 index+6，命中的仍是框架内部链
        //   `localBoundingBoxOf`，看不出是语义机器还是我们自己在调，下一轮必须有定论）。
        val leafIndex = stack.indexOfFirst { isInteresting(it) }
        if (leafIndex < 0) return
        val entryIndex = stack.indexOfLast { isInteresting(it) }
        val midIndex = minOf(entryIndex, leafIndex + 3)
        val leaf = shortName(stack[leafIndex])
        val mid = shortName(stack[midIndex])
        val entry = shortName(stack[entryIndex])
        val key = when {
            entryIndex == leafIndex -> leaf
            entryIndex == midIndex -> "$leaf ⟸ $mid"
            midIndex == leafIndex -> "$leaf ⟸ $entry"
            else -> "$leaf ⟸ $mid ⟸ $entry"
        }
        hits.computeIfAbsent(key) { AtomicInteger() }?.incrementAndGet()
    }

    /** 取走本窗口热点并清零；无样本返回 null。 */
    fun drain(): String? {
        if (hits.isEmpty()) return null
        val total = hits.values.sumOf { it.get() }
        val top = hits.entries
            .map { it.key to it.value.getAndSet(0) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(TOP_N)
        // 已清空计数器的条目保留在 map 里是浪费，顺手收敛
        hits.entries.removeIf { it.value.get() == 0 }
        if (top.isEmpty()) return null
        val body = top.joinToString(" | ") { (key, count) ->
            "$key ${count * 100 / maxOf(1, total)}%(x$count)"
        }
        return "samples=$total $body"
    }

    fun stop() {
        running = false
        worker?.interrupt()
        worker = null
    }
}
