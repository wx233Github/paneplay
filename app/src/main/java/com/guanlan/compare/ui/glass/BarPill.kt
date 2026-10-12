package com.guanlan.compare.ui.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp

/**
 * 共享药丸的左边缘（px）。
 *
 * **内容区 = 整宽扣掉 `contentPadding` 左右** —— 各项是 `weight` 均分在内容区里的，
 * 药丸不扣这一截就会整体偏（用户报「药丸落点和各项对不齐、像是闪到别处」）。
 *
 * 抽成纯函数是为了能被机器判：几何对了，观感问题就只剩"有没有逐帧动"（由 `settleBarPill` 的门守）。
 */
internal fun barPillLeftPx(
    widthPx: Float,
    padStartPx: Float,
    padEndPx: Float,
    fraction: Float,
    widthFraction: Float,
): Float {
    val content = (widthPx - padStartPx - padEndPx).coerceAtLeast(0f)
    val pillWidth = content * widthFraction
    val left = padStartPx + content * fraction - pillWidth / 2f
    val maxLeft = (widthPx - padEndPx - pillWidth).coerceAtLeast(padStartPx)
    return left.coerceIn(padStartPx, maxLeft)
}

/**
 * 底栏的**共享药丸**：整条栏一枚块，位置由 [fraction]（0..1，按内容区比例）决定。
 *
 * ⚠ 必须是**独立绘制节点**（不是挂在玻璃表面那一个节点上的 `drawBehind`）：玻璃档的表面是
 * AGSL 着色器，同一节点内的绘制会跟着那一层一起被缓存 → 药丸的逐帧变化不重绘，
 * 观感就是"只会闪、不会动"（用户报障）。
 */
@Composable
internal fun BarPillIndicator(
    fraction: (() -> Float)?,
    widthFraction: Float,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.secondaryContainer,
) {
    if (fraction == null || widthFraction <= 0f) return
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val padStart = with(density) {
        contentPadding.calculateStartPadding(layoutDirection).toPx()
    }
    val padEnd = with(density) {
        contentPadding.calculateEndPadding(layoutDirection).toPx()
    }
    Canvas(modifier.fillMaxSize()) {
        val padY = 8.dp.toPx()
        val content = (size.width - padStart - padEnd).coerceAtLeast(0f)
        val pillWidth = content * widthFraction
        drawRoundRect(
            color = color,
            topLeft = Offset(
                barPillLeftPx(size.width, padStart, padEnd, fraction(), widthFraction),
                padY,
            ),
            size = Size(pillWidth, size.height - padY * 2),
            cornerRadius = CornerRadius((size.height - padY * 2) / 2f),
        )
    }
}
