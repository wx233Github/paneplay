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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
        Box(Modifier.size(22.dp).clip(CircleShape).background(p.swatchColor(isSystemInDarkTheme()))) {
            if (selected) {
                Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(14.dp).align(Alignment.Center))
            }
        }
        Text(p.label, fontSize = 10.sp, maxLines = 1, modifier = Modifier.padding(top = 6.dp))
    }
}
