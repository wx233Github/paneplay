package com.paneplay.feature.compare

import com.paneplay.hasSnippet
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 面板「时间对齐」卡各路偏移行的门（源码级）。
 *
 * 真机报障（2026-09-26）：「时间对齐的视频的左右箭头图标是干什么的，按了没有反馈的」。
 * 根因是**这一行从来没显示过偏移值**——`docs/rules-ui.md` 早写明该行是
 * 「值 + `‹` `›` + 铅笔」，实现里只有三个按钮，值那一项从未存在
 * （`git log -S` 查证：历史上没有显示过值的版本，不是被删掉）。
 *
 * 门的取舍：**位置行为**（按了真的立即动）由 `PlaybackCoordinatorTest.applyOffset*`
 * 用真实调用断言（4 条，含量化注入反向实验）；本门只管**接线与显示**这两件
 * 编译器管不到的事 —— 「值那一项被删掉」「入口被接回只登记的老路」。
 */
class OffsetIndicatorTest {
    private val panel =
        File("src/main/java/com/paneplay/feature/compare/ControlDrawerPanel.kt").readText()
    private val activity =
        File("src/main/java/com/paneplay/MainActivity.kt").readText()

    /** 偏移行的真实行体（按首尾标记切片，避免命中同文件别处的同名符号）。 */
    private fun offsetRowBody(): String = panel
        .substringAfter("videos.filterNot { it.isReference }.forEach")
        .substringBefore("区间循环（A-B）")

    @Test
    fun offsetRowShowsTheValue() {
        val body = offsetRowBody()
        assertTrue(
            "面板各路偏移行必须显示偏移值：`‹`/`›` 改的就是它，不显示用户只能靠画面猜，" +
                "而 10ms 的差肉眼分不出（= 真机报的「按了没有反馈」）。" +
                "规格见 docs/rules-ui.md「控制面板」条：值 + ‹ › + 铅笔",
            body.hasSnippet("formatOffset(offset)"),
        )
        val valueAt = body.indexOf("formatOffset(offset)")
        val leftAt = body.indexOf("\"提前 10ms\"")
        assertTrue(
            "偏移值要在 ‹ › 之前（阅读顺序「值 ‹ ›」，见 docs/rules-ui.md）",
            valueAt in 0 until leftAt,
        )
    }

    /**
     * 显示必须**带符号**：`+30ms` 延后、`−20ms` 提前、`0ms` 中性。
     *
     * 裸数字读不通：同卡内区间循环那行用 `mm:ss`，且「30 是提前还是延后」没有客观依据，
     * 必须与按钮 contentDescription（延后/提前）严格同向。
     */
    @Test
    fun offsetValueFormatIsSigned() {
        val fn = panel.substringAfter("private fun formatOffset(offsetMs: Long): String")
            .substringBefore("\n\n")
        assertTrue("0ms 中性态必须存在（偏移为 0 显示 0ms）", fn.hasSnippet("\"0ms\""))
        assertTrue("正偏移必须显式带 +（延后）", fn.hasSnippet("\"+${'$'}{offsetMs}ms\""))
        assertTrue(
            "负偏移用 U+2212 而非 ASCII '-'：等宽字体下与 + 等宽，数字变化时不左右跳",
            fn.hasSnippet("\\u2212${'$'}{-offsetMs}ms"),
        )
    }

    /**
     * 交互入口必须走**立即重定位**那条路。
     *
     * 只登记（`updateOffset`）时偏移要等 `correctDrift` 生效，而死区是 120ms
     * ⇒ 单次 10ms 什么都不做，要连按 12 次才动。本门挡「被改回只登记」这一类回归。
     */
    @Test
    fun interactiveEntryRelocates() {
        assertTrue(
            "面板偏移入口必须接 applyOffsetInteractive（登记 + 立即重定位该路），" +
                "不能接只登记的 updateOffset——单次 ±10ms 落在 correctDrift 的 120ms 死区内，" +
                "表现就是「按了没有反馈」",
            activity.hasSnippet("onOffsetChange = ::applyOffsetInteractive"),
        )
        assertTrue(
            "applyOffsetInteractive 必须调到 coordinator.applyOffset（不是只 setOffset）",
            activity.substringAfter("private fun applyOffsetInteractive")
                .substringBefore("\n    }").hasSnippet("coordinator.applyOffset("),
        )
    }
}
