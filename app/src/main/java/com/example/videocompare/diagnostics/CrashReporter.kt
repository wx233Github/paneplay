package com.example.videocompare.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Looper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CrashReporter(private val context: Context) {
    private val preferences = context.getSharedPreferences("crash_report", Context.MODE_PRIVATE)
    private val events = ArrayDeque<String>()

    /** 最近一次系统级退出摘要；无 Java 崩溃栈时它是唯一的取证来源。 */
    private var recentSystemExit: String? = null

    fun record(event: String) {
        if (events.size >= 40) events.removeFirst()
        events.addLast(event)
    }

    /**
     * 现场读数注入点：崩溃时内存已满，这里的实现必须廉价且全程 runCatching
     * （分配失败会掩盖原始崩溃）。由 MainActivity 在 onCreate 注入。
     */
    var stateProvider: (() -> List<String>)? = null

    fun install() {
        recordRecentSystemExit()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { save(thread, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    /**
     * 采集系统级异常退出（ANR / 崩溃 / native 崩溃 / 低内存杀死）。
     *
     * pid 必须传 0（整个应用的历史退出原因）：传 `Process.myPid()` 查的是「当前活着这个
     * pid 的旧记录」，被系统 SIGKILL 的那次 pid 不同 → 永远查不到（用户报「崩溃报告导不出」
     * 的根因之一）。native abort / 低内存被杀也不走 Java 的 uncaught handler，
     * 只有这条路能拿到。
     */
    private fun recordRecentSystemExit() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
        val infos = runCatching {
            manager.getHistoricalProcessExitReasons(context.packageName, 0, 5)
        }.getOrDefault(emptyList())
        val info = infos.firstOrNull {
            it.reason != ApplicationExitInfo.REASON_USER_REQUESTED &&
                it.reason != ApplicationExitInfo.REASON_OTHER
        } ?: return
        recentSystemExit = systemExitSummary(info)
        record("上次系统级退出: $recentSystemExit")
    }

    private fun systemExitSummary(info: ApplicationExitInfo): String {
        val time = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date(info.timestamp))
        return buildString {
            append(systemExitReason(info.reason)).append(" @").append(time)
            if (info.description != null) append(" · ").append(info.description)
            append(" (pid ").append(info.pid).append(')')
        }
    }

    /**
     * 系统退出原因。
     *
     * `REASON_OTHER(13)` 在本项目里**几乎总是「用户手动划掉/系统的 o-stop」而非崩溃**
     * （0008 日志实证：`reason=13 … due to o-stop(40)`，那是系统回收，不是异常退出）。
     * 原来把它当「有崩溃记录」会让导出按钮常亮、把真正的崩溃淹没。
     */
    private fun systemExitReason(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_CRASH -> "崩溃"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "Native崩溃"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "低内存杀死"
        ApplicationExitInfo.REASON_OTHER -> "系统回收（非崩溃）"
        else -> "reason=$reason"
    }

    fun hasReport(): Boolean = preferences.contains(KEY)

    fun read(): String? = preferences.getString(KEY, null)

    /**
     * 导出/展示用报告：Java 崩溃栈优先；无栈时回落到系统级退出摘要。
     * native 崩溃与低内存被杀没有 Java 栈，以往这里返回 null → 导出按钮置灰、无从取证。
     */
    fun exportableReport(): String =
        read() ?: recentSystemExit?.let { "无 Java 崩溃栈（native 崩溃或系统杀死）\n系统级退出: $it" } ?: ""

    fun hasExportableReport(): Boolean = exportableReport().isNotBlank()

    fun clear() {
        preferences.edit().remove(KEY).apply()
    }

    private fun save(thread: Thread, throwable: Throwable) {
        val snapshot = CrashReportSnapshot(
            timestamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US).format(Date()),
            appVersion = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown",
            androidVersion = Build.VERSION.SDK_INT.toString(),
            device = "${Build.MANUFACTURER} ${Build.MODEL}",
            thread = if (thread === Looper.getMainLooper().thread) "main" else thread.name,
            throwable = throwable,
            state = runCatching { stateProvider?.invoke() }.getOrNull().orEmpty(),
            recentEvents = events.toList(),
        )
        preferences.edit().putString(KEY, CrashReportFormatter.format(snapshot)).commit()
    }

    private companion object {
        const val KEY = "last_report"
    }
}
