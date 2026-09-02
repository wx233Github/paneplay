package com.example.videocompare.ui.theme

import androidx.compose.ui.unit.dp

/**
 * 页面级内容边距 token，对应 md3-live.html 的 `--page-space`（12px）。
 *
 * 只承载「页面/面板内容容器」的统一边距；组件内局部间距（如 spacedBy、popover bar 内 padding）
 * 不属于此 token，按组件自身布局保留。
 */
object Spacing {
    /** 页面/面板内容容器统一边距（--page-space 12px）。 */
    val page = 12.dp
}
