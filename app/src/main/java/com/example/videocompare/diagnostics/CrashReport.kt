package com.example.videocompare.diagnostics

data class CrashReportSnapshot(
    val timestamp: String,
    val appVersion: String,
    val androidVersion: String,
    val device: String,
    val thread: String,
    val throwable: Throwable,
    val recentEvents: List<String>,
)

object CrashReportFormatter {
    fun format(snapshot: CrashReportSnapshot): String = buildString {
        appendLine("Video Compare crash report")
        appendLine("timestamp=${snapshot.timestamp}")
        appendLine("app=${snapshot.appVersion} android=${snapshot.androidVersion} device=${snapshot.device}")
        appendLine("thread=${snapshot.thread}")
        snapshot.recentEvents.forEach { appendLine("event=$it") }
        appendLine("stacktrace=")
        append(snapshot.throwable.stackTraceToString())
    }
}
