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
        // 语义/布局/指针输入：坐标与边界查询的发起者就在这三个包里
        // （SemanticsNode / SemanticsModifierNodeKt / LayoutCoordinatesKt / PointerInputEventProcessor），
        // 上一轮没列它们，于是最外层只能看到 AndroidUiDispatcher 这个「Compose 干活入口」。
        "androidx.compose.ui.semantics.",
        "androidx.compose.ui.layout.",
        "androidx.compose.ui.input.pointer.",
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
        !isSelf(frame.className) && interestingPrefixes.any { frame.className.startsWith(it) }

    /**
     * Compose 自己的管线类：它们是「机制」，不是「发起者」。
     *
     * 上一轮把最外层兴趣帧当发起者，结果几乎所有坐标查询的最外层都是
     * `AndroidUiDispatcher$dispatchCallback$1.doFrame`（Compose 干活的入口），
     * 或者命中的是 `NodeCoordinator.localBoundingBoxOf` 这类同管线包装层，
     * 仍是看不出**谁**触发了这次查询。这里把管线类排除出「命名帧」，
     * 剩下能当发起者的就只有应用代码、Compose 公共 API（语义/布局/指针输入）与子系统。
     */
    private val plumbingClassNames = setOf(
        "androidx.compose.ui.platform.AndroidUiDispatcher",
        "androidx.compose.ui.platform.AndroidUiFrameClock",
        "androidx.compose.ui.platform.AndroidComposeView",
        "androidx.compose.ui.platform.AndroidViewsHandler",
        "androidx.compose.ui.platform.GraphicsLayerOwnerLayer",
        "androidx.compose.ui.platform.RenderNodeLayer",
        "androidx.compose.ui.node.NodeCoordinator",
        "androidx.compose.ui.node.LayoutNode",
    )

    private fun isPlumbing(frame: StackTraceElement): Boolean =
        ClassNameFilter.matches(frame.className, plumbingClassNames) ||
            frame.className.startsWith("androidx.compose.ui.graphics.layer.")

    /**
     * 类名集合匹配，**含嵌套类**。
     *
     * ⚠ 只写 `className in set` 会漏掉所有嵌套类：探针自己的 `FrameJankSampler$frameCallback$1`
     * 与被排除的管线类 `AndroidUiDispatcher$dispatchCallback$1` / `AndroidComposeView$snapshotObserver$1`
     * 都是嵌套类，精确匹配一律 miss。真机日志里两个后果都能看到：
     * - 探针自身 `FrameJankSampler$frameCallback$1.doFrame` 占 6~9% 主线程样本（上面注释
     *   明说「探针不算热点」，实际根本没排掉），把真实热点挤掉；
     * - 「排除管线类后能当发起者的就只有应用代码/公共 API」这条意图失效——几乎所有行的
     *   最外层仍是被点名要排掉的 `AndroidUiDispatcher$dispatchCallback$1.doFrame`。
     */
    private fun isSelf(className: String): Boolean = ClassNameFilter.matches(className, selfClassNames)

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
        // 输出「叶子 ⟸ 首个命名调用方 ⟸ 最外层命名帧」三段：
        // - 叶子 = 当下在干什么（可以是管线类，如 GraphicsLayerOwnerLayer.updateMatrix）；
        // - 首个命名调用方 = 往上越过管线后第一个非管线帧，即**谁发起了它**；
        // - 最外层 = 站在整条栈顶上的是谁（子系统 / 应用回调）。
        val leafIndex = stack.indexOfFirst { isInteresting(it) }
        if (leafIndex < 0) return
        var midIndex = -1
        var entryIndex = -1
        for (i in stack.indices) {
            if (!isInteresting(stack[i]) || isPlumbing(stack[i])) continue
            if (i > leafIndex && midIndex < 0) midIndex = i
            entryIndex = i
        }
        val leaf = shortName(stack[leafIndex])
        val segments = mutableListOf(leaf)
        if (midIndex >= 0) segments += shortName(stack[midIndex])
        // entryIndex 可能等于 midIndex（只有一层命名帧），去重后不再重复追加
        if (entryIndex >= 0 && entryIndex != midIndex) segments += shortName(stack[entryIndex])
        val key = segments.joinToString(" ⟸ ")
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

/**
 * 类名集合匹配（含嵌套类），抽成纯 Kotlin 以便单测。
 *
 * 缺陷与后果写在 [MainThreadSampler.isSelf] 的 KDoc 里；这里只负责「一个类名是否属于该集合」。
 */
internal object ClassNameFilter {
    fun matches(className: String, names: Set<String>): Boolean =
        names.any { className == it || className.startsWith("$it$") }
}
