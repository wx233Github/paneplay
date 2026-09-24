package com.guanlan.compare.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Looper
import com.guanlan.compare.BuildConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CrashReporter(
    private val context: Context,
    /** 系统级退出记录的时间来源，测试可注入（真机用 `System.currentTimeMillis`）。 */
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    private val preferences = context.getSharedPreferences("crash_report", Context.MODE_PRIVATE)
    private val events = ArrayDeque<String>()

    /** 最近一次系统级退出摘要；无 Java 崩溃栈时它是唯一的取证来源。 */
    private var recentSystemExit: String? = null

    /** 上面那条退出记录的原生栈摘要（tombstone）；非原生崩溃或取不到时为 null。 */
    private var recentSystemExitTrace: String? = null

    /** 上面那条退出记录的时间戳（系统时钟毫秒）：导出时记下它，重启后据此判「是否已处理过」。 */
    private var systemExitTimestamp: Long = 0L

    fun record(event: String) {
        if (events.size >= 40) events.removeFirst()
        events.addLast(event)
    }

    /**
     * 现场读数注入点：崩溃时内存已满，这里的实现必须廉价且全程 runCatching
     * （分配失败会掩盖原始崩溃）。由 MainActivity 在 onCreate 注入。
     */
    var stateProvider: (() -> List<String>)? = null

    /**
     * 本次安装的时间（`lastUpdateTime`，毫秒）；取不到返回 0。
     *
     * 测试可注入 —— Robolectric 下该字段恒为 0，不注入就测不了「换包后旧报告作废」这条。
     */
    var installedAtReader: () -> Long = {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        }.getOrDefault(0L)
    }

    fun install() {
        // ⚠ 必须**先**作废旧包留下的报告，再采系统退出记录：否则「上一版装的时候崩过」
        // 会被当成「这一版崩了」，用户看到的是早就不存在的崩溃（2026-09-22 实证：连续三次
        // 导出拿到逐字节相同的一份 02:12 报告，而当时装的是 17:48 的包）。
        dropReportFromPreviousInstall()
        recordRecentSystemExit()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { save(thread, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    /**
     * 丢弃「上一次安装留下的」报告。
     *
     * 根因：`last_report` 存的是**格式化后的文本**，而 SharedPreferences **不随覆盖安装清除**。
     * 于是新包装上后 `exportableReport()` 仍会读出旧包的文本，且它不可能带本包的
     * `build=` 行 —— 拿到报告的人无从分辨，只能当成新崩溃（2026-09-22 连踩两轮）。
     *
     * 判据是**安装时间**而非文本内容：报告落盘时一并记下当时的 `lastUpdateTime`，
     * 与当前值不一致即说明换过包，整份作废。取不到安装时间（0）时保守跳过 ——
     * 宁可留一份可疑报告，也不要误删本包刚产生的崩溃。
     */
    private fun dropReportFromPreviousInstall() {
        val current = runCatching { installedAtReader() }.getOrDefault(0L)
        if (current <= 0L) return
        val reportedAt = preferences.getLong(KEY_REPORT_INSTALLED_AT, 0L)
        if (reportedAt != current && preferences.contains(KEY)) {
            preferences.edit().remove(KEY).remove(KEY_REPORT_INSTALLED_AT).commit()
        }
    }

    /**
     * 系统级退出记录的读取入口。默认读 `ActivityManager`；测试注入假数据
     * （Robolectric 的 shadow 造不出 `ApplicationExitInfo`）。
     */
    var systemExitReader: () -> List<SystemExit> = {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            emptyList()
        } else {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            runCatching {
                manager?.getHistoricalProcessExitReasons(context.packageName, 0, 5)
                    ?.map { SystemExit(it.reason, it.timestamp, it.description, it.pid, it.trace()) }
                    .orEmpty()
            }.getOrDefault(emptyList())
        }
    }

    /** 系统级退出的最小投影：只留判定与展示要用的字段（便于测试注入）。 */
    data class SystemExit(
        val reason: Int,
        val timestamp: Long,
        val description: String?,
        val pid: Int,
        /** 原生崩溃的 tombstone 摘要（`getTraceInputStream`）；拿不到为 null。 */
        val trace: String? = null,
    )

    /**
     * 读取原生崩溃的 tombstone 摘要。
     *
     * 为什么必须采：`REASON_CRASH_NATIVE` **没有 Java 栈**，报告里只剩一句「Native崩溃」
     * —— 拿不到崩在哪个 native 函数，「是 SIGSEGV 写了已释放的 buffer」还是别的，
     * 全靠猜（2026-09-22 实证：报告只有两行，无从归因）。`getTraceInputStream()` 是
     * 系统为此提供的唯一通道。
     *
     * 只取摘要：tombstone 可达数百 KB，而崩溃报告是要人读/回传的文本；原生崩溃的
     * 归因信息集中在头部的信号与 `backtrace:` 段。
     */
    private fun ApplicationExitInfo.trace(): String? = runCatching {
        traceInputStream?.bufferedReader()?.use { it.readText() }?.let { traceSummary(it) }
    }.getOrNull()

    /**
     * 采集系统级异常退出（ANR / 崩溃 / native 崩溃 / 低内存杀死）。
     * pid 必须传 0（整个应用的历史退出原因）：传 `Process.myPid()` 查的是「当前活着这个
     * pid 的旧记录」，被系统 SIGKILL 的那次 pid 不同 → 永远查不到（用户报「崩溃报告导不出」
     * 的根因之一）。native abort / 低内存被杀也不走 Java 的 uncaught handler，
     * 只有这条路能拿到。
     *
     * ⚠ **已导出过的退出记录不得再报**（用户报「崩溃报告导出后重启又出现」的根因）：
     * `getHistoricalProcessExitReasons` 读的是**系统**记录，不随应用数据清除，而导出只清了
     * SharedPreferences 里的 last_report；于是每次重启都会重新查到同一条旧退出记录、
     * `exportableReport()` 回落到它 → 报告无限复活。这里用**已导出时间戳**过滤：
     * 退出时间早于（或等于）上次导出时间的记录视为已处理。
     */
    private fun recordRecentSystemExit() {
        val exportedUpTo = preferences.getLong(KEY_SYSTEM_EXIT_EXPORTED_AT, 0L)
        // 只认**本包安装之后**的系统级退出：getHistoricalProcessExitReasons 读的是系统记录，
        // 它保留着上一版乃至更早的崩溃。不加这道过滤，换包后第一次启动就会把旧包的崩溃
        // 当成「新包崩了」报出来（同 dropReportFromPreviousInstall 那类误判）。
        val installedAt = runCatching { installedAtReader() }.getOrDefault(0L)
        val exit = runCatching { systemExitReader() }.getOrDefault(emptyList()).firstOrNull {
            it.reason != ApplicationExitInfo.REASON_USER_REQUESTED &&
                it.reason != ApplicationExitInfo.REASON_OTHER &&
                it.timestamp > exportedUpTo &&
                (installedAt <= 0L || it.timestamp >= installedAt)
        } ?: return
        recentSystemExit = systemExitSummary(exit)
        recentSystemExitTrace = exit.trace
        systemExitTimestamp = exit.timestamp.takeIf { it > 0L } ?: nowMs()
        record("上次系统级退出: $recentSystemExit")
    }

    private fun systemExitSummary(info: SystemExit): String {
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

    private fun read(): String? = preferences.getString(KEY, null)

    /**
     * 导出/展示用报告：Java 崩溃栈优先；无栈时回落到系统级退出摘要 + **原生栈**。
     * native 崩溃与低内存被杀没有 Java 栈，以往这里返回 null → 导出按钮置灰、无从取证；
     * 而只给一句「Native崩溃」同样无从归因（2026-09-22 实证），故必须带上 tombstone 摘要。
     *
     * ⚠ 这条路**也必须打 `build=`**：不加就分不清报告来自哪个包 —— 旧包没有采 tombstone 的
     * 代码、新包可能读取失败，两者都表现为「只有两行」，正是 2026-09-22 反复误判的根源。
     */
    fun exportableReport(): String = read() ?: recentSystemExit?.let { summary ->
        buildString {
            appendLine("无 Java 崩溃栈（native 崩溃或系统杀死）")
            runCatching { describeInstalledBuild() }.getOrNull()?.let { appendLine("build=$it") }
            appendLine("系统级退出: $summary")
            // 原生栈是这类崩溃唯一的归因来源，放在摘要之后、可读位置。
            // 取不到时**显式写明**而不是静默省略：省略会与「旧包没有这段代码」混淆。
            val trace = recentSystemExitTrace
            if (trace.isNullOrBlank()) {
                appendLine("--- 原生栈：未取到（系统未保留 tombstone，或该条目非原生崩溃）---")
            } else {
                appendLine("--- 原生栈（tombstone 摘要）---")
                appendLine(trace)
            }
            // ⚠ 面包屑是 native 崩溃**唯一**的「崩在哪一步」来源：没有 Java 栈、tombstone 又取不到时，
            // 只有它能把崩溃点收敛到某一行埋点（2026-09-22 连续两轮只有一句「Native崩溃」）。
            CrashBreadcrumb.dump().takeIf { it.isNotBlank() }?.let {
                appendLine("--- 崩溃前面包屑（同步落盘，最后一行即崩溃点附近）---")
                appendLine(it)
            }
        }.trimEnd()
    } ?: ""

    fun hasExportableReport(): Boolean = exportableReport().isNotBlank()

    /**
     * 清空报告并**标记系统级退出记录已处理**。
     *
     * 只删 last_report 是不够的：`recentSystemExit` 来自系统级历史记录，
     * 下次启动会被重新查到、让报告复活（用户报的 bug）。把它的时间戳落盘，
     * `recordRecentSystemExit` 据此跳过已导出过的那条。
     */
    fun clear() {
        val editor = preferences.edit().remove(KEY)
        if (systemExitTimestamp > 0L) {
            editor.putLong(KEY_SYSTEM_EXIT_EXPORTED_AT, systemExitTimestamp)
        }
        editor.apply()
        recentSystemExit = null
        systemExitTimestamp = 0L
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
            buildStamp = runCatching { describeInstalledBuild() }.getOrDefault("unknown"),
        )
        preferences.edit()
            .putString(KEY, CrashReportFormatter.format(snapshot))
            // 记下产生这份报告的安装时间：下次启动据此判「是否换过包」（见 dropReportFromPreviousInstall）
            .putLong(KEY_REPORT_INSTALLED_AT, runCatching { installedAtReader() }.getOrDefault(0L))
            .commit()
    }

    /**
     * 包标识：`版本 · 变体 · 安装于 <时间>`。
     *
     * `versionName` 恒为 `0.1.0`，同一天多轮构建写出来完全一样，拿到崩溃报告判不出新旧包
     * （2026-09-22 实际踩过）。安装时间每次覆盖安装都变，是唯一廉价可靠的判据，且它同时
     * 直接回答「这份报告是不是新包产生的」——比时间戳对比更硬。
     */
    private fun describeInstalledBuild(): String {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val installed = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date(info.lastUpdateTime))
        return "v${info.versionName} (${info.versionCode}) · ${BuildConfig.BUILD_TYPE} · 安装于 $installed"
    }

    private companion object {
        const val KEY = "last_report"

        /** 产生 `KEY` 那份报告时的安装时间（`lastUpdateTime`），用于判定换包后作废。 */
        const val KEY_REPORT_INSTALLED_AT = "report_installed_at"

        /** 已导出（已处理）的系统级退出记录时间戳；比它早的记录不再上报。 */
        const val KEY_SYSTEM_EXIT_EXPORTED_AT = "system_exit_exported_at"
    }
}

