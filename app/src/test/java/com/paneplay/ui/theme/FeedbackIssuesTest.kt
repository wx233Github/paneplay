package com.paneplay.ui.theme

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackIssuesTest {
    @Test
    fun `新建议题地址走 md 模板并编码环境信息`() {
        val url = FeedbackIssues.newIssueUrl("v1.2.0 · perf", "Xiaomi 14 (Pro) / Android 15")
        assertTrue(
            url.startsWith("https://github.com/wx233Github/paneplay/issues/new?template=feedback.md"),
        )
        assertTrue(url.contains("title=%5B%E5%8F%8D%E9%A6%88%5D+"))
        // 原始空格与括号不能直接进查询串，否则部分浏览器会截断
        assertFalse(url.contains("Xiaomi 14"))
        assertTrue(url.contains("Xiaomi+14+%28Pro%29"))
        assertTrue(url.contains("body="))
        // 版本与设备必须真的进正文——issue 表单做不到预填，这是换 md 模板的唯一理由
        assertTrue(url.contains("%E7%89%88%E6%9C%AC"))
        assertTrue(url.contains("Android+15"))
    }
}
