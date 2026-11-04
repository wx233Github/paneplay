package com.guanlan.compare.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/**
 * 失联占位里那枚影片图标的尺寸。
 *
 * 44dp 是用户 2026-10-31 在稿页上选定的档（占位块 64dp 高的 69%）：28dp 那一版反馈「太小」，
 * 而改前历史页把图标 `fillMaxSize()` 铺满整块，视觉分量又在另一个极端。
 */
internal val LostMediaIconSize = 44.dp

/**
 * 「这一行的视频文件不在了」的占位底片：与缩略图**同尺寸**的实心底 + 居中影片图标。
 *
 * 只此一份实现（历史页 / 收藏页共用）。2026-10-31 之前两页各写一套：收藏是 24dp 星形居中、
 * 历史是 `fillMaxSize()` 的场记板铺满整块 —— 同一件事两种观感，用户报「被删除的视频背景没有统一」。
 * 底色沿用收藏页那块的 `surfaceContainerHighest`（用户 2026-10-31 拍板实心底、不用虚线描边：
 * 虚线在低分辨率屏上会糊成一条灰线，反而更像"没加载出来"）。
 *
 * 图标 `contentDescription` 留空：语义由行内的「找不到该文件」文案承载，
 * 读屏再念一遍「影片」只会重复。
 */
@Composable
internal fun LostMediaBadge() {
    val (width, height) = rememberThumbnailSize()
    Box(
        Modifier
            .size(width, height)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Default.Movie,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(LostMediaIconSize),
        )
    }
}