/**
 * 从 tombstone 文本里截出可归因的摘要：信号名 + `backtrace:` 起的若干帧。
 *
 * 为什么要有它：原生崩溃（`REASON_CRASH_NATIVE`）**没有 Java 栈**，tombstone 是唯一归因
 * 来源；而完整 tombstone 可达数百 KB（含内存映射、寄存器、全部线程），报告是要人读和回传的。
 * 归因信息集中在信号行与 `backtrace:` 段，其余全部丢弃。取不到任何可用内容时返回 null，
 * 由调用方回落，而不是吐一段空壳让人以为拿到了栈。
 */
internal fun traceSummary(tombstone: String, maxLines: Int = 24): String? {
    if (tombstone.isBlank()) return null
    val lines = tombstone.lines()
    val signal = lines.firstOrNull { it.startsWith("signal ") }?.trim()
    val backtraceAt = lines.indexOfFirst { it.trim() == "backtrace:" }
    val frames = if (backtraceAt >= 0) {
        lines.drop(backtraceAt + 1)
            .filter { it.trimStart().startsWith("#") }
            .take(maxLines)
    } else {
        emptyList()
    }
    if (signal == null && frames.isEmpty()) return null
    return buildString {
        signal?.let { appendLine(it) }
        frames.forEach { appendLine(it.trimEnd()) }
    }.trimEnd()
}
