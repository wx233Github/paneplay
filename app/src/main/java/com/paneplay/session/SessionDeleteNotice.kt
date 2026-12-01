package com.paneplay.session

/**
 * 「已删除 N 个会话 · 撤销」这条提示的载荷。
 *
 * [token] 是**批次号**：撤销窗口开着时界面显示这条提示，窗口走满或用户撤销后宿主把它置空——
 * 界面按 token 变化重启效果器，提示随之收起（与视频删除那条 [com.paneplay.media.library.VideoDeleteNotice]
 * 同一范式）。
 */
data class SessionDeleteNotice(
    val count: Int,
    val token: Long,
)
