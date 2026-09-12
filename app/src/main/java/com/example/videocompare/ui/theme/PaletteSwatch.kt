package com.example.videocompare.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaletteSwatchGrid(selected: AppPalette, modifier: Modifier = Modifier, onSelect: (AppPalette) -> Unit) {
    // 基准 .palette-grid：固定 4 列等宽（7 个时末行 3 个靠左）。BoxWithConstraints 只算宽度，行布局交给 Column
    BoxWithConstraints(modifier) {
        val itemWidth = (maxWidth - 8.dp * 3) / 4
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppPalette.entries.take(4).forEach { p ->
                    PaletteSwatch(p, p == selected, itemWidth) { onSelect(p) }
                }
            }
            if (AppPalette.entries.size > 4) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppPalette.entries.drop(4).forEach { p ->
                        PaletteSwatch(p, p == selected, itemWidth) { onSelect(p) }
                    }
                }
            }
        }
    }
}

@Composable
fun PaletteSwatch(p: AppPalette, selected: Boolean, itemWidth: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Column(
        Modifier.width(itemWidth)
            .clip(MaterialTheme.shapes.medium)
            // 基准未选中透明底 + outline 描边，选中 secondary-container
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .border(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(p.swatchColor(isSystemInDarkTheme())))
        // 选中态靠描边与容器色表达，不叠勾图标（用户拍板：全应用选中态去勾）
        Text(p.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.padding(top = 6.dp))
    }
}

/**
 * 配色方案：**一行圆形色点 + 下方标签**（设置页设计稿的形制）。
 *
 * 与 [PaletteSwatchGrid] 的区别：Grid 是 2 行 × 4 列的方形卡（每个带外框、22dp 色块、
 * 标签），7 个方案占约 170dp；圆点一行放得下，高度降到约 56dp，且视觉上「一排色卡」
 * 比「七张卡片」更直接表达「选一个颜色」。
 *
 * 选中态用**外描边加粗**：色点本身已是强色，选中需要的是位置指示而不是再叠一层颜色。
 */
@Composable
fun PaletteDotRow(selected: AppPalette, modifier: Modifier = Modifier, onSelect: (AppPalette) -> Unit) {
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
                    .padding(horizontal = 2.dp, vertical = 2.dp),
            ) {
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(p.swatchColor(isSystemInDarkTheme()))
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape,
                        ),
                )
                Text(
                    p.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
    }
}
