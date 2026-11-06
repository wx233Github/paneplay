package com.guanlan.compare.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** 磁贴高度照参考实现（only_player 的 `MenuTileButton` 是 84dp）。 */
internal val MoreTileHeight = 84.dp

/** 磁贴最小宽度照参考实现（`GridCells.Adaptive(92.dp)`）。 */
internal val MoreTileMinWidth = 92.dp

/**
 * 浮动卡片的**菜单页**内容：磁贴网格。
 *
 * 卡片本体（底、描边、投影、标题栏、进出动画）在 `PlayerPanel.kt` 的 `PlayerPanelCard` 里，
 * 这里只管这一页的网格 —— 参考实现同构：`MenuRootContent` 是 `FloatingPlayerPanel` 的一页。
 *
 * 磁贴项照参考实现的槽位：`VIDEO_INFO` 与 `VIDEO_FILTERS` 归菜单（`DefaultMenuControls`），
 * 顶栏不再为滤镜单开一枚键。
 */
@Composable
internal fun PlayerMenuContent(
    onOpenVideoInfo: () -> Unit,
    onOpenFilter: () -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = MoreTileMinWidth),
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            MoreTile(icon = Icons.Default.Info, label = "视频信息", onClick = onOpenVideoInfo)
        }
        item {
            MoreTile(icon = Icons.Outlined.Tune, label = "滤镜", onClick = onOpenFilter)
        }
    }
}

/** 一块磁贴：图标在上、标签在下、整体居中（与参考实现的 `MenuTileButton` 同构）。 */
@Composable
private fun MoreTile(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .height(MoreTileHeight)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.size(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
