package com.guanlan.compare.diagnostics

data class CrashReportSnapshot(
    val timestamp: String,
    val appVersion: String,
    val androidVersion: String,
    val device: String,
    val thread: String,
    val throwable: Throwable,
    val recentEvents: List<String>,
    /** 崩溃瞬间的内存/进程状态读数（由宿主注入，避免崩溃报告里只有栈没有现场）。 */
    val state: List<String> = emptyList(),
    /**
     * 包标识：`版本 · 变体 · 安装于 <时间>`。
     *
     * 为什么必须有：`versionName` 恒为 `0.1.0`，同一天出的多轮包写出来**完全一样** ——
     * 拿到一份崩溃报告无从判断它来自哪个包（2026-09-22 实际踩过：一份 02:12 的旧崩溃
     * 被当成新包的崩溃，白跑一轮）。安装时间每次覆盖安装都会变，是唯一廉价可靠的判据。
     */
    val buildStamp: String = "",
)

object CrashReportFormatter {
    fun format(snapshot: CrashReportSnapshot): String = buildString {
        appendLine("Video Compare crash report")
        appendLine("timestamp=${snapshot.timestamp}")
        appendLine("app=${snapshot.appVersion} android=${snapshot.androidVersion} device=${snapshot.device}")
        // 可判新旧包的标识，必须紧挨 timestamp：判「这份报告是不是这次安装之后产生的」
        // 全靠这两行对比（见 buildStamp 的说明）。
        if (snapshot.buildStamp.isNotBlank()) appendLine("build=${snapshot.buildStamp}")
        appendLine("thread=${snapshot.thread}")
        // 现场读数：两次 OOM 的报告都只有栈，只能看到「崩在哪」，看不到「堆被谁占满」。
        // 栈本身无法归因（两次崩点毫无关系 = 谁分配谁倒），现场读数才能。
        snapshot.state.forEach { appendLine("state=$it") }
        snapshot.recentEvents.forEach { appendLine("event=$it") }
        appendLine("stacktrace=")
        append(snapshot.throwable.stackTraceToString())
    }
}
