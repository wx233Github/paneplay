package com.guanlan.compare.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
 * 3. **右边距（按需）**：M3 只把菜单左边缘对齐触发件、且**仅当溢出**（> 屏宽 − 8dp）才夹紧，
 *    于是「刚好放得下」那一档会**右边缘压在屏幕边上**（真机 2026-10-19 倍速菜单贴边）。
 *    本组件量出锚点位置与菜单内容宽，**只在会贴边时才把菜单左移**（补到 16dp），其余菜单不动；
 * 4. **底色可透传**：默认 `MenuDefaults.containerColor`，画面上的菜单（对比页倍速/逐格 ⋮）
 *    仍传 `surfaceContainerLowest` 保持白底（用户口径：底色保持现状，不统一）。
 *
 * ⚠ **锚点仍由调用方负责**：本组件必须放进**只包触发件**的 wrap `Box`（图标/文字按钮/箭头），
 * 否则菜单会跑到整行的左边缘（真机 2026-10-02 控制面板参考路、2026-10-18 解码方式各犯一次）。
 * 本组件在里面放一个**零尺寸测量点**（与触发件同在那一层、左上角即锚点左边缘），用来算边距。
 * 位置本身没有源码门（Popup 是独立窗口、语义坐标分不出两态），但位移量是纯函数 [menuShiftPx]，
 * 由 `AppDropdownMenuShiftTest` 机器判「只在贴边时才移」。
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

    // 锚点（= 调用方那个 wrap Box）在窗口里的左边缘：M3 把菜单左边缘对齐它
    var anchorLeftPx by remember { mutableIntStateOf(0) }
    // 菜单内容的自然宽度（用 intrinsic 量，与 M3 自己的定宽口径一致）
    var contentWidthPx by remember { mutableIntStateOf(0) }

    // 屏宽取当前配置：菜单是窗口级浮层，用屏幕宽而不是父容器宽，避免被局部约束误导
    val maxWidth = (LocalConfiguration.current.screenWidthDp.dp - 32.dp).coerceAtLeast(MinMenuWidth)
    val shiftPx = menuShiftPx(
        anchorLeftPx = anchorLeftPx,
        contentWidthPx = contentWidthPx,
        screenWidthPx = screenWidthPx,
        edgeMarginPx = edgeMarginPx,
    )

    // 零尺寸测量点：与触发件同层，落在 wrap Box 的左上角 = 菜单锚点的左边缘。
    // 🚫 调用方那个 Box 不能带对齐/内边距（会把这个点挪离锚点左边缘）。
    Box(Modifier.onGloballyPositioned { anchorLeftPx = it.positionInRoot().x.toInt() })
    // 只量不画：菜单内容的自然宽度（`IntrinsicSize.Max` 与 M3 的定宽口径同源）
    SubcomposeLayout { constraints ->
        val measurables = subcompose(MeasurementKey) {
            // ⚠ 测量副本必须**清掉语义**：它不画，但会把菜单项塞进语义树（无障碍会读两遍、
            // 测试里 `onNodeWithText` 会「找到 2 个节点」）。
            Column(Modifier.width(IntrinsicSize.Max).clearAndSetSemantics {}) { content() }
        }
        contentWidthPx = measurables.firstOrNull()?.maxIntrinsicWidth(constraints.maxWidth) ?: 0
        layout(0, 0) {}
    }
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = Modifier.widthIn(min = MinMenuWidth, max = maxWidth),
        shape = MaterialTheme.shapes.large,
        containerColor = containerColor,
        // 只在会贴边时左移（见 `menuShiftPx`），其余菜单保持原位
        offset = DpOffset(x = with(density) { (-shiftPx).toDp() }, y = MenuAnchorGap),
        content = content,
    )
}

/** 测量用的 subcompose 键（固定值即可：同一实例只有一份菜单内容）。 */
private const val MeasurementKey = "appDropdownMenuMeasure"

/**
 * 菜单**右边缘**离屏幕边的最小距离。
 *
 * 🚫 不得改成 0：改成 0 就回到「刚好放得下」那一档贴边的老问题（真机 2026-10-19）。
 */
internal val MenuEdgeMargin = 16.dp

/** 菜单与触发件的竖直间距（留一点更像"从按钮下展开"）。 */
internal val MenuAnchorGap = 4.dp

/**
 * 需要把菜单左移多少像素（0 = 不用移）。
 *
 * 抽成纯函数是为了能被机器判「**只在贴边时才移**」（门 `AppDropdownMenuShiftTest`）：
 * 写成恒移 16dp 时「离边很远」那几档照样绿，而它们正是用户不接受的那部分。
 *
 * M3 的落点：左边缘对齐锚点、溢出时夹到屏幕内。故右边缘最多是
 * `min(锚点左 + 菜单宽, 屏宽)` —— 超出「屏宽 − 16dp」多少就左移多少，没超就是 0（不动）。
 * ⚠ 不按 M3 的 8dp 夹紧余量去算：那一档在真机上实测就是**贴到屏幕边**（2026-10-19 倍速菜单），
 * 按 0 余量算才不会少移。
 */
internal fun menuShiftPx(
    anchorLeftPx: Int,
    contentWidthPx: Int,
    screenWidthPx: Int,
    edgeMarginPx: Int,
): Int {
    if (contentWidthPx <= 0 || screenWidthPx <= 0) return 0
    val right = minOf(anchorLeftPx + contentWidthPx, screenWidthPx)
    return (right - (screenWidthPx - edgeMarginPx)).coerceAtLeast(0)
}

/**
 * 菜单最小宽度。
 *
 * 与 M3 `DropdownMenu` 自带的下限同档：命令型菜单只有一项时（如「从历史中移除」）不该缩成
 * 一个比触发图标还窄的窄条 —— 那读起来像被裁过，而不是一个菜单。
 */
internal val MinMenuWidth = 112.dp
