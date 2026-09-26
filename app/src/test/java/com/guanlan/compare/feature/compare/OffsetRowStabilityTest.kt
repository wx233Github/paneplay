package com.guanlan.compare.feature.compare

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 偏移行**布局稳定性**门（源码级）：行内控件数量与可见性不得随偏移值变化。
 *
 * 真机反馈（2026-09-26）：归零按钮若做成「偏移≠0 才出现」，这一行其余控件会**整体横移 40dp**
 * ——值文字 `weight(1f)` 被挤窄、`‹` `›` 铅笔一起左移，而它恰好发生在
 * **用户按箭头让偏移离开 0 的那一瞬间**，越交互越跳。
 *
 * ⚠ 当时把「行内不换行」与「不跳动」混为一谈，注释里写了「无重排跳动」而实际会横移。
 * 本门锁住这个结论：**表达「当前不可用」只能用禁用态，不能用出现/消失**。
 *
 * 为什么是源码门：横移量要断言得跑 Compose 量两帧的控件位置差，而这一行深在折叠卡内、
 * 需构造完整播放页状态；门的收益在「挡住改回条件显示」，源码判定足够且更稳。
 */
class OffsetRowStabilityTest {
    private val panel =
        File("src/main/java/com/guanlan/compare/feature/compare/ControlDrawerPanel.kt").readText()

    private fun offsetRowBody(): String = panel
        .substringAfter("videos.filterNot { it.isReference }.forEach")
        .substringBefore("区间循环（A-B）")

    /**
     * 逐行剥注释：**不能**用块注释正则去剥——KDoc 或字符串里出现字面斜杠星号时会开嵌套注释
     * 吞掉其后的整个文件（本门首版就因为这个写法自己编译不过）。逐行剥才是稳的。
     */
    private fun stripLineComments(src: String): String = src.lineSequence()
        .joinToString("\n") { line ->
            val i = line.indexOf("//")
            if (i >= 0) line.substring(0, i) else line
        }

    @Test
    fun offsetRowControlsDoNotAppearOrDisappear() {
        val body = stripLineComments(offsetRowBody())
        // 只认**语句位置**的条件包裹：行首（可缩进）的 if。`color = if (...)` 这类**表达式**不匹配
        // ——前者出现/消失会改变布局，后者只改颜色、与跳动无关。
        // 判据是「该 if 的块里有没有放控件」，不是「出现了 if」。
        val statementIf = Regex("""(?m)^\s*if\s*\(.*""")
        val offenders = statementIf.findAll(body).filter { m ->
            body.substring(m.range.first).take(500).contains("RowIconButton")
        }.toList()
        assertTrue(
            "偏移行内不得用条件语句包裹控件：控件出现/消失会让整行其余控件横移" +
                "（值文字 weight(1f) 被挤窄、‹ › 铅笔一起左移），且恰在用户按箭头改变偏移的" +
                "那一瞬间发生——越交互越跳。可用/不可用一律用 RowIconButton 的 enabled 表达。" +
                "命中：${offenders.map { it.value.trim() }}",
            offenders.isEmpty(),
        )
        assertTrue(
            "偏移归零按钮必须常驻并带 enabled（禁用态），不能条件显示",
            body.contains("enabled = offset != 0L"),
        )
    }

    /**
     * `enabled = false` 必须真的让图标变淡。
     *
     * `RowIconButton` 的 `tint` 是**显式传入**的（`onSurfaceVariant`），不会跟着 M3 的
     * `DisabledContentColor` 走 —— 只把 enabled 交给 IconButton 的话，图标颜色一点不变，
     * 「禁用」在视觉上完全看不出来（点了没反应但看着可点 = 假的可点态）。
     */
    @Test
    fun disabledIconIsVisuallyDimmed() {
        val fn = panel.substringAfter("private fun RowIconButton(")
            .substringBefore("\nprivate ")
        assertTrue(
            "RowIconButton 禁用时必须自己把 tint 降透明度：tint 是显式传入的，" +
                "不随 M3 DisabledContentColor 走，否则禁用态看起来仍是可点的",
            fn.contains("if (enabled) tint else tint.copy(alpha = DISABLED_ICON_ALPHA)"),
        )
        assertTrue(
            "IconButton 本体也要接 enabled（挡点击 + 语义）",
            fn.contains("IconButton(onClick = onClick, enabled = enabled"),
        )
    }
}
