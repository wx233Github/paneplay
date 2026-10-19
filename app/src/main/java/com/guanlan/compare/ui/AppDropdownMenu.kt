package com.guanlan.compare.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/**
 * 全项目**唯一**的下拉菜单外壳（用户 2026-10-18 拍板：所有下拉统一成参考图的菜单观感）。
 *
 * 负责四件与内容无关的事，内容（`DropdownMenuItem`）由调用方给：
 * 1. **圆角**取 `MaterialTheme.shapes.large`（16dp）—— 参考图是圆角浮层，不是 M3 默认的 4dp；
 * 2. **宽度随内容自适应**：`widthIn(min = 112.dp, max = 屏宽 − 32.dp)`，窄屏/200% 字阶下不顶出屏幕；
 * 3. **右边距（按实测位置补差额）**：M3 在「左对齐锚点 / 右对齐锚点 / 贴窗口左 / 贴窗口右」四个候选里
 *    挑一个放得下的（`DropdownMenuPositionProvider`，贴窗口那两条边距是 0）—— 同一份代码下，
 *    有的菜单右边缘离屏边约 16dp（选了右对齐锚点），有的直接贴屏边。**这不是一个能写死的常数**，
 *    故本组件让菜单**报自己的真实位置**，只把「超出 屏宽 − 16dp」的那部分补回去，其余一动不动；
 * 4. **底色可透传**：默认 `MenuDefaults.containerColor`，画面上的菜单（对比页倍速/逐格 ⋮）
 *    仍传 `surfaceContainerLowest` 保持白底（用户口径：底色保持现状，不统一）。
 *
 * ⚠ **锚点仍由调用方负责**：本组件必须放进**只包触发件**的 wrap `Box`（图标/文字按钮/箭头），
 * 否则菜单会跑到整行的左边缘（真机 2026-10-02 控制面板参考路、2026-10-18 解码方式各犯一次）。
 */
@Composable
internal fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    containerColor: Color = MenuDefaults.containerColor,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val screenWidthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val edgeMarginPx = with(density) { MenuEdgeMargin.roundToPx() }

    // 屏宽取当前配置：菜单是窗口级浮层，用屏幕宽而不是父容器宽，避免被局部约束误导
    val maxWidth = (LocalConfiguration.current.screenWidthDp.dp - 32.dp).coerceAtLeast(MinMenuWidth)

    // 当前施加的左移量。菜单自己报位置 → 只补差额。
    var shiftPx by remember { mutableIntStateOf(0) }
    // 本次展开是否已量过。**每次展开只量一次**：位置里含我们施加的位移，边量边改会自激振荡
    // （实测：Compose 直接报「did not get idle」，一直重组不停）。
    var measured by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) {
        if (expanded) {
            shiftPx = 0
            measured = false
        }
    }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = Modifier.widthIn(min = MinMenuWidth, max = maxWidth),
        shape = MaterialTheme.shapes.large,
        containerColor = containerColor,
        offset = DpOffset(x = with(density) { (-shiftPx).toDp() }, y = MenuAnchorGap),
    ) {
        Box(
            Modifier.onGloballyPositioned { coords ->
                if (measured) return@onGloballyPositioned
                // ⚠ 必须用 `positionOnScreen()` 而不是 `positionInWindow()`：菜单在 Popup 里，
                // 那个窗口的原点就是菜单自己 —— window/root 坐标恒从 0 起（实测 36px），
                // 只有 on-screen 坐标才是它在整块屏幕上的真实位置（实测 592px）。
                @Suppress("DEPRECATION")
                val rightPx = coords.positionOnScreen().x.toInt() + coords.size.width
                // 量的时候 `shiftPx` 还是 0（见上面的 LaunchedEffect），所以这就是 M3 的原位置
                shiftPx = menuShiftPx(
                    rawRightPx = rightPx,
                    screenWidthPx = screenWidthPx,
                    edgeMarginPx = edgeMarginPx,
                )
                measured = true
            },
        ) {
            Column { content() }
        }
    }
}

/**
 * 菜单**右边缘**离屏幕边的最小距离。
 *
 * 🚫 不得改成 0：改成 0 就回到「菜单贴着屏幕边」的老问题（真机 2026-10-19 倍速菜单）。
 */
internal val MenuEdgeMargin = 16.dp

/** 菜单与触发件的竖直间距（留一点更像"从按钮下展开"）。 */
internal val MenuAnchorGap = 4.dp

/**
 * 需要把菜单左移多少像素（0 = 不用移）。
 *
 * `rawRightPx` 是**未施加位移时**菜单右边缘会落在的 x（由实测位置 + 已施加位移还原）。
 * 只补「超出 屏宽 − 边距」的部分：右边缘本来就在安全区内 → 0（一动不动）；
 * 贴到屏边 → 补满 16dp；中间状态 → 补差额。
 *
 * 上限是 `edgeMarginPx` 本身：M3 保证菜单不会超出窗口，所以「贴边」时补满 16dp 就到目标，
 * 永远不需要移更多。这条上限同时挡住「测到的坐标偏大」那类误差（实测 Robolectric 的 popup
 * on-screen 坐标比真实位置大约 37px，没有它就会多移，观感正是用户否掉的「菜单被推太左」）。
 *
 * 抽成纯函数是为了能被机器判这件事（门 `AppDropdownMenuShiftTest`），而不是靠肉眼看图。
 */
internal fun menuShiftPx(
    rawRightPx: Int,
    screenWidthPx: Int,
    edgeMarginPx: Int,
): Int = (rawRightPx - (screenWidthPx - edgeMarginPx))
    .coerceIn(0, edgeMarginPx)

/**
 * 菜单最小宽度。
 *
 * 与 M3 `DropdownMenu` 自带的下限同档：命令型菜单只有一项时（如「从历史中移除」）不该缩成
 * 一个比触发图标还窄的窄条 —— 那读起来像被裁过，而不是一个菜单。
 */
internal val MinMenuWidth = 112.dp
