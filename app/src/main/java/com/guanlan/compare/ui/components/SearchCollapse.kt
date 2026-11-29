package com.guanlan.compare.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt

/**
 * 把某个组件按 [fraction]（0..1）从**底部对齐**裁掉可见高度，用来做「随列表滚动收拢的搜索框」。
 *
 * 与 FolkPatch 的 `collapseWithTopAppBar(fraction)` 同一招：父布局量到的是收缩后的高度，
 * 所以收拢后**不再占位**（不是把内容画到 0 alpha 后仍留一条空白）。`fraction=1` 完全不裁。
 *
 * 必须挂在负责占位的那个 `Modifier` 链**最外层**（`collapseWithSearchFraction(f).height(56.dp)`），
 * 若把 `height` 写在外层，父布局仍按固定高度布局，收拢就只剩视觉上的空白。
 */
internal fun Modifier.collapseWithSearchFraction(fraction: Float): Modifier =
    this.clipToBounds().layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minHeight = 0))
        val visibleHeight = (placeable.height * fraction.coerceIn(0f, 1f)).roundToInt()
        layout(placeable.width, visibleHeight) {
            placeable.placeRelative(x = 0, y = visibleHeight - placeable.height)
        }
    }

/** 搜索词非空时显示清空按钮。 */
@Composable
internal fun ClearPanelSearchButton(query: String, onClear: () -> Unit) {
    if (query.isNotEmpty()) {
        IconButton(onClick = onClear) {
            Icon(Icons.Outlined.Close, contentDescription = "清空搜索", modifier = Modifier.size(18.dp))
        }
    }
}
