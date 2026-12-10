package com.paneplay.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.paneplay.diagnostics.RuntimeLog
import com.paneplay.update.UpdateInfo
import java.io.File
import java.util.Locale

/**
 * 「检查更新」底部抽屉（方案 C）。
 *
 * 宿主放在整棵 UI 的根部（`MainActivity.setContent` 里 `PanePlayTheme` 作用域内），不绑「设置→关于」，
 * 这样冷启动自动检查发现新版本时，无论当前在哪一页都能弹出。可见性由 `updateSheetOpen` 决定；
 * 只服务三种状态：发现新版本 / 下载中 / 下载完成。失败态走「关于页」行内极简副标题，不弹抽屉。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateCheckSheet(
    open: Boolean,
    status: UpdateStatus,
    channelLabel: String,
    onDismiss: () -> Unit,
    onLater: () -> Unit,
    onStartDownload: (UpdateInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: (File) -> Unit,
    onOpenGitHub: () -> Unit,
) {
    if (!open) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // 手势恢复开启（用户不接受「抽屉不能下滑关闭」）：下滑关闭重新可用。
    // 备注框内下滑不再带动抽屉，改由 NotesCard 的 nestedScroll 截住到边后的纵向位移；
    // 抽屉仍可从页头/按钮等非备注区下滑关闭。
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        when (status) {
            is UpdateStatus.Available -> AvailableContent(
                info = status.info,
                channelLabel = channelLabel,
                onLater = onLater,
                onStartDownload = onStartDownload,
                onOpenGitHub = onOpenGitHub,
            )
            is UpdateStatus.Downloading -> DownloadingContent(status, onCancelDownload)
            is UpdateStatus.Ready -> ReadyContent(status, channelLabel, onInstall)
            else -> Unit
        }
    }
}

@Composable
private fun AvailableContent(
    info: UpdateInfo,
    channelLabel: String,
    onLater: () -> Unit,
    onStartDownload: (UpdateInfo) -> Unit,
    onOpenGitHub: () -> Unit,
) {
    // 面板高度随内容自适应，最高约屏高 2/3（用户 2026-12-09 指定按截图高度限制）；
    // 备注超限改在备注框内部滚动，面板不再长高、底部不留空。
    // 面板内容区上限：按用户 2026-12-10 指定取屏高 0.6（实测整屏约 2/3），备注区随之收窄。
    val panelMaxHeight = (LocalConfiguration.current.screenHeightDp.dp * 0.6f)
    Column(
        Modifier.fillMaxWidth()
            .heightIn(max = panelMaxHeight)
            .padding(horizontal = 24.dp)
            .padding(top = 4.dp, bottom = 20.dp),
    ) {
        SheetTitle(Icons.Filled.NewReleases, "发现新版本", "来自 GitHub Releases · $channelLabel", onOpenGitHub = onOpenGitHub)
        Spacer(Modifier.height(16.dp))
        VersionRow(com.paneplay.BuildConfig.VERSION_NAME, info.tagName)
        Spacer(Modifier.height(12.dp))
        SizeLine(info.apkSize)
        Spacer(Modifier.height(16.dp))
        NotesCard(info.notes, Modifier.weight(1f, fill = false))
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // 「稍后」= 轻背景色（FilledTonal，无描边），与「立即更新」同高同宽、圆角 12dp，不用全圆角胶囊。
            FilledTonalButton(
                onClick = onLater,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
            ) { Text("稍后") }
            Button(
                onClick = { onStartDownload(info) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
            ) { Text("立即更新") }
        }
    }
}

@Composable
private fun DownloadingContent(status: UpdateStatus.Downloading, onCancelDownload: () -> Unit) {
    val total = status.total
    val fraction = if (total > 0L) (status.downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 28.dp)) {
        SheetTitle(Icons.Filled.Download, "正在下载更新", "请保持前台运行，下载中可取消")
        Spacer(Modifier.height(18.dp))
        if (total > 0L) {
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            )
        } else {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (total > 0L) {
                    "已下载 ${formatMb(status.downloaded)} / ${formatMb(total)}"
                } else {
                    "已下载 ${formatMb(status.downloaded)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            if (total > 0L) {
                Text(
                    "${(fraction * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        FilledTonalButton(
            onClick = onCancelDownload,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("取消下载") }
    }
}

@Composable
private fun ReadyContent(status: UpdateStatus.Ready, channelLabel: String, onInstall: (File) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 28.dp)) {
        SheetTitle(Icons.Filled.CheckCircle, "下载完成", "来自 GitHub Releases · $channelLabel")
        Spacer(Modifier.height(16.dp))
        VersionRow(com.paneplay.BuildConfig.VERSION_NAME, status.info.tagName)
        Spacer(Modifier.height(12.dp))
        SizeLine(status.sizeBytes)
        Spacer(Modifier.height(16.dp))
        NotesCard(status.info.notes, Modifier.heightIn(max = 220.dp))
        Spacer(Modifier.height(14.dp))
        Text(
            "已下载完成，正在调起系统安装…",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { onInstall(status.file) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("立即安装") }
    }
}

@Composable
private fun SheetTitle(icon: ImageVector, title: String, subtitle: String, onOpenGitHub: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onOpenGitHub != null) {
            IconButton(onClick = onOpenGitHub) {
                Icon(
                    Icons.Outlined.OpenInNew,
                    contentDescription = "在 GitHub 查看",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun VersionRow(currentLabel: String, newLabel: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        VersionChip("当前 $currentLabel", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
        Text("→", color = MaterialTheme.colorScheme.onSurfaceVariant)
        VersionChip("新 $newLabel", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun VersionChip(text: String, container: androidx.compose.ui.graphics.Color, content: androidx.compose.ui.graphics.Color) {
    Surface(shape = RoundedCornerShape(8.dp), color = container) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = content,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun SizeLine(bytes: Long) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Outlined.Archive,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            "安装包大小 ${formatMb(bytes)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NotesCard(notes: String, modifier: Modifier = Modifier) {
    val notesScroll = rememberScrollState()
    // 备注框到顶/底后，剩余纵向位移在这里截住，不再冒泡给抽屉的 nested-scroll 通道（避免带起整个抽屉）。
    // pre 阶段仅在「该方向已到边界」时才吃：无条件预消费会把备注框自身的滚动一起吃掉，等于禁滚。
    val swallowSheetDrag = remember(notesScroll) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val atEdge = if (available.y > 0f) {
                    !notesScroll.canScrollBackward
                } else {
                    !notesScroll.canScrollForward
                }
                return if (atEdge) Offset(0f, available.y) else Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset =
                if (source == NestedScrollSource.UserInput) Offset(0f, available.y) else Offset.Zero
        }
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .nestedScroll(swallowSheetDrag)
                // 取证（2026-12-10）：只观察不消费。Initial 阶段记录事件类型、该 change 是否已被消费、
                // 本次位移与本备注框能否继续上下滚，用来判定到底是谁在抢这次手势。绝对不 consume。
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull() ?: continue
                            val type = when (event.type) {
                                PointerEventType.Press -> "Press"
                                PointerEventType.Move -> "Move"
                                PointerEventType.Release -> "Release"
                                else -> event.type.toString()
                            }
                            RuntimeLog.log(
                                "sheetdrag: $type consumed=${change.isConsumed} " +
                                    "dy=${change.positionChange().y} " +
                                    "back=${notesScroll.canScrollBackward} " +
                                    "fwd=${notesScroll.canScrollForward} " +
                                    "scroll=${notesScroll.value}",
                            )
                        }
                    }
                }
                .verticalScroll(notesScroll)
                .padding(14.dp),
        ) {
            LightMarkdown(notes.ifBlank { "暂无更新说明" })
        }
    }
}

private fun formatMb(bytes: Long): String {
    if (bytes <= 0L) return "—"
    return String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
}
