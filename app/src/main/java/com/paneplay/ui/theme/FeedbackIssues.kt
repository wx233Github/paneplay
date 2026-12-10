package com.paneplay.ui.theme

import java.net.URLEncoder

/**
 * 关于页「反馈与建议」跳转的 GitHub Issues 新建页。
 *
 * 走仓库内的 Markdown 模板 `.github/ISSUE_TEMPLATE/feedback.md`：issue 表单（.yml）不支持
 * URL 预填正文，只有 Markdown 模板能用 `?body=` 带上版本与设备（2026-12-10 实测表单里
 * 「版本与设备」为空，原因即此）。
 */
object FeedbackIssues {
    private const val REPO = "https://github.com/wx233Github/paneplay"

    /** 新建反馈地址：`template` 选模板，`title`/`body` 预填环境信息。参数必须 URL 编码。 */
    fun newIssueUrl(buildLabel: String, deviceLabel: String): String {
        val body = buildString {
            appendLine("### 现象")
            appendLine("（发生了什么？期望是什么？）")
            appendLine()
            appendLine("### 复现步骤")
            appendLine("1. ")
            appendLine("2. ")
            appendLine("3. ")
            appendLine()
            appendLine("### 版本与设备")
            appendLine("- 版本：$buildLabel")
            appendLine("- 设备：$deviceLabel")
            appendLine()
            appendLine("### 日志（可选）")
            appendLine("设置 → 关于 → 应用日志 → 导出运行日志，把关键几行贴在这里。")
        }
        return "$REPO/issues/new?template=feedback.md&title=" + enc("[反馈] ") + "&body=" + enc(body)
    }

    private fun enc(raw: String): String = URLEncoder.encode(raw, "UTF-8")
}
