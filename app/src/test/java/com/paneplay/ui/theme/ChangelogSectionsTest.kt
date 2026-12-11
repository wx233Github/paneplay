package com.paneplay.ui.theme

import com.paneplay.update.ReleaseNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 「更新日志」只显示最近 N 段的纯函数：段数、边界、无标题三种情况。 */
class ChangelogSectionsTest {
    private val sample =
        """
        # 更新日志

        ## 未发布

        - a

        ## 12-10

        - b

        ## 12-09

        - c

        ## 12-08

        - d

        ## 12-07

        - e

        ## 12-06

        - f
        """.trimIndent()

    @Test
    fun keepsOnlyTheNewestSections() {
        val sections = parseChangelogSections(sample, limit = 3)
        assertEquals(3, sections.size)
        assertEquals(listOf("未发布", "12-10", "12-09"), sections.map { it.title })
    }

    @Test
    fun parsesSectionsIntoCards() {
        val sections = parseChangelogSections(sample, limit = 5)
        assertEquals(5, sections.size)
        assertEquals("未发布", sections.first().title)
        assertTrue("条目要去掉前导 '- '", sections.first().body.any { it.contains("a") })
    }

    @Test
    fun releaseTagBecomesAReadableTitle() {
        val section = ReleaseNote(
            tagName = "ci-20261211-0421-app-arm64-v8a-perf-r153",
            publishedAt = "2026-12-11T04:21:14Z",
            body = "- 改了 a\n- 改了 b",
        ).toSection()
        assertEquals("r153 · 12-11 04:21", section.title)
        assertEquals(2, section.body.count { it.startsWith("- ") })
    }

    @Test
    fun sourceWithoutHeadersStillShowsContent() {
        val sections = parseChangelogSections("- only list")
        assertEquals(1, sections.size)
        assertEquals("", sections.single().title)
        assertEquals(listOf("- only list"), sections.single().body)
    }
}
