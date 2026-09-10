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
        // 取我们自己的帧 + 调用它的一侧。原来只看 index-1..index+2，结果只看到
        // 「rotateY←updateMatrix←getMatrix←mapBounds」这种框架内部链，看不到**谁在调 mapBounds**。
        // 现改为：leaf（具体在干什么）+ 向上第 6 帧（谁发起的），两者组合成 key。
        val index = stack.indexOfFirst { frame -> interestingPrefixes.any { frame.className.startsWith(it) } }
        if (index < 0) return
        val leaf = stack[index].let { it.className.substringAfterLast('.') + "." + it.methodName }
        val callerIndex = minOf(stack.size - 1, index + 6)
        val caller = stack[callerIndex].let { it.className.substringAfterLast('.') + "." + it.methodName }
        val key = if (callerIndex == index) leaf else "$leaf ⟸ $caller"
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
