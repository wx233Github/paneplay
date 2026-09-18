package com.example.videocompare.diagnostics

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
}
