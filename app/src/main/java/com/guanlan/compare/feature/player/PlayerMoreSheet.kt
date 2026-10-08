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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
 * 播放页的「更多」面板（参考实现 only_player 管它叫「菜单」，顶栏右端那枚键打开的就是它）。
 *
 * ## 布局照参考实现：**磁贴网格**，不是竖排列表
 * 参考实现的菜单根是 `LazyVerticalGrid(GridCells.Adaptive(92.dp))`，每项是一块 **84dp 高的磁贴**：
 * 图标 24dp 在上、标签在下、整体居中、标签最多两行（见其 `MenuRootContent.kt` / `MenuTileButton`）。
 * 之所以不用竖排列表：入口一多（参考实现 20 多条）竖排要滚很久，网格一屏能放十来个。
 *
 * 我们目前只有「视频信息」一条，但**结构先按参考立住** —— 以后加条目不必再动顶栏
 * （顶栏在 320dp × 200% 字阶下已有五枚元素，片名只剩「一部名…」）。
 *
 * 与参考实现的唯一差异：磁贴底片它用自家 panel token，我们一律走 `MaterialTheme` 的
 * `surfaceContainerHighest`（本仓禁令：业务组件不得散落 raw hex 与无规则圆角）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerMoreSheet(onDismiss: () -> Unit, onOpenVideoInfo: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            "更多",
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = MoreTileMinWidth),
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                MoreTile(icon = Icons.Default.Info, label = "视频信息", onClick = onOpenVideoInfo)
            }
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
