package com.paneplay.ui.theme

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
        val out = recentChangelogSections(sample, limit = 3)
        assertTrue("必须包含未发布段", out.contains("## 未发布"))
        assertTrue(out.contains("## 12-10"))
        assertTrue(out.contains("## 12-09"))
        assertTrue("第 4 段起要截掉", !out.contains("## 12-08"))
        assertEquals(3, out.lines().count { it.startsWith("## ") })
    }

    @Test
    fun parsesSectionsIntoCards() {
        val sections = parseChangelogSections(sample, limit = 5)
        assertEquals(5, sections.size)
        assertEquals("未发布", sections.first().title)
        assertTrue("条目要去掉前导 '- '", sections.first().body.any { it.contains("a") })
    }

    @Test
    fun sourceWithoutHeadersStillShowsContent() {
        val sections = parseChangelogSections("- only list")
        assertEquals(1, sections.size)
        assertEquals("", sections.single().title)
        assertEquals(listOf("- only list"), sections.single().body)
    }
}
