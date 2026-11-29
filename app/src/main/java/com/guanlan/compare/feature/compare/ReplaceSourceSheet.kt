package com.guanlan.compare.feature.compare

import android.net.Uri
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
import com.guanlan.compare.ui.components.ClearPanelSearchButton
import com.guanlan.compare.ui.components.PanelSearchScroll
import com.guanlan.compare.ui.components.collapseWithSearchFraction
import androidx.compose.runtime.withFrameNanos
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
 * 交互（方案 C，用户 2026-11-22 选定）：**点一行只是选中（高亮）**，底部常驻动作条再执行
 * 「＋ 添加到空槽 / 替换到第 N 路」；行尾不再挂「＋」占列表文字宽度。
 *
 * 性能与滚动：列表用 **LazyColumn**（虚拟化，几百条也只组合可见行），故外壳 `scrollable = false`
 * 让内容自己滚；搜索框是列表第一项、随列表上滑滚出顶部（「收拢到顶栏」），筛选/排序行 `stickyHeader`
 * 常驻。之前每一行都同步组合、一次进面板把所有缩略图都排队加载，导致打开与切筛选/排序都卡。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ReplaceSourceSheet(
    videos: List<LibraryVideo>,
    includeHidden: Boolean,
    currentUri: Uri?,
    tier: ReplaceSourceTier,
    /** 本对比里**其他路**已占用的 URI → 1 起的路号（标「已用于第 N 路」并压暗）。 */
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

    val visible = remember(videos, includeHidden, query, sort, reversed, filter, medium, favoriteKeys) {
        videos
            .asSequence()
            .filter { (includeHidden || !it.fromHiddenDir) && matchesReplaceQuery(it, query) }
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

    val listState = rememberLazyListState()

    val searchHeight = with(LocalDensity.current) { 56.dp.toPx() }
    val searchScope = rememberCoroutineScope()
    val searchScrollConnection = remember(searchHeight) { PanelSearchScroll(true, searchHeight, searchScope) }
    val searchExpandedFraction = searchScrollConnection.fraction
    val searchFocusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var searchOpenTick by remember { mutableStateOf(0) }
    LaunchedEffect(searchExpandedFraction == 0f) {
        if (searchExpandedFraction == 0f) {
            focusManager.clearFocus()
            keyboard?.hide()
        }
    }
    LaunchedEffect(searchOpenTick) {
        if (searchOpenTick == 0) return@LaunchedEffect
        searchScrollConnection.setOpen(true)
        withFrameNanos { }
        if (searchScrollConnection.fraction == 1f && searchFocusRequester.requestFocus()) keyboard?.show()
    }

    // 方案 C：动作条**只在选中某行时浮出**（用户 2026-11-22：不要常驻），取消选中即收起。
    val selectedNow = selected
    val footerAction: (@Composable () -> Unit)? = if (selectedNow == null) null else {
        {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (onAddToEmptySlot != null) {
                    FilledTonalButton(
                        onClick = { onAddToEmptySlot(selectedNow) },
                        modifier = Modifier.weight(1f),
                    ) { Text("＋ 添加到空槽") }
                }
                Button(
                    onClick = { onPick(selectedNow) },
                    modifier = Modifier.weight(1f),
                ) { Text(slotNumber?.let { "替换到第 $it 路" } ?: "替换到此路") }
            }
        }
    }

    BottomPanel(
        title = "更换视频",
        onDismiss = onDismiss,
        titleAlignStart = true,
        titleVerticalPadding = 0.dp,
        maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.72f,
        scrollable = false,
        // 方案 A（用户 2026-11-23）：改用同窗口浮层，修复 Dialog 窗口里搜索框弹不出输入法。
        sameWindow = true,
        titleAction = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // FolkPatch 式：搜索框收拢后，标题栏留一个放大镜按钮把它展开。
                if (searchExpandedFraction < 0.5f) {
                    IconButton(onClick = {
                        if (com.guanlan.compare.BuildConfig.DEBUG) com.guanlan.compare.diagnostics.RuntimeLog.log("search:tap panel=replace fracBefore=$searchExpandedFraction")
                        searchOpenTick++
                    }) {
                        Icon(Icons.Default.Search, contentDescription = "展开搜索")
                    }
                }
                IconButton(onClick = onOpenFileManager) {
                    Icon(Icons.Default.FolderOpen, contentDescription = "从文件管理器选择")
                }
            }
        },
        header = {
                Column(
                    Modifier.fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 16.dp)
                        .padding(
                            top = 0.dp,
                            bottom = 6.dp * searchExpandedFraction,
                        ),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .collapseWithSearchFraction(searchExpandedFraction)
                            .height(56.dp),
                    ) {
                        TextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            placeholder = { Text("搜索视频名称…", style = MaterialTheme.typography.bodySmall) },
                            leadingIcon = { Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                            trailingIcon = { ClearPanelSearchButton(query) { query = "" } },
                            textStyle = MaterialTheme.typography.bodyMedium,
                            shape = RoundedCornerShape(22.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier
                                .fillMaxSize()
                                .focusRequester(searchFocusRequester),
                        )
                    }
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
                        Box(Modifier.widthIn(min = 108.dp)) {
                            FilterChip(
                                selected = false,
                                onClick = { sortMenuOpen = true },
                                label = {
                                    Text(
                                        "${sort.label} ${directionLabel(sort, reversed)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.Sort, null) },
                                trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
                            )
                            AppDropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                                ReplaceSort.entries.forEach { s ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (s == sort && !reversed) "${s.label}（升序 ${directionLabel(s, false)}）"
                                                else if (s == sort && reversed) "${s.label}（降序 ${directionLabel(s, true)}）"
                                                else s.label,
                                            )
                                        },
                                        onClick = {
                                            if (s == sort) reversed = !reversed else { sort = s; reversed = false }
                                            sortMenuOpen = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
        },
        footer = footerAction,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).nestedScroll(searchScrollConnection),
            contentPadding = PaddingValues(bottom = 20.dp),
        ) {
            // 搜索 + 筛选 + 排序：整体粘性表头，贴着标题栏常驻；搜索框随列表上滑**收拢变矮**
            // （48→34dp，不再整块消失——用户 2026-11-22 报「收拢还是消失了」），滚回顶部再展开。


            if (videos.isEmpty()) {
                item(key = "empty") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            "视频库为空。可点上面的「从文件管理器选择」直接挑一个视频。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (medium) {
                            TextButton(onClick = onRefreshLibrary) { Text("刷新媒体库") }
                        }
                    }
                }
            } else {
                item(key = "listtitle") {
                    Text(
                        "从视频库选择",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 2.dp),
                    )
                }
                if (visible.isEmpty()) {
                    item(key = "nomatch") {
                        Text(
                            "没有匹配的视频。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        )
                    }
                } else {
                    items(visible, key = { it.uri.toString() }) { video ->
                        ReplaceVideoRow(
                            video = video,
                            currentUri = currentUri,
                            occupied = occupied,
                            medium = medium,
                            selected = selected?.uri == video.uri,
                            onLongPress = if (advanced) ({ v: LibraryVideo -> preview = v }) else null,
                            onSelect = { v -> selected = if (selected?.uri == v.uri) null else v },
                            modifier = Modifier.padding(horizontal = 12.dp),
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
    modifier: Modifier = Modifier,
) {
    val isCurrent = currentUri != null && video.uri == currentUri
    val occupiedSlot = occupied[video.uri]
    val selectable = !isCurrent && occupiedSlot == null
    val rowModifier = modifier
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
            // 副标题合并为一行：文件夹 · 体积 · 分辨率 · 帧率。此前 medium 档把分辨率/帧率另起一行，
            // 用户 2026-11-24 反馈「能一行显示的却强制两行」，故合并。
            val subtitle = buildList {
                folderLabel(video.folderPath)?.let { add(it) }
                // 时长已画在缩略图右下角的时间角标上，副标题不再重复一遍（用户 2026-11-22 报「角标有时间、标题也有」）。
                DisplayFormat.size(video.sizeBytes)?.let { add(it) }
                resolutionLabel(video)?.let { add(it) }
                video.frameRate?.let { add("${it.toInt()}fps") }
            }.joinToString(" · ")
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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

/** 方向文案：名称显示 A→Z / Z→A，其余显示 ↓/↑（默认降序）。 */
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
/** FolkPatch `collapseWithTopAppBar` 的同款：按展开比例裁剪高度，并从底部对齐（收拢时向上消失）。 */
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
