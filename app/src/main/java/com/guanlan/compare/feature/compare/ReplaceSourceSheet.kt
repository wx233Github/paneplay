package com.guanlan.compare.feature.compare

import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.guanlan.compare.feature.home.LibraryVideoThumbnail
import com.guanlan.compare.media.library.LibraryVideo
import com.guanlan.compare.session.favoriteKeyOf
import com.guanlan.compare.settings.ReplaceSourceTier
import com.guanlan.compare.ui.AppDropdownMenu
import com.guanlan.compare.ui.format.DisplayFormat
import com.guanlan.compare.ui.glass.BottomPanel

/**
 * 「更换某一路视频」的小型视频库选择面板。
 *
 * 功能按 [ReplaceSourceTier] 逐级叠加（档位在设置「媒体库 → 更换视频面板」里选，默认最基础档）：
 * - 基础：文件名清洗 + 所属文件夹、搜索 + 排序、标出本对比里已占用的其他路；
 * - 中等：再加 分辨率/帧率、快捷筛选（全部/收藏）、空库「刷新媒体库」；
 * - 更进一步：再加 长按预览首帧、底部动作条「添加到空槽」。
 *
 * 交互：**点一行只是选中（高亮）**，底部浮出「＋ 添加到空槽 / 替换到第 N 路」两个按钮再执行；
 * 不再在每行行尾挂「＋」——那会挤掉列表文字宽度（用户 2026-11-22 要求，方案 C）。
 *
 * 顶部只占两段（标题栏图标 + 搜索行），筛选与排序并成一行，把空间让给视频列表。
 *
 * 复用 [BottomPanel]（本仓统一的浮起面板外壳），面板内容由外壳内部滚动，故这里直接用
 * `forEach` 铺列表，不再嵌 `LazyColumn`（嵌套可滚动容器会和外壳的 `verticalScroll` 打架）。
 */
@Composable
internal fun ReplaceSourceSheet(
    videos: List<LibraryVideo>,
    currentUri: Uri?,
    tier: ReplaceSourceTier,
    /** 本对比里**其他路**已占用的 URI → 1 起的路号（用于标「已用于第 N 路」并压暗）。 */
    occupied: Map<Uri, Int>,
    onDismiss: () -> Unit,
    onPick: (LibraryVideo) -> Unit,
    onOpenFileManager: () -> Unit,
    /** 处于收藏的键集合（`favoriteKeyOf` 口径），供「收藏」筛选。 */
    favoriteKeys: Set<String> = emptySet(),
    /** 当前要替换的路号（1 起），用于底部按钮「替换到第 N 路」文案。 */
    slotNumber: Int? = null,
    onRefreshLibrary: () -> Unit = {},
    /** 更进一步档：把选中视频加到第一个空槽；null = 当前没有空槽（底部不出「＋」按钮）。 */
    onAddToEmptySlot: ((LibraryVideo) -> Unit)? = null,
) {
    val medium = tier == ReplaceSourceTier.MEDIUM || tier == ReplaceSourceTier.ADVANCED
    val advanced = tier == ReplaceSourceTier.ADVANCED

    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(ReplaceSort.DATE) }
    var reversed by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(ReplaceFilter.ALL) }
    var preview by remember { mutableStateOf<LibraryVideo?>(null) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<LibraryVideo?>(null) }

    // 基础档就有的搜索 + 排序；中等档再加「全部 / 收藏」筛选。
    val visible = remember(videos, query, sort, reversed, filter, medium, favoriteKeys) {
        videos
            .asSequence()
            .filter { matchesReplaceQuery(it, query) }
            .let { seq ->
                when {
                    medium && filter == ReplaceFilter.FAVORITE ->
                        seq.filter { favoriteKeyOf(it) in favoriteKeys }
                    else -> seq
                }
            }
            .sortedWith(replaceComparator(sort, reversed))
            .toList()
    }

    BottomPanel(
        title = "更换视频",
        onDismiss = onDismiss,
        maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.72f,
        titleAction = {
            IconButton(onClick = onOpenFileManager) {
                Icon(Icons.Default.FolderOpen, contentDescription = "从文件管理器选择")
            }
        },
        // 方案 C：选中某行后，底部常驻动作条（不随列表滚动）。
        footer = {
            selected?.let { sel ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (onAddToEmptySlot != null) {
                        FilledTonalButton(
                            onClick = { onAddToEmptySlot(sel) },
                            modifier = Modifier.weight(1f),
                        ) { Text("＋ 添加到空槽") }
                    }
                    Button(
                        onClick = { onPick(sel) },
                        modifier = Modifier.weight(1f),
                    ) { Text(slotNumber?.let { "替换到第 $it 路" } ?: "替换到此路") }
                }
            }
        },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // ① 搜索（基础档起）；文件管理器入口已收进标题栏右侧图标
            TextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("搜索视频名称…", style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                textStyle = MaterialTheme.typography.bodyMedium,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            // ② 一行搞定：左边筛选（中等档起，横向可滚动），右边排序下拉 + 方向切换（基础档起）。
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (medium) {
                    Row(
                        Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ReplaceFilter.entries.forEach { f ->
                            FilterChip(
                                selected = filter == f,
                                onClick = { filter = f },
                                label = { Text(f.label, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Box(Modifier.widthIn(min = 112.dp)) {
                    FilterChip(
                        selected = false,
                        onClick = { sortMenuOpen = true },
                        label = { Text(sort.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false) },
                        leadingIcon = { Icon(Icons.Default.Sort, null) },
                        trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
                    )
                    AppDropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                        ReplaceSort.entries.forEach { s ->
                            DropdownMenuItem(
                                text = { Text(s.label) },
                                onClick = { sort = s; sortMenuOpen = false },
                            )
                        }
                    }
                }
                FilterChip(
                    selected = reversed,
                    onClick = { reversed = !reversed },
                    label = {
                        Text(
                            directionLabel(sort, reversed),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                    modifier = Modifier.widthIn(min = 60.dp),
                )
            }

            if (videos.isEmpty()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 12.dp)) {
                    Text(
                        "视频库为空。可点上面的「从文件管理器选择」直接挑一个视频。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (medium) {
                        TextButton(onClick = onRefreshLibrary) { Text("刷新媒体库") }
                    }
                }
            } else {
                Text(
                    "从视频库选择",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
                )
                if (visible.isEmpty()) {
                    Text(
                        "没有匹配的视频。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                    )
                } else {
                    visible.forEach { video ->
                        ReplaceVideoRow(
                            video = video,
                            currentUri = currentUri,
                            occupied = occupied,
                            medium = medium,
                            selected = selected?.uri == video.uri,
                            onLongPress = if (advanced) ({ v: LibraryVideo -> preview = v }) else null,
                            onSelect = { selected = it },
                        )
                    }
                }
            }
        }
    }

    // 长按预览首帧（更进一步档）
    preview?.let { pv ->
        AlertDialog(
            onDismissRequest = { preview = null },
            confirmButton = { TextButton(onClick = { preview = null }) { Text("关闭") } },
            title = { Text(cleanDisplayName(pv.displayName), maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LibraryVideoThumbnail(video = pv, size = 300.dp to 170.dp)
                    Text(
                        listOfNotNull(
                            DisplayFormat.duration(pv.durationMs),
                            DisplayFormat.size(pv.sizeBytes),
                            resolutionLabel(pv),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
        )
    }
}

/** 面板里的一行：缩略图 + 清洗后名称 + 两行副标题；已占用/当前/选中/长按预览都在这里统一处理。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReplaceVideoRow(
    video: LibraryVideo,
    currentUri: Uri?,
    occupied: Map<Uri, Int>,
    medium: Boolean,
    selected: Boolean,
    onLongPress: ((LibraryVideo) -> Unit)?,
    onSelect: (LibraryVideo) -> Unit,
) {
    val isCurrent = currentUri != null && video.uri == currentUri
    val occupiedSlot = occupied[video.uri]
    val selectable = !isCurrent && occupiedSlot == null
    val rowModifier = Modifier
        .fillMaxWidth()
        .then(
            if (onLongPress != null) {
                Modifier.combinedClickable(
                    onClick = { if (selectable) onSelect(video) },
                    onLongClick = { onLongPress(video) },
                )
            } else {
                Modifier.combinedClickable(
                    onClick = { if (selectable) onSelect(video) },
                    onLongClick = {},
                )
            }
        )
        .background(
            if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else Color.Transparent,
            RoundedCornerShape(12.dp),
        )
        .padding(horizontal = 4.dp, vertical = 8.dp)
    Row(
        rowModifier.alpha(if (occupiedSlot != null) 0.55f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LibraryVideoThumbnail(video = video, size = 72.dp to 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                cleanDisplayName(video.displayName),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            // 两行副标题：第一行 文件夹·时长·体积；第二行（中等档）分辨率·帧率，避免被省略号截掉。
            val line1 = buildList {
                folderLabel(video.folderPath)?.let { add(it) }
                DisplayFormat.duration(video.durationMs)?.let { add(it) }
                DisplayFormat.size(video.sizeBytes)?.let { add(it) }
            }.joinToString(" · ")
            if (line1.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    line1,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (medium) {
                val line2 = buildList {
                    resolutionLabel(video)?.let { add(it) }
                    video.frameRate?.let { add("${it.toInt()}fps") }
                }.joinToString(" · ")
                if (line2.isNotEmpty()) {
                    Spacer(Modifier.height(1.dp))
                    Text(
                        line2,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        when {
            isCurrent -> {
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Default.Check, contentDescription = "当前视频", tint = MaterialTheme.colorScheme.primary)
            }
            occupiedSlot != null -> {
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                ) {
                    Text(
                        "已用于第 $occupiedSlot 路",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            selected -> {
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Default.Check, contentDescription = "已选中", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

private enum class ReplaceSort(val label: String) {
    DATE("日期"), NAME("名称"), DURATION("时长"), SIZE("体积");
}

/** 排序比较器：默认口径 DATE/DURATION/SIZE 降序、NAME 升序；[reversed] 整体反向。 */
private fun replaceComparator(sort: ReplaceSort, reversed: Boolean): Comparator<LibraryVideo> {
    val base: Comparator<LibraryVideo> = when (sort) {
        ReplaceSort.DATE -> compareByDescending<LibraryVideo> { it.dateModifiedMs }
        ReplaceSort.NAME -> compareBy<LibraryVideo> { cleanDisplayName(it.displayName) }
        ReplaceSort.DURATION -> compareByDescending<LibraryVideo> { it.durationMs }
        ReplaceSort.SIZE -> compareByDescending<LibraryVideo> { it.sizeBytes }
    }
    return if (reversed) base.reversed() else base
}

/** 方向按钮文案：名称显示 A→Z / Z→A，其余显示 ↓/↑（默认降序）。 */
private fun directionLabel(sort: ReplaceSort, reversed: Boolean): String = when (sort) {
    ReplaceSort.NAME -> if (reversed) "Z→A" else "A→Z"
    else -> if (reversed) "↑" else "↓"
}

private enum class ReplaceFilter(val label: String) {
    ALL("全部"), FAVORITE("收藏"),
}

/** 搜索匹配：按原始文件名或清洗后名称做不区分大小写的包含匹配。 */
private fun matchesReplaceQuery(video: LibraryVideo, query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    return video.displayName.contains(q, ignoreCase = true) ||
        cleanDisplayName(video.displayName).contains(q, ignoreCase = true)
}

/**
 * 文件名清洗：去掉扩展名，再把 `Record_2026-11-17-15-34-07_xxx` 一类录屏名收成「录屏 11-17 15:34」，
 * 其余仅去掉开头的 `Record_`，让列表一眼能分辨（用户 2026-11-22 反馈多条撞脸）。
 */
internal fun cleanDisplayName(raw: String): String {
    val noExt = raw.substringBeforeLast('.', raw)
    val record = Regex("^Record_(\\d{4})-(\\d{2})-(\\d{2})-(\\d{2})-(\\d{2})-\\d{2}.*$")
    record.find(noExt)?.let { m ->
        val (_, mo, d, h, mi) = m.destructured
        return "录屏 $mo-$d $h:$mi"
    }
    return noExt.removePrefix("Record_").ifBlank { noExt }
}

/** 所属文件夹：取路径最后一段；空串（存储根）返回 null 不显示。 */
internal fun folderLabel(folderPath: String): String? {
    val trimmed = folderPath.trim('/')
    if (trimmed.isEmpty()) return null
    return trimmed.substringAfterLast('/').ifBlank { null }
}

private fun resolutionLabel(video: LibraryVideo): String? =
    if (video.width > 0 && video.height > 0) "${video.width}×${video.height}" else null
