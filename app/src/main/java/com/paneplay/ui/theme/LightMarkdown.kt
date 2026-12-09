package com.paneplay.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/**
 * 更新说明的**轻量 Markdown**：只认发布说明里真实出现的写法，不引第三方库、不做完整语法。
 *
 * 覆盖：标题（`#`/`##`/`###`）、无序列表（`-`/`*`）、有序列表（`1.`）、代码围栏（```），
 * 行内 `` `代码` `` 与 `**粗体**`。链接按纯文本保留（`[文字](地址)` 渲染成「文字（地址）」），
 * 不做点击跳转——更新说明里的链接用户不需要在弹窗里点开，抽屉外还有「在 GitHub 查看」入口。
 */
sealed interface MdBlock {
    /** 标题，level 1..3。 */
    data class Heading(
        val level: Int,
        val text: String
    ) : MdBlock

    /** 列表项；[marker] 是渲染时用的前缀（无序为「•」，有序为「1.」）。 */
    data class Bullet(
        val text: String,
        val marker: String
    ) : MdBlock

    /** 代码围栏内的原文（已去掉围栏行）。 */
    data class Code(
        val text: String
    ) : MdBlock

    /** 普通段落。 */
    data class Paragraph(
        val text: String
    ) : MdBlock
}

private val headingRegex = Regex("^(#{1,3})\\s+(.*)$")
private val bulletRegex = Regex("^[-*]\\s+(.*)$")
private val orderedRegex = Regex("^(\\d+)[.)]\\s+(.*)$")
private val linkRegex = Regex("\\[([^\\]]+)\\]\\(([^)]+)\\)")

/**
 * 把纯文本拆成块。纯函数，便于单测；不认识的行按段落处理，不吞内容。
 */
fun parseLightMarkdown(source: String): List<MdBlock> {
    val blocks = mutableListOf<MdBlock>()
    val code = StringBuilder()
    var inCode = false
    for (rawLine in source.lines()) {
        val trimmed = rawLine.trim()
        if (trimmed.startsWith("```")) {
            if (inCode) {
                blocks += MdBlock.Code(code.toString().trimEnd())
                code.clear()
                inCode = false
            } else {
                inCode = true
            }
            continue
        }
        if (inCode) {
            code.appendLine(rawLine)
            continue
        }
        if (trimmed.isEmpty()) continue
        val heading = headingRegex.matchEntire(trimmed)
        if (heading != null) {
            blocks += MdBlock.Heading(heading.groupValues[1].length, heading.groupValues[2].trim())
            continue
        }
        val unordered = bulletRegex.matchEntire(trimmed)
        if (unordered != null) {
            blocks += MdBlock.Bullet(unordered.groupValues[1].trim(), "•")
            continue
        }
        val ordered = orderedRegex.matchEntire(trimmed)
        if (ordered != null) {
            blocks += MdBlock.Bullet(ordered.groupValues[2].trim(), "${ordered.groupValues[1]}.")
            continue
        }
        blocks += MdBlock.Paragraph(trimmed)
    }
    // 围栏没闭合时也把已收内容当代码块输出，避免丢字。
    if (inCode && code.isNotEmpty()) blocks += MdBlock.Code(code.toString().trimEnd())
    return blocks
}

/**
 * 行内解析：`` `代码` `` → 等宽、`**粗体**` → 加粗、`[文字](地址)` → 「文字（地址）」。
 */
fun inlineLightMarkdown(text: String): AnnotatedString {
    val plainLinks = linkRegex.replace(text) { m -> "${m.groupValues[1]}（${m.groupValues[2]}）" }
    return buildAnnotatedString { appendInline(plainLinks, bold = false) }
}

private fun AnnotatedString.Builder.appendInline(text: String, bold: Boolean) {
    var i = 0
    while (i < text.length) {
        val boldStart = text.indexOf("**", i)
        val codeStart = text.indexOf('`', i)
        val next = listOf(boldStart, codeStart).filter { it >= 0 }.minOrNull() ?: text.length
        if (next > i) {
            appendBody(text.substring(i, next), bold)
            i = next
            continue
        }
        if (text.startsWith("**", i)) {
            val end = text.indexOf("**", i + 2)
            if (end > i + 2) {
                appendInline(text.substring(i + 2, end), !bold)
                i = end + 2
                continue
            }
            appendBody("**", bold)
            i += 2
            continue
        }
        // 走到这里只剩未闭合的单个反引号：原样输出。
        val end = text.indexOf('`', i + 1)
        if (end > i + 1) {
            withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) {
                appendBody(text.substring(i + 1, end), bold)
            }
            i = end + 1
        } else {
            appendBody("`", bold)
            i++
        }
    }
}

private fun AnnotatedString.Builder.appendBody(text: String, bold: Boolean) {
    if (bold) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(text) } else append(text)
}

/**
 * 渲染成一组文本块。调用方负责给每行/每块的间距，这里只按块类型选排版。
 */
@Composable
fun LightMarkdown(text: String, modifier: Modifier = Modifier) {
    val blocks = parseLightMarkdown(text)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> Text(
                    inlineLightMarkdown(block.text),
                    style = when (block.level) {
                        1 -> MaterialTheme.typography.titleSmall
                        2 -> MaterialTheme.typography.labelLarge
                        else -> MaterialTheme.typography.bodyMedium
                    },
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                is MdBlock.Bullet -> Row {
                    Text(
                        block.marker,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(18.dp),
                    )
                    Text(
                        inlineLightMarkdown(block.text),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                is MdBlock.Code -> Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        block.text,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
                is MdBlock.Paragraph -> Text(
                    inlineLightMarkdown(block.text),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
