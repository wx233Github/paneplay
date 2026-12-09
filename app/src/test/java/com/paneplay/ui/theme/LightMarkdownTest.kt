package com.paneplay.ui.theme

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 轻量 Markdown 解析行为门（B 档：纯函数，判据就是分块结果与行内样式）。
 *
 * 出这一版的原因：更新说明以前是一坨纯文本，列表行 `- fix(ui): …` 全糊在一起；
 * 这些断言盯住「真实发布说明里会出现的写法」——标题、两种列表、代码围栏、行内粗体/代码/链接。
 */
class LightMarkdownTest {
    @Test
    fun `标题按井号数量分级`() {
        val blocks = parseLightMarkdown("# 一级\n## 二级\n### 三级")
        assertEquals(3, blocks.size)
        assertEquals(MdBlock.Heading(1, "一级"), blocks[0])
        assertEquals(MdBlock.Heading(2, "二级"), blocks[1])
        assertEquals(MdBlock.Heading(3, "三级"), blocks[2])
    }

    @Test
    fun `无序与有序列表前缀正确`() {
        val blocks = parseLightMarkdown("- 修复甲\n* 修复乙\n1. 第一步\n2) 第二步")
        assertEquals(
            listOf(
                MdBlock.Bullet("修复甲", "•"),
                MdBlock.Bullet("修复乙", "•"),
                MdBlock.Bullet("第一步", "1."),
                MdBlock.Bullet("第二步", "2."),
            ),
            blocks,
        )
    }

    @Test
    fun `代码围栏内部不按列表解析且去掉围栏行`() {
        val blocks = parseLightMarkdown("说明：\n```\n- 这不是列表\nadb shell\n```\n结尾")
        assertEquals(3, blocks.size)
        assertEquals(MdBlock.Paragraph("说明："), blocks[0])
        assertEquals(MdBlock.Code("- 这不是列表\nadb shell"), blocks[1])
        assertEquals(MdBlock.Paragraph("结尾"), blocks[2])
    }

    @Test
    fun `未闭合围栏也不丢内容`() {
        val blocks = parseLightMarkdown("```\n只写了一半")
        assertEquals(listOf(MdBlock.Code("只写了一半")), blocks)
    }

    @Test
    fun `行内粗体与代码生成样式`() {
        val text = inlineLightMarkdown("普通 **加粗** 和 `code` 混排")
        assertEquals("普通 加粗 和 code 混排", text.text)
        assertTrue(
            "粗体段应带 SemiBold",
            text.spanStyles.any {
                it.item.fontWeight == FontWeight.SemiBold && text.text.substring(it.start, it.end) == "加粗"
            }
        )
        assertTrue(
            "代码段应带等宽字体",
            text.spanStyles.any {
                it.item.fontFamily == FontFamily.Monospace && text.text.substring(it.start, it.end) == "code"
            }
        )
    }

    @Test
    fun `链接降级为文字加地址`() {
        val text = inlineLightMarkdown("见 [发布页](https://example.com/r1) 说明")
        assertEquals("见 发布页（https://example.com/r1） 说明", text.text)
    }
}
