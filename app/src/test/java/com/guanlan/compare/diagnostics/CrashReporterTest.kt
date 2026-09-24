package com.guanlan.compare.diagnostics

import android.app.ApplicationExitInfo
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 「崩溃报告导出后重启还会出现」的回归门（有 R 以上才有的系统级退出通道）。
 *
 * 根因：`getHistoricalProcessExitReasons` 读的是**系统**记录，不随应用数据清除；
 * 导出只清了 SharedPreferences 的 `last_report`，于是每次重启都重新查到同一条旧退出记录，
 * `exportableReport()` 回落到它 → 报告无限复活。
 *
 * 这里模拟「同一台设备、同一个进程历史」下的两次启动（共享 SharedPreferences）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CrashReporterTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("crash_report", Context.MODE_PRIVATE).edit().clear().commit()
    }

    /** 系统级退出记录列表（测试直接注入，Robolectric 造不出 `ApplicationExitInfo`）。 */
    private val exits = mutableListOf<CrashReporter.SystemExit>()

    private fun seedSystemExit(timestamp: Long) {
        exits += CrashReporter.SystemExit(
            reason = ApplicationExitInfo.REASON_CRASH_NATIVE,
            timestamp = timestamp,
            description = "native crash",
            pid = 1234,
        )
    }

    private fun CrashReporter.withSystemExits() = apply { systemExitReader = { exits } }

    @Test
    fun exportedSystemExitDoesNotComeBackAfterRestart() {
        val exitAt = 1_700_000_000_000L
        seedSystemExit(exitAt)

        // 第一次启动：应看到那条退出记录
        val first = CrashReporter(context).withSystemExits()
        first.install()
        assertTrue("首次启动应能看到系统级退出", first.hasExportableReport())

        // 导出：清记录
        first.clear()

        // 第二次启动（同一份 SharedPreferences，同一个系统历史）：**不得**再报同一条
        val second = CrashReporter(context).withSystemExits()
        second.install()
        assertFalse("导出过的退出记录不得在重启后复活", second.hasExportableReport())
    }

    /** 导出之后**真的又崩了一次**（更新的时间戳）→ 必须报出来，别把新崩溃也吞掉。 */
    @Test
    fun newerSystemExitAfterExportIsReported() {
        val exitAt = 1_700_000_000_000L
        seedSystemExit(exitAt)
        val first = CrashReporter(context).withSystemExits()
        first.install()
        first.clear()

        // 模拟时间前进后新增一条更新的退出记录
        val newerAt = exitAt + 60_000L
        seedSystemExit(newerAt)

        val second = CrashReporter(context).withSystemExits()
        second.install()
        assertTrue("导出之后的新崩溃必须仍能报出来", second.hasExportableReport())
    }

    /** `clear()` 之后内存里的旧摘要也要清掉，否则同一进程内导出按钮仍是亮的。 */
    @Test
    fun clearAlsoDropsInMemorySystemExit() {
        seedSystemExit(1_700_000_000_000L)
        val reporter = CrashReporter(context).withSystemExits()
        reporter.install()
        assertTrue(reporter.hasExportableReport())
        reporter.clear()
        assertFalse("clear 后同一进程内也不得再有可导出内容", reporter.hasExportableReport())
        assertEquals("", reporter.exportableReport())
    }

    /**
     * **换包后，上一版留下的报告必须作废**（2026-09-22 实证的 bug）。
     *
     * 根因：`last_report` 是格式化后的文本，SharedPreferences **不随覆盖安装清除**。新包装上后
     * `exportableReport()` 仍读出旧包的文本，而它不可能带本包的 `build=` 行 —— 拿到报告的人
     * 无从分辨，只能当成新崩溃。真机上连踩两轮：装了 17:48 的包，导出的却是 02:12 的报告，
     * 三次导出逐字节相同。
     */
    @Test
    fun reportFromPreviousInstallIsDiscardedAfterUpdate() {
        // 旧包装着时崩溃 → 写下报告（当时安装时间是 1000）
        val old = CrashReporter(context).apply { installedAtReader = { 1000L } }
        old.install()
        Thread.getDefaultUncaughtExceptionHandler()
            ?.uncaughtException(Thread.currentThread(), IllegalStateException("old build crash"))
        assertTrue("旧包崩溃后应有报告", old.hasExportableReport())

        // 覆盖安装：安装时间变成 2000，同一份 SharedPreferences（不随安装清除）
        val updated = CrashReporter(context).apply { installedAtReader = { 2000L } }
        updated.install()
        assertFalse(
            "换包后旧报告必须作废，否则它会被当成新崩溃",
            updated.hasExportableReport(),
        )
    }

    /** 反向：同一安装内产生的报告不得被误删（门要能区分的那一态）。 */
    @Test
    fun reportFromCurrentInstallSurvives() {
        val reporter = CrashReporter(context).apply { installedAtReader = { 1000L } }
        reporter.install()
        Thread.getDefaultUncaughtExceptionHandler()
            ?.uncaughtException(Thread.currentThread(), IllegalStateException("current build crash"))
        assertTrue("本包崩溃的报告必须保留", reporter.hasExportableReport())

        // 同一次安装内再启动（安装时间不变）→ 报告仍在，且带本包 build= 标识
        val again = CrashReporter(context).apply { installedAtReader = { 1000L } }
        again.install()
        assertTrue("同一次安装内重启不得丢弃报告", again.hasExportableReport())
        assertTrue("报告必须带 build= 行以判定归属", again.exportableReport().contains("build="))
    }

    /**
     * **上一版的系统级退出记录不得当成新包崩溃**。
     *
     * `getHistoricalProcessExitReasons` 读的是系统记录，保留着换包前的崩溃。不过滤的后果
     * 与僵尸报告同类：新包装上首次启动就提示「崩溃」，其实什么都没崩。
     */
    @Test
    fun systemExitFromBeforeThisInstallIsIgnored() {
        seedSystemExit(1000L) // 上一版留下的退出记录
        val reporter = CrashReporter(context).withSystemExits().apply { installedAtReader = { 2000L } }
        reporter.install()
        assertFalse("早于本次安装的系统退出不得上报", reporter.hasExportableReport())
    }

    /** 反向：本包安装**之后**真的崩了 → 必须报出来，别把新崩溃一起吞掉。 */
    @Test
    fun systemExitAfterThisInstallIsReported() {
        seedSystemExit(3000L)
        val reporter = CrashReporter(context).withSystemExits().apply { installedAtReader = { 2000L } }
        reporter.install()
        assertTrue("本次安装之后的系统退出必须上报", reporter.hasExportableReport())
    }

    /**
     * 系统级退出路径**也必须带 `build=`**，且原生栈取不到时要**显式写明**。
     *
     * 2026-09-22 实证：native 崩溃走的就是这条回落路径，而它当时不打 `build=`、trace 为 null
     * 时又静默省略 —— 于是「旧包没有采 tombstone 的代码」与「新包读取失败」产出**完全相同**的
     * 两行报告，连续两轮无法判断手上是哪个包。判据必须能分开这两态。
     */
    @Test
    fun systemExitReportCarriesBuildStampAndStatesTraceAbsence() {
        // seedSystemExit 不带 trace → 模拟「系统未保留 tombstone / 旧包没有采集代码」
        seedSystemExit(3000L)
        val reporter = CrashReporter(context).withSystemExits().apply { installedAtReader = { 2000L } }
        reporter.install()

        val report = reporter.exportableReport()
        assertTrue("系统级退出路径必须带 build= 行，否则无法判定来自哪个包", report.contains("build="))
        // 判据必须**只认**「显式写明」这一态：用「A 或 B」会让静默省略也通过，
        // 那样这道门就抓不到「旧包无代码 vs 读取失败无法区分」这个真实缺陷（反向实验实测）。
        assertTrue(
            "trace 取不到时必须显式写明「未取到」，不能静默省略（省略会与旧包无此代码混淆）",
            report.contains("原生栈：未取到"),
        )
    }

    /** 取到 trace 时必须真的打出来（这是原生崩溃唯一的归因来源）。 */
    @Test
    fun systemExitReportIncludesTraceWhenAvailable() {
        exits += CrashReporter.SystemExit(
            reason = ApplicationExitInfo.REASON_CRASH_NATIVE,
            timestamp = 3000L,
            description = "native crash",
            pid = 1234,
            trace = "signal 11 (SIGSEGV), code 1 (SEGV_MAPERR)\n#00 pc 00000000 /system/lib64/libgui.so",
        )
        val reporter = CrashReporter(context).withSystemExits().apply { installedAtReader = { 2000L } }
        reporter.install()

        val report = reporter.exportableReport()
        assertTrue("必须含信号行", report.contains("signal 11 (SIGSEGV)"))
        assertTrue("必须含栈帧", report.contains("libgui.so"))
    }
}
