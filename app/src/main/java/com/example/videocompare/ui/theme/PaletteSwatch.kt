package com.example.videocompare.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.Canvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * 配色方案：**一行圆形色点 + 下方标签**。
 *
 * 形态为 2026-09-14 按参考图重做（原 `PaletteSwatchGrid` 2 行 ×4 列的方形卡已删）：
 * 色点 44dp、选中态是**双色勾**（白勾 + 深色描边），不再画描边圆环——圆环在 44dp 上
 * 只是「描边变粗」，读起来像按下而非选中；勾不受色盲影响，是主流色板的标准选中符号。
 *
 * **为什么一行只放 5 个**：44dp × 7 = 308dp，320dp 窄机上色点之间一个空隙都不剩、
 * 选中环会被容器切掉（实拍 `ui-preview/settings-redesign/dot-style-44dp-320.png`）。
 * 5 个 = 220dp，每个还能余约 12dp，标签（两字到三字，如「紫罗兰」）也不折行。
 *
 * 勾是双色描边而非单色：白色勾压在浅色主题的 7 个主色上对比度只有 6.4:1 尚可，
 * 但深色主题主色是很亮的浅紫/浅蓝（如紫罗兰 `#D0BCFF`），白勾只有 1.7:1 直接看不见；
 * 衬一圈深色描边后明暗两套主题共用同一个勾，不必按主题换色。
 */
@Composable
fun PaletteDotRow(
    selected: AppPalette,
    modifier: Modifier = Modifier,
    /** 当前明暗档位。色点必须显示**选中档位下**的实际主色，🚫 不要读 `isSystemInDarkTheme()`：
     * 用户选「深色」而系统停在浅色时，那一排点会全显示浅色版主色，与实际配色对不上。 */
    isDark: Boolean,
    onSelect: (AppPalette) -> Unit,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        AppPalette.entries.forEach { p ->
            val isSelected = p == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelect(p) }
                    .padding(horizontal = 2.dp, vertical = 2.dp)
                    // 触控目标 ≥44dp：色点放到 44dp 后本身已达标，但标签窄于色点时整格会缩，
                    // 这里兜住最小宽高，避免窄屏上「点不中」
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics {
                        this.selected = isSelected
                        contentDescription = "配色方案 ${p.label}"
                    },
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(p.swatchColor(isDark)),
                ) {
                    if (isSelected) PaletteCheckMark()
                }
                Text(
                    p.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
    }
}

/**
 * 双色勾（白勾 + 深色描边）。
 *
 * 为什么不用 `Icons.Default.Check` 叠两层：矢量图标要两个 `Icon` 手动对齐到像素，且线宽是
 * 图标自带的；这里用 Canvas 精确控制两笔的粗细差，深色只在白勾外缘露出约 1dp。
 */
@Composable
private fun PaletteCheckMark() {
    val outline = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(44.dp)) {
        val w = size.width
        val start = Offset(w * 0.29f, w * 0.52f)
        val mid = Offset(w * 0.43f, w * 0.66f)
        val end = Offset(w * 0.72f, w * 0.35f)
        val outerWidth = w * 0.14f
        val innerWidth = w * 0.09f
        // 先画粗的深色底，再压细的白勾：深色只在白勾外缘露出约 1dp 的一圈
        drawLine(outline, start, mid, strokeWidth = outerWidth, cap = StrokeCap.Round)
        drawLine(outline, mid, end, strokeWidth = outerWidth, cap = StrokeCap.Round)
        drawLine(Color.White, start, mid, strokeWidth = innerWidth, cap = StrokeCap.Round)
        drawLine(Color.White, mid, end, strokeWidth = innerWidth, cap = StrokeCap.Round)
    }
}
