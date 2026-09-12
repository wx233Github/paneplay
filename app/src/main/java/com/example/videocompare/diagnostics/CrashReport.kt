package com.example.videocompare.diagnostics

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
)

object CrashReportFormatter {
    fun format(snapshot: CrashReportSnapshot): String = buildString {
        appendLine("Video Compare crash report")
        appendLine("timestamp=${snapshot.timestamp}")
        appendLine("app=${snapshot.appVersion} android=${snapshot.androidVersion} device=${snapshot.device}")
        appendLine("thread=${snapshot.thread}")
        // 现场读数：两次 OOM 的报告都只有栈，只能看到「崩在哪」，看不到「堆被谁占满」。
        // 栈本身无法归因（两次崩点毫无关系 = 谁分配谁倒），现场读数才能。
        snapshot.state.forEach { appendLine("state=$it") }
        snapshot.recentEvents.forEach { appendLine("event=$it") }
        appendLine("stacktrace=")
        append(snapshot.throwable.stackTraceToString())
    }
}
