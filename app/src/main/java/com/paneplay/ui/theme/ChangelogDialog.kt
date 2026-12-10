package com.paneplay.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * 「关于 → 更新日志」。
 *
 * 形态沿用关于页现状（「开源许可」也是弹窗），做成一个整屏对话页：顶部返回 + 标题，
 * 正文用仓库已有的轻量 Markdown 渲染（[LightMarkdown]，不引第三方库）。
 *
 * 内容来源是**打包时**从仓库根 `CHANGELOG.md` 同步进 assets 的那份
 *（见 `app/build.gradle.kts` 的 `syncChangelogAsset`），所以发出去的包和仓库里的日志一致。
 */
@Composable
internal fun ChangelogDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    // 只显示最近 [ChangelogVisibleSections] 段（按 `## ` 分组），全量去 GitHub 看。
    val text = remember {
        val raw = runCatching {
            context.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() }
        }.getOrNull()
        raw?.let(::recentChangelogSections)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        "更新日志",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 9999.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 8.dp),
                ) {
                    if (text.isNullOrBlank()) {
                        Text(
                            "暂无更新日志",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        LightMarkdown(text)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = { uriHandler.openUri(ChangelogGithubUrl) }) {
                        Text("在 GitHub 看全部")
                        Icon(
                            Icons.Outlined.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 默认显示最近几个版本段（用户 2026-12-10 拍板 5）。 */
private const val ChangelogVisibleSections = 5

private const val ChangelogGithubUrl = "https://github.com/wx233Github/paneplay/blob/main/CHANGELOG.md"

/**
 * 取 `CHANGELOG.md` 里最近 [ChangelogVisibleSections] 个 `## ` 段（含「未发布」）。
 * 只做分段，不做 Markdown 解析——解析交给 [LightMarkdown]。
 */
internal fun recentChangelogSections(source: String, limit: Int = ChangelogVisibleSections): String {
    val lines = source.lines()
    val headers = lines.withIndex().filter { it.value.startsWith("## ") }
    if (headers.isEmpty()) return source.trim()
    val picked = headers.take(limit)
    val end = if (picked.size > limit - 1 && headers.size > limit) {
        headers[limit].index
    } else {
        lines.size
    }
    return lines.subList(picked.first().index, end).joinToString("\n").trim()
}
