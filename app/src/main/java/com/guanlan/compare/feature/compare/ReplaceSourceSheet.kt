package com.guanlan.compare.feature.compare

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.guanlan.compare.feature.home.LibraryVideoThumbnail
import com.guanlan.compare.media.library.LibraryVideo
import com.guanlan.compare.ui.format.DisplayFormat
import com.guanlan.compare.ui.glass.BottomPanel

/**
 * 「更换某一路视频」的小型视频库选择面板。
 *
 * 交互有两层：
 * 1. 顶部「从文件管理器选择」——跳到系统文件选择器，挑视频库以外的文件；
 * 2. 下面的视频库列表——按播放列表的样子（缩略图 + 名称 + 时长/体积）直接点选替换。
 *
 * 复用 [BottomPanel]（本仓统一的浮起面板外壳），外观与「显示方式」「视频信息」一致。
 * 面板内容由 `BottomPanel` 内部滚动，故这里直接用 `forEach` 铺列表，不再嵌 `LazyColumn`
 * （嵌套可滚动容器会和外壳的 `verticalScroll` 打架）。
 */
@Composable
internal fun ReplaceSourceSheet(
    videos: List<LibraryVideo>,
    currentUri: Uri?,
    onDismiss: () -> Unit,
    onPick: (LibraryVideo) -> Unit,
    onOpenFileManager: () -> Unit,
) {
    BottomPanel(
        title = "更换视频",
        onDismiss = onDismiss,
        maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.72f,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // ① 文件管理器入口：视频库没有想要的，直接调系统选择器
            Surface(
                onClick = onOpenFileManager,
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.FolderOpen, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "从文件管理器选择",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            "挑选视频库以外的视频文件",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            // ② 视频库列表
            if (videos.isEmpty()) {
                Text(
                    "视频库为空。可点上面的「从文件管理器选择」直接挑一个视频。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                )
            } else {
                Text(
                    "从视频库选择",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
                )
                videos.forEach { video ->
                    val isCurrent = currentUri != null && video.uri == currentUri
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isCurrent) { onPick(video) }
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LibraryVideoThumbnail(
                            video = video,
                            size = 72.dp to 40.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                video.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val subtitle = listOfNotNull(
                                DisplayFormat.duration(video.durationMs),
                                DisplayFormat.size(video.sizeBytes),
                            ).joinToString(" · ")
                            if (subtitle.isNotEmpty()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (isCurrent) {
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                Icons.Default.Check,
                                contentDescription = "当前视频",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}
