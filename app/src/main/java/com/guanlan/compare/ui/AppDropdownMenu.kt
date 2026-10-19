package com.guanlan.compare.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.DpOffset

/**
 * 全项目**唯一**的下拉菜单外壳（用户 2026-10-18 拍板：所有下拉统一成参考图的菜单观感）。
 *
 * 只负责三件与内容无关的事，内容（`DropdownMenuItem`）由调用方给：
 * 1. **圆角**取 `MaterialTheme.shapes.large`（16dp）—— 参考图是圆角浮层，不是 M3 默认的 4dp 小圆角；
 * 2. **宽度随内容自适应**：`widthIn(min = 112.dp, max = 屏宽 − 32.dp)`，窄屏/200% 字阶下不顶出屏幕；
 * 3. **底色可透传**：默认 `MenuDefaults.containerColor`，画面上的菜单（对比页倍速/逐格 ⋮）
 *    仍传 `surfaceContainerLowest` 保持白底（用户口径：底色保持现状，不统一）。
 *
 * ⚠ **锚点仍由调用方负责**，本组件管不到：`DropdownMenu` 锚的是**父布局节点**，
 * 必须把本组件放进**只包触发件**的 wrap `Box`（图标/文字按钮/箭头），
 * 否则菜单会跑到整行的左边缘（真机 2026-10-02 控制面板参考路、2026-10-18 解码方式各犯一次）。
 * 该位置没有源码门（Popup 是独立窗口，语义坐标分不出两态），靠出图复核。
 */
@Composable
internal fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    containerColor: Color = MenuDefaults.containerColor,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 屏宽取当前配置：菜单是窗口级浮层，用屏幕宽而不是父容器宽，避免被局部约束误导
    val maxWidth = (LocalConfiguration.current.screenWidthDp.dp - 32.dp).coerceAtLeast(MinMenuWidth)
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = Modifier.widthIn(min = MinMenuWidth, max = maxWidth),
        shape = MaterialTheme.shapes.large,
        containerColor = containerColor,
        // ⚠ 必须整体左移一档：M3 把菜单**左边缘对齐触发件**、只有「左 + 宽 > 屏宽 − 8dp」时才
        // 夹紧，于是「刚好放得下」那一档会**右边缘压在屏幕边上**（真机 2026-10-19：倍速菜单贴边，
        // 而同一套的 ⋮ 菜单因溢出被夹紧、反而有边距）。统一左移后两者都有 ≥16dp 边距。
        offset = DpOffset(x = -MenuEdgeMargin, y = MenuAnchorGap),
        content = content,
    )
}

/**
 * 菜单**右边缘**离屏幕边的最小距离。
 *
 * 见上面 `offset` 那段：M3 的定位没有这个保护，靠这一档固定位移补出来。
 * 🚫 不得改成 0（改回去倍速那类「刚好放得下」的菜单会重新贴边）。
 */
internal val MenuEdgeMargin = 16.dp

/** 菜单与触发件的竖直间距（原 `DropdownMenu` 默认贴边，留一点更像"从按钮下展开"）。 */
internal val MenuAnchorGap = 4.dp

/**
 * 菜单最小宽度。
 *
 * 与 M3 `DropdownMenu` 自带的下限同档：命令型菜单只有一项时（如「从历史中移除」）不该缩成
 * 一个比触发图标还窄的窄条 —— 那读起来像被裁过，而不是一个菜单。
 */
internal val MinMenuWidth = 112.dp
