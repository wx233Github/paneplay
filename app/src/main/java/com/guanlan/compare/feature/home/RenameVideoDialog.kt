package com.guanlan.compare.feature.home

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.guanlan.compare.media.library.LibraryVideo
import com.guanlan.compare.media.library.VideoNameRules

/**
 * 视频改名的输入框。
 *
 * ## 为什么是"改名"而不是"显示别名"
 * 用户 2026-10 拍板：改**真实文件名**（不用本地别名）。代价是收藏按绝对路径存身份，
 * 落地后由宿主迁移那条 key（`FavoriteStore.retarget`）；会话/最近播放/缩略图缓存存 URI，
 * 改 `DISPLAY_NAME` 不动 URI，故不受影响。
 *
 * ## 三条约束
 * - **扩展名不可编辑**：写成 `.mp` 系统里就打不开了。界面把它固定显示在输入框右侧。
 * - **重名 / 非法字符就地拦住**：不允许点确定，不是提交后再报错。
 * - 空名不许提交。
 */
@Composable
internal fun RenameVideoDialog(
    video: LibraryVideo,
    /** 同目录下**其它**文件的名字（重名判据只跟同一个目录比）。 */
    siblingNames: Collection<String>,
    onDismiss: () -> Unit,
    /** 回传**新基名**（不含扩展名）。 */
    onConfirm: (String) -> Unit,
) {
    val extension = remember(video.uri) { VideoNameRules.extensionOf(video.displayName) }
    var text by remember(video.uri) { mutableStateOf(VideoNameRules.baseName(video.displayName)) }
    val error = VideoNameRules.validate(text, extension, siblingNames, video.displayName)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("重命名") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                isError = error != null,
                label = { Text("文件名") },
                // 扩展名钉在右侧：用户看得到"改的是名字、不是格式"，也改不动它
                suffix = { Text(extension) },
                supportingText = error?.let { { Text(it.message) } },
                modifier = Modifier.padding(top = 8.dp),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.trim()) },
                enabled = error == null,
            ) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
