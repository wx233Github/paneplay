package com.guanlan.compare.feature.home

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.guanlan.compare.media.VideoThumbnailReader
import com.guanlan.compare.media.library.LibraryVideo
import com.guanlan.compare.media.library.LibraryThumbnailCache
import com.guanlan.compare.media.library.loadLibraryThumbnail
import com.guanlan.compare.session.RecentVideo
import com.guanlan.compare.session.SessionPresentation
import com.guanlan.compare.ui.format.DisplayFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 历史播放页的「视频」子列表。
 *
 * 与同页的会话列表**并列**（由 `HistoryTab` 顶部的胶囊组切换），所以：
 * - 空表时**必须自己画空态**（旧横滚条是"空表什么都不画"，那时它只是会话列表上方的一截）；
 * - 行式排列（用户口径：两个子列表都用列表），不再是横向卡片条。
 */
@Composable
internal fun HistoryVideoList(
    videos: List<RecentVideo>,
    /** 库里的当前列表：只用来补**体积与分辨率**（`RecentVideo` 不存这两项，见 `RecentVideo` 的字段纪律）。 */
    library: List<LibraryVideo>,
    onOpen: (RecentVideo) -> Unit,
    onRemove: (RecentVideo) -> Unit,
    /** 由 `HistoryTab` 持有：段切换器要靠它判「正在滑动」从而收起。 */
    listState: LazyListState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    // 「上次播放的那一条」用**主题强调色**显示片名（用户要求）：一眼看出是哪一支。
    // 哪一条 = [lastPlayedUri]（纯函数，可门），不是「列表第一行」。
    val lastPlayedUri = remember(videos) { lastPlayedUri(videos) }
    if (videos.isEmpty()) {
        EmptyStateHint(
            title = "还没有播放记录",
            subtitle = "在「视频」里点一支视频，这里就会记下它",
            modifier = modifier,
        )
        return
    }
    // 「现在」在一次组合里固定一次：每行各取一次 `currentTimeMillis`，同一屏的相对时间会对不齐
    val nowMs = remember { System.currentTimeMillis() }
    val libraryByUri = remember(library) { library.associateBy { it.uri.toString() } }
    LazyColumn(state = listState, modifier = modifier.fillMaxSize(), contentPadding = contentPadding) {
        items(videos.size, key = { videos[it].uri }) { index ->
            val video = videos[index]
            HistoryRow(
                video = video,
                libraryVideo = libraryByUri[video.uri],
                nowMs = nowMs,
                highlighted = video.uri.toString() == lastPlayedUri,
                onClick = { onOpen(video) },
                onRemove = { onRemove(video) },
            )
        }
    }
}

/**
 * 一行的副标题：**上次播放的时间 + 看到哪儿**。
 *
 * 抽成纯函数（而不是埋在 Composable 里拼字符串）是为了能直接判：历史行的价值就在这两项，
 * 拼错了（比如进度取反、时间用了当前时刻）界面上看着仍然"像那么回事"。
 */
internal fun historySubtitle(
    video: RecentVideo,
    libraryVideo: LibraryVideo?,
    nowMs: Long,
): String {
    val parts = mutableListOf(relativePlayedAt(nowMs, video.lastPlayedAtMs))
    libraryVideo?.let { lib ->
        DisplayFormat.size(lib.sizeBytes)?.let { parts += it }
        // 图七那行的「2560p」就是**高度**；宽高都有效才画，免得出现「0p」
        if (lib.width > 0 && lib.height > 0) parts += "${lib.height}p"
    }
    return parts.joinToString(" · ")
}

/**
 * 相对时间（图七的「8分钟前」）。超过 30 天回落成日期 —— 「37 天前」不如直接给日期有用。
 *
 * 时钟回拨/未来时间（`delta < 0`）按「刚刚」处理：画「-3 分钟前」比不画更糟。
 */
internal fun relativePlayedAt(nowMs: Long, thenMs: Long): String {
    val delta = nowMs - thenMs
    return when {
        thenMs <= 0L -> "未播放"
        delta < 60_000L -> "刚刚"
        delta < 3_600_000L -> "${delta / 60_000L} 分钟前"
        delta < 86_400_000L -> "${delta / 3_600_000L} 小时前"
        delta < 30L * 86_400_000L -> "${delta / 86_400_000L} 天前"
        else -> SessionPresentation.lastOpenedAt(thenMs).substringBefore(' ')
    }
}

@Composable
private fun HistoryRow(
    video: RecentVideo,
    libraryVideo: LibraryVideo?,
    nowMs: Long,
    /** 是不是「上次播放的那一条」：是则片名用主题强调色。 */
    highlighted: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    // 与视频库**同一尺寸**（用户要求）：历史行的缩略图原来写死 72×40，比库页小一圈
    val (thumbWidth, thumbHeight) = rememberThumbnailSize()
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(thumbWidth, thumbHeight)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            HistoryVideoThumbnail(video = video, modifier = Modifier.fillMaxSize())
            // 看过的进度贴底画一条：一眼看出哪几支是接着看的，不用点进去
            if (video.positionMs > 0L && video.durationMs > 0L) {
                LinearProgressIndicator(
                    progress = { (video.positionMs.toFloat() / video.durationMs).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp),
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                video.displayName,
                style = MaterialTheme.typography.titleSmall,
                // 不写 fontWeight：字重唯一真源是 Type.kt，要强调就换颜色（rules-ui）
                color = if (highlighted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                historySubtitle(video, libraryVideo, nowMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // 行尾 ⋮（图七同款）：目前只有「从历史中移除」一条
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    Icons.Default.MoreVert,
                    "更多操作",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text("从历史中移除") },
                    onClick = {
                        menuExpanded = false
                        onRemove()
                    },
                )
            }
        }
    }
}

/**
 * 历史播放项的缩略图：**先试系统媒体库那一份、取不到再退跨进程抓帧**。
 *
 * 为什么必须两条路：历史里可能混着两种 URI —— 从视频库点开的（MediaStore，`loadThumbnail`
 * 一次 binder 调用就够）和从「导入…」（SAF）进来的（系统媒体库不认识它）。
 * 只留一条路的话，总有一类永远显示占位图标。
 */
@Composable
private fun HistoryVideoThumbnail(video: RecentVideo, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val key = video.uri
    val bitmap by produceState<android.graphics.Bitmap?>(
        initialValue = LibraryThumbnailCache.get(key) ?: ThumbnailCache.get(key),
        key,
    ) {
        if (value == null) {
            val uri = Uri.parse(key)
            value = loadLibraryThumbnail(context, uri)
                ?: withContext(Dispatchers.IO) { VideoThumbnailReader.read(context, uri) }
                    ?.also { ThumbnailCache.put(key, it) }
        }
    }
    val frame = bitmap
    if (frame != null) {
        Image(
            bitmap = frame.asImageBitmap(),
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.Crop,
        )
    } else {
        Icon(
            Icons.Default.Movie,
            contentDescription = null,
            modifier = modifier,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 「上次播放的那一条」是哪一支 —— 取 `lastPlayedAtMs` 最大的那个，**不是列表第一行**。
 *
 * 为什么单独抽成纯函数：列表排序口径将来一变（比如改成按体积排），`videos.first()` 就会指错人，
 * 而这种错在界面上只表现为「高亮标在了另一支上」，很难在真机上发现 —— 必须有机器判据。
 */
internal fun lastPlayedUri(videos: List<RecentVideo>): String? =
    videos.maxByOrNull { it.lastPlayedAtMs }?.uri?.toString()
