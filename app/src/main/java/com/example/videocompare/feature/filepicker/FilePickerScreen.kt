package com.example.videocompare.feature.filepicker

import android.os.Environment
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** 视频扩展名 */
private val VIDEO_EXT = setOf("mp4", "mkv", "webm", "mov", "avi", "m2ts", "ts", "flv", "wmv", "m4v")

private fun isVideoFile(f: File): Boolean = f.isFile && f.extension.lowercase() in VIDEO_EXT

/**
 * 自研文件导入器：目录树浏览 + 全盘扫描清单双入口，支持显示隐藏文件，多选视频导入。
 * 调用方需先确认已获 MANAGE_EXTERNAL_STORAGE（全部文件访问）。
 */
@Composable
fun FilePickerDialog(
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit,
) {
    var tab by remember { mutableStateOf(0) }
    var showHidden by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择视频") },
        text = {
            Column(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    listOf("目录浏览", "扫描全部").forEachIndexed { i, label ->
                        TextButton(onClick = { tab = i }) {
                            Text(label, fontWeight = if (i == tab) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                    Box(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("显示隐藏", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = showHidden, onCheckedChange = { showHidden = it })
                    }
                }
                HorizontalDivider()
                when (tab) {
                    0 -> DirectoryTree(showHidden, selected)
                    else -> FullScanList(showHidden, selected)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = selected.size in 2..4, onClick = { onConfirm(selected.toList()) }) {
                Text(if (selected.isEmpty()) "导入所选" else "导入所选（${selected.size}）")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 目录树：逐层进入，视频文件可多选 */
@Composable
private fun DirectoryTree(showHidden: Boolean, selected: SnapshotStateList<String>) {
    val root = remember { Environment.getExternalStorageDirectory() }
    var dir by remember { mutableStateOf(root) }
    val entries = dir.listFiles()?.toList() ?: emptyList()
    val visible = entries.filter { showHidden || !it.isHidden }
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
        item {
            if (dir.parentFile != null) {
                Row(
                    Modifier.fillMaxWidth().clickable { dir = dir.parentFile ?: root }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.ArrowBack, null, tint = MaterialTheme.colorScheme.primary)
                    Text("  上级目录", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
                HorizontalDivider()
            }
            Text(dir.path, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(visible) { f ->
            val video = isVideoFile(f)
            Row(
                Modifier.fillMaxWidth()
                    .then(if (video) Modifier.clickable { toggle(selected, f.absolutePath) } else Modifier.clickable { if (f.isDirectory) dir = f })
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = f.absolutePath in selected,
                    onCheckedChange = if (video) { { toggle(selected, f.absolutePath) } } else null,
                    enabled = video,
                )
                Icon(if (f.isDirectory) Icons.Default.Folder else Icons.Default.Movie, null,
                    tint = if (f.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                Text("  ${f.name}", style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            }
        }
    }
}

/** 全盘扫描：递归收集所有视频成多选清单 */
@Composable
private fun FullScanList(showHidden: Boolean, selected: SnapshotStateList<String>) {
    var videos by remember { mutableStateOf<List<File>>(emptyList()) }
    var scanning by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        videos = withContext(Dispatchers.IO) {
            val out = mutableListOf<File>()
            collectVideos(out, Environment.getExternalStorageDirectory(), showHidden)
            out
        }
        scanning = false
    }
    if (scanning) {
        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("扫描中…", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
        items(videos) { f ->
            Row(
                Modifier.fillMaxWidth().clickable { toggle(selected, f.absolutePath) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = f.absolutePath in selected, onCheckedChange = { toggle(selected, f.absolutePath) })
                Icon(Icons.Default.Movie, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("  ${f.name}  · ${f.parentFile?.name.orEmpty()}", style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
        }
    }
}

private fun collectVideos(out: MutableList<File>, dir: File, showHidden: Boolean) {
    if (out.size >= 400) return
    val children = runCatching { dir.listFiles() }.getOrNull() ?: return
    for (f in children) {
        if (out.size >= 400) return
        if (!showHidden && f.isHidden) continue
        if (f.isDirectory) collectVideos(out, f, showHidden)
        else if (isVideoFile(f)) out.add(f)
    }
}

private fun toggle(selected: SnapshotStateList<String>, path: String) {
    if (path in selected) selected.remove(path) else if (selected.size < 4) selected.add(path)
}