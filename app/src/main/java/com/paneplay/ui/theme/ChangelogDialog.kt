package com.paneplay.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.paneplay.update.ReleaseNote
import com.paneplay.update.ReleaseNotesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 「关于 → 更新日志」。
 *
 * 形态沿用关于页现状（「开源许可」也是弹窗），做成一个整屏对话页：顶部返回 + 标题，
 * 正文按**版本分卡片**：每段 `## ` 一张卡（版本号 + 「最新」标记 + 条目），比整段 Markdown 好读。
 *
 * 内容来源是**打包时**从仓库根 `CHANGELOG.md` 同步进 assets 的那份
 * （见 `app/build.gradle.kts` 的 `syncChangelogAsset`），所以发出去的包和仓库里的日志一致。
 */
@Composable
internal fun ChangelogDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    // 数据源优先 GitHub Releases（版本号 + 构建时间 + 说明都准确）；网络失败回退 APK 内置 CHANGELOG。
    var sections by remember { mutableStateOf<List<ChangelogSection>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        val remote = runCatching {
            withContext(Dispatchers.IO) { ReleaseNotesApi.fetch(ChangelogVisibleSections) }
        }.getOrNull()
        sections = if (!remote.isNullOrEmpty()) {
            remote.map { it.toSection() }
        } else {
            runCatching {
                context.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() }
            }.getOrNull()?.let { parseChangelogSections(it, ChangelogVisibleSections) }.orEmpty()
        }
        loading = false
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // 居中真弹窗（用户 2026-12-11 拍板 B 案）：26dp 圆角、背后由 Dialog 自动压遮罩、
        // 宽度上限 360dp、高度最多约屏高 76%，内容超出在内部滚动。与「开源许可 / 色板」同形态。
        Box(
            Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().widthIn(max = 360.dp),
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 3.dp,
            ) {
                Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "更新日志",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = "关闭",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    if (sections.isEmpty()) {
                        Text(
                            "暂无更新日志",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp),
                        )
                    } else {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 520.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            sections.forEachIndexed { index, section ->
                                ChangelogSectionCard(section = section, isLatest = index == 0)
                            }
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
}

/** 把一条 GitHub 发布记录折成「版本段」：标题取 r 编号 + 构建日期（tag 形如 ci-20261211-0421-app-...-r153）。 */
internal fun ReleaseNote.toSection(): ChangelogSection {
    val rev = Regex("-r(\\d+)$").find(tagName)?.groupValues?.get(1)
    val date = Regex("(\\d{4})(\\d{2})(\\d{2})-(\\d{2})(\\d{2})").find(tagName)?.let {
        "${it.groupValues[2]}-${it.groupValues[3]} ${it.groupValues[4]}:${it.groupValues[5]}"
    }
    val title = listOfNotNull(rev?.let { "r$it" }, date).joinToString(" · ")
    return ChangelogSection(title.ifBlank { tagName }, body.lines())
}

/** 一个版本段：`## ` 标题 + 其下的正文行。 */
internal data class ChangelogSection(
    val title: String,
    val body: List<String>
)

/** 默认显示最近几个版本段（用户 2026-12-10 拍板 5）。 */
private const val ChangelogVisibleSections = 5

private const val ChangelogGithubUrl = "https://github.com/wx233Github/paneplay/blob/main/CHANGELOG.md"

/**
 * 把 `CHANGELOG.md` 切成最多 [limit] 个版本段（按 `## ` 分组，含「未发布」）。
 * `# 更新日志` 这类一级标题与首个 `## ` 之前的内容不属于任何版本，直接丢弃。
 */
internal fun parseChangelogSections(source: String, limit: Int = ChangelogVisibleSections): List<ChangelogSection> {
    val sections = mutableListOf<ChangelogSection>()
    var title: String? = null
    var body = mutableListOf<String>()

    fun flush() {
        title?.let { sections += ChangelogSection(it, body.toList()) }
        body = mutableListOf()
    }
    source.lines().forEach { line ->
        if (line.startsWith("## ")) {
            flush()
            title = line.removePrefix("## ").trim()
        } else if (title != null) {
            body += line
        }
    }
    flush()
    // 没有任何 `## ` 的极端情况：整份当一个无标题段，至少内容不丢。
    if (sections.isEmpty()) {
        val all = source.lines().filter { it.isNotBlank() }
        if (all.isNotEmpty()) sections += ChangelogSection("", all)
    }
    return sections.take(limit).map { s -> s.copy(body = s.body.dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }) }
}

@Composable
private fun ChangelogSectionCard(section: ChangelogSection, isLatest: Boolean) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    section.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (isLatest) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            "最新",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
            section.body.forEach { line ->
                val trimmed = line.trim()
                when {
                    trimmed.isEmpty() -> Unit
                    trimmed.startsWith("### ") || trimmed.startsWith("## ") -> Text(
                        trimmed.removePrefix("### ").removePrefix("## "),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    trimmed.startsWith("- ") || trimmed.startsWith("* ") -> Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            Modifier
                                .padding(top = 7.dp)
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant),
                        )
                        Text(
                            inlineLightMarkdown(trimmed.removePrefix("- ").removePrefix("* ")),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    else -> Text(
                        inlineLightMarkdown(trimmed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
