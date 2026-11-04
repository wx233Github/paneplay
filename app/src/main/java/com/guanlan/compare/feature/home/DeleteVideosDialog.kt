package com.guanlan.compare.feature.home

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.guanlan.compare.media.library.LibraryVideo

/**
 * 删除视频的**应用内确认框**（用户 2026-10-30 定：删除界面改用 M3 样式）。
 *
 * 为什么还要自己弹一次：原来直接调 `MediaStore.createDeleteRequest` 交给系统画确认框，那张脸是
 * 系统的（Android 11+ 不可定制）。现在先在应用内问一次，拿到「所有文件访问」权限时直接删、不再
 * 弹系统框；没有那个权限才回退到系统确认（那时会出现两次确认，是权限不足的必然结果）。
 *
 * 不在这里做「撤销」：MediaStore 删除不可恢复，给一个假撤销比没有更糟。
 */
@Composable
internal fun DeleteVideosDialog(
    videos: List<LibraryVideo>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("删除 ${videos.size} 个视频？") },
        text = {
            Text(
                if (videos.size == 1) {
                    "「${videos.single().displayName}」会从设备上移除，删除后无法恢复。"
                } else {
                    "选中的 ${videos.size} 个视频会从设备上移除，删除后无法恢复。"
                },
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("删除", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
