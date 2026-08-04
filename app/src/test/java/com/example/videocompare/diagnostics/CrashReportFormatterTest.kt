package com.example.videocompare.diagnostics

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
}
