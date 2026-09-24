package com.guanlan.compare.diagnostics

import org.junit.Assert.assertTrue
import org.junit.Test

class CrashReportFormatterTest {
    @Test
    fun includesDeviceContextStackTraceAndRecentEvents() {
        val report = CrashReportFormatter.format(
            CrashReportSnapshot(
                timestamp = "2026-07-27T20:00:00Z",
                appVersion = "0.1.0",
                androidVersion = "35",
                device = "test-device",
                thread = "main",
                throwable = IllegalStateException("player failed"),
                recentEvents = listOf("select:2", "prepare:video-1"),
            ),
        )

        assertTrue(report.contains("IllegalStateException: player failed"))
        assertTrue(report.contains("android=35"))
        assertTrue(report.contains("event=prepare:video-1"))
    }

    /**
     * 报告必须能判定「来自哪个包」。
     *
     * 为什么是硬需求：`versionName` 恒为 `0.1.0`，同一天多轮构建写出来完全一样。2026-09-22
     * 实际踩过 —— 一份 02:12 的旧崩溃（SharedPreferences 里的 `last_report` 不随覆盖安装清除）
     * 被当成新包的崩溃，白跑一轮真机。`build=` 行（含安装时间）是唯一廉价可靠的判据。
     */
    @Test
    fun includesBuildStampSoReportsCanBeAttributedToABuild() {
        val report = CrashReportFormatter.format(
            CrashReportSnapshot(
                timestamp = "2026-09-22T17:00:00Z",
                appVersion = "0.1.0",
                androidVersion = "36",
                device = "test-device",
                thread = "guanlan-thumbnail",
                throwable = IllegalStateException("x"),
                recentEvents = emptyList(),
                buildStamp = "v0.1.0 (1) · perf · 安装于 09-22 14:40:00",
            ),
        )
        assertTrue("必须打出 build= 行", report.contains("build=v0.1.0 (1) · perf · 安装于 09-22 14:40:00"))
    }

    /** 空 buildStamp 不产生空行（老数据兼容）。判据按行，避免恒真的弱断言。 */
    @Test
    fun omitsBuildLineWhenStampIsBlank() {
        val report = CrashReportFormatter.format(
            CrashReportSnapshot(
                timestamp = "t", appVersion = "0.1.0", androidVersion = "36", device = "d",
                thread = "main", throwable = IllegalStateException("x"), recentEvents = emptyList(),
            ),
        )
        val buildLines = report.lines().filter { it.startsWith("build=") }
        assertTrue("空标识不该产生 build= 行，实际: $buildLines", buildLines.isEmpty())
    }
}
