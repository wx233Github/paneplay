package com.paneplay.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackIssuesTest {
    @Test
    fun `新建议题地址带模板与编码后的环境信息`() {
        val url = FeedbackIssues.newIssueUrl("v1.2.0 · perf", "Xiaomi 14 (Pro) / Android 15")
        assertTrue(
            url.startsWith("https://github.com/wx233Github/paneplay/issues/new?template=feedback.yml"),
        )
        assertTrue(url.contains("title=%5B%E5%8F%8D%E9%A6%88%5D+"))
        // 原始空格与括号不能直接进查询串，否则部分浏览器会截断
        assertFalse(url.contains("Xiaomi 14"))
        assertTrue(url.contains("Xiaomi+14+%28Pro%29"))
        assertTrue(url.contains("body="))
    }

    @Test
    fun `列表地址指向 issues`() {
        assertEquals("https://github.com/wx233Github/paneplay/issues", FeedbackIssues.LIST_URL)
    }
}
