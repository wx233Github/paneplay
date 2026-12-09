package com.paneplay.ui.theme

import java.net.URLEncoder

/**
 * 关于页「反馈与建议」跳转的 GitHub Issues 地址。
 *
 * 走 issue 模板（仓库内 `.github/ISSUE_TEMPLATE/feedback.yml`）+ 预填参数：
 * 用户点一下即可带着版本、构建变体、机型提交，省去在正文里手写环境信息（排障常缺这一项）。
 */
object FeedbackIssues {
    private const val REPO = "https://github.com/wx233Github/paneplay"

    /** 已有反馈列表：问题与建议都在同一个仓库的 Issues 里。 */
    const val LIST_URL: String = "$REPO/issues"

    /**
     * 新建反馈地址：`template` 选模板，`title`/`body` 预填环境信息。
     * 参数必须 URL 编码——机型含空格、括号，不编码时部分浏览器会截断查询串。
     */
    fun newIssueUrl(buildLabel: String, deviceLabel: String): String {
        val body = buildString {
            appendLine("### 环境")
            appendLine("- 版本：$buildLabel")
            appendLine("- 设备：$deviceLabel")
            appendLine()
            appendLine("### 现象")
            appendLine("（发生了什么？期望是什么？）")
            appendLine()
            appendLine("### 复现步骤")
            appendLine("1. ")
        }
        return "$REPO/issues/new?template=feedback.yml&title=" + enc("[反馈] ") + "&body=" + enc(body)
    }

    private fun enc(raw: String): String = URLEncoder.encode(raw, "UTF-8")
}
