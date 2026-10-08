package com.guanlan.compare.feature.home

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.activity.compose.PredictiveBackHandler
import com.guanlan.compare.navigation.PredictiveBackMotion
import com.guanlan.compare.ui.gesture.blockPointerFallThrough
import com.guanlan.compare.ui.theme.DrillScrimMaxAlpha
import com.guanlan.compare.ui.theme.rememberReducedMotion
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.guanlan.compare.media.library.LibraryVideo
import com.guanlan.compare.session.FavoriteItem
import com.guanlan.compare.session.FavoriteKind
import com.guanlan.compare.session.FavoriteLibrary
import com.guanlan.compare.session.favoriteKeyOf
import com.guanlan.compare.ui.format.DisplayFormat
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job

/** 收藏页的全部回调。**不可给默认值**：漏传必须编译失败。 */
data class FavoriteCallbacks(
    /** 在当前打开的收藏夹里新建一个夹子。 */
    val onAddFolder: (title: String, parentId: Long?) -> Unit,
    /** 把一个收藏项移到某个夹子下（null = 根级）。 */
    val onMove: (ids: Set<Long>, parentId: Long?) -> Unit,
    /** 删除一个收藏项及其全部子孙。 */
    val onDelete: (ids: Set<Long>) -> Unit,
    /** 打开收藏里的一个视频（走单视频播放页）。 */
    val onOpenVideo: (LibraryVideo) -> Unit,
)

/**
 * 收藏页：收藏夹树 + 收藏的视频，两者**同一个列表**（与参考实现一致：`FavoriteLeading` 按类型换图标）。
 *
 * ## 为什么这里不存 URI / 体积 / 日期
 * 收藏只存**目标身份**（视频是绝对路径）。列表渲染时用 [favoriteKeyOf] 把身份换算成库里现成的行，
 * 于是 URI、体积、日期全都是**当时的**真值 —— 参考实现那套
 * `updateLocalVideoTarget(oldUri, newUri, …)` 事后补救在这里没有存在必要。
 *
 * 找不到对应行 = 文件被删或移走 → **标记失联、不删除收藏**（用户的收藏不该因为一次重扫消失）。
 *
 * ponytail: 不做收藏内搜索（参考实现有）。收藏是几百量级、有收藏夹分组，等真的找不到东西再加。
 */
@Composable
internal fun FavoritesTab(
    items: List<FavoriteItem>,
    videos: List<LibraryVideo>,
    callbacks: FavoriteCallbacks,
    bottomInset: Dp,
    /** 与库页同一口径：开了返回预测就走手势进度，关了才注册普通 BackHandler（两条通路互斥）。 */
    predictiveBackEnabled: Boolean,
) {
    val byKey = remember(videos) { videos.associateBy { favoriteKeyOf(it) } }
    var openedFolderId by rememberSaveable { mutableStateOf<Long?>(null) }

    // ── 下钻的过渡与返回（与库页文件夹下钻同一形状）⑩-5 ────────────────────────────
    // 进度 0 = 根级、1 = 夹内就位。两层**同时在场**，退场那一发里被清掉的那层不能立刻消失。
    val drillProgress = remember { mutableFloatStateOf(0f) }
    val drillJob = remember { mutableStateOf<Job?>(null) }
    val reducedMotion = rememberReducedMotion()
    val drillScope = rememberCoroutineScope()
    val canExitFolder = openedFolderId != null

    /** 把进度补间到 target；**落地复核出发地** —— 补间期间用户可能已经点了别的夹。 */
    suspend fun animateDrill(target: Float) {
        val departure = openedFolderId
        drillJob.value?.cancel()
        if (reducedMotion) {
            drillProgress.floatValue = target
        } else {
            val job = drillScope.launch {
                animate(
                    initialValue = drillProgress.floatValue,
                    targetValue = target,
                    animationSpec = tween(320),
                ) { value, _ -> drillProgress.floatValue = value }
            }
            drillJob.value = job
            job.join()
        }
        if (target == 0f && openedFolderId == departure) openedFolderId = null
    }

    val enterFolder: (Long) -> Unit = { id ->
        openedFolderId = id
        drillProgress.floatValue = 0f
        drillScope.launch { animateDrill(1f) }
    }
    val exitFolder: () -> Unit = { drillScope.launch { animateDrill(0f) } }

    // 当前夹被删掉时退回根级：不兜这一下会停在一条不存在的夹里、看着空列表以为是空的
    LaunchedEffect(items) {
        if (openedFolderId != null && items.none { it.id == openedFolderId && it.kind == FavoriteKind.FOLDER }) {
            openedFolderId = null
            drillProgress.floatValue = 0f
        }
    }

    // 进了收藏夹再按返回 = 回上一级，不是退出 App（与库页同一判据）。两条通路互斥。
    PredictiveBackHandler(enabled = canExitFolder && predictiveBackEnabled) { events ->
        val departure = openedFolderId
        val fromExit = PredictiveBackMotion.interruptStart(
            1f - drillProgress.floatValue,
            0f,
        )
        drillProgress.floatValue = 1f - fromExit
        try {
            events.collect { info ->
                drillProgress.floatValue =
                    1f - PredictiveBackMotion.applyGestureProgress(fromExit, info.progress)
            }
            animateDrill(0f)
        } catch (e: kotlinx.coroutines.CancellationException) {
            if (openedFolderId == departure) animateDrill(1f)
        }
    }
    BackHandler(enabled = canExitFolder && !predictiveBackEnabled) { exitFolder() }

    var newFolderDialog by remember { mutableStateOf(false) }
    var moveTarget by remember { mutableStateOf<FavoriteItem?>(null) }
    var deleteTarget by remember { mutableStateOf<FavoriteItem?>(null) }

    val childCounts = remember(items) { items.groupingBy { it.parentId }.eachCount() }
    val level: @Composable (Long?) -> Unit = { levelId ->
        FavoriteLevel(
            items = items,
            levelId = levelId,
            byKey = byKey,
            childCounts = childCounts,
            bottomInset = bottomInset,
            callbacks = callbacks,
            onOpenFolder = enterFolder,
            // 面包屑跳级：跳回根级要有动画（走 exitFolder），跳中间层直接落位
            onJump = { target -> if (target == null) exitFolder() else openedFolderId = target },
            onNewFolder = { newFolderDialog = true },
            onMove = { moveTarget = it },
            onDelete = { deleteTarget = it },
        )
    }

    LibraryContentFrame {
        Box(Modifier.fillMaxSize()) {
            // 根级在底：随进度左移一个视差比例（只挪一小段，不是整屏移出）
            // 与视频文件夹同一套推入式：**旧层不动**，只按进度压一层暗化（见 VideoLibraryTab 的说明）
            Box(Modifier.fillMaxSize()) {
                level(null)
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Color.Black.copy(alpha = DrillScrimMaxAlpha * drillProgress.floatValue),
                        ),
                )
            }
            openedFolderId?.let { opened ->
                Box(
                    Modifier
                        .fillMaxSize()
                        // 与视频文件夹同一处收口：上层吃掉自己没被用到的指针事件，
                        // 否则空白处的点击会穿到下层收藏夹行上（同上，真机图一→图二）。
                        .blockPointerFallThrough()
                        // 不透明底：两层同时在场时，没底就会看到下层文字透过来（35 的教训）
                        .background(MaterialTheme.colorScheme.background)
                        .graphicsLayer { translationX = (1f - drillProgress.floatValue) * size.width },
                ) {
                    level(opened)
                }
            }
        }
    }

    if (newFolderDialog) {
        NewFolderDialog(
            confirm = { title ->
                callbacks.onAddFolder(title, openedFolderId)
                newFolderDialog = false
            },
            dismiss = { newFolderDialog = false },
        )
    }

    moveTarget?.let { moving ->
        MoveDialog(
            items = items,
            moving = moving,
            confirm = { parentId ->
                callbacks.onMove(setOf(moving.id), parentId)
                moveTarget = null
            },
            dismiss = { moveTarget = null },
        )
    }

    deleteTarget?.let { doomed ->
        DeleteDialog(
            item = doomed,
            descendantCount = FavoriteLibrary.descendantIds(items, setOf(doomed.id)).size,
            confirm = {
                callbacks.onDelete(setOf(doomed.id))
                deleteTarget = null
            },
            dismiss = { deleteTarget = null },
        )
    }
}

/** 面包屑：`全部收藏 / 动画 / 2024`。点任一段跳到那一层。 */
@Composable
private fun FavoriteBreadcrumb(
    items: List<FavoriteItem>,
    openedFolderId: Long?,
    onJump: (Long?) -> Unit,
) {
    val chain = remember(items, openedFolderId) {
        openedFolderId?.let { FavoriteLibrary.ancestors(items, it) + items.first { item -> item.id == it } }.orEmpty()
    }
    // 根级**不画**面包屑：那一行只会显示「全部收藏」，等于一条没有信息的副标题（用户要求去掉）。
    // 进到收藏夹里才画 —— 那时它是导航（能点回上层），而不是装饰。
    if (chain.isEmpty()) return
    // 与库页同一形态（用户要求）：**整行可点 = 返回上一级**，行里只留「← 当前文件夹名」。
    // 逐段可点的面包屑撤掉 —— 一行里多个可点区既难按、又容易点错层级。
    val current = chain.lastOrNull()
    val parentId = current?.parentId
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onJump(parentId) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "返回上一级",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp),
        )
        Text(
            current?.title.orEmpty(),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 文件夹行左侧：与视频缩略图**同尺寸**的底片 + 放大后的图标。
 *
 * 只摆一枚 24dp 图标时，它比旁边的视频缩略图小一圈，一行行看下来会觉得"文件夹那格是空的"
 * （用户真机反馈）。给它铺一块与缩略图等大的浅底片，图标再放大到 28dp。
 */
@Composable
private fun FolderBadge() {
    val (width, height) = rememberThumbnailSize()
    Box(
        Modifier
            .size(width, height)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Default.Folder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
private fun BreadcrumbSegment(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 2.dp),
    )
}

@Composable
private fun NewFolderRow(onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clickable(onClick = onClick),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Default.CreateNewFolder, null, tint = MaterialTheme.colorScheme.primary)
            Text("新建收藏夹", style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun FavoriteRow(
    item: FavoriteItem,
    video: LibraryVideo?,
    childCount: Int,
    onClick: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isFolder = item.kind == FavoriteKind.FOLDER
    // 视频找不到对应行 = 失联：行**留在原位**（不消失、不错位），只是不可点并说明原因
    val lost = !isFolder && video == null
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !lost, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when {
            isFolder -> FolderBadge()
            video != null -> LibraryVideoThumbnail(video = video, size = rememberThumbnailSize())
            else -> Icon(Icons.Default.Star, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = when {
                isFolder -> "$childCount 项"
                video != null -> DisplayFormat.subtitle(video.sizeBytes, video.dateModifiedMs)
                else -> "找不到该文件"
            }
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (lost) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(Icons.Default.MoreVert, "更多", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text("移动到…") },
                    onClick = {
                        menuExpanded = false
                        onMove()
                    },
                )
                DropdownMenuItem(
                    text = { Text(if (isFolder) "删除收藏夹" else "取消收藏") },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    },
                )
            }
        }
    }
}


@Composable
private fun NewFolderDialog(confirm: (String) -> Unit, dismiss: () -> Unit) {
    var title by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("新建收藏夹") },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                singleLine = true,
                label = { Text("名称") },
            )
        },
        confirmButton = {
            TextButton(onClick = { confirm(title.trim()) }, enabled = title.isNotBlank()) { Text("新建") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("取消") } },
    )
}

/** 可选目标 = 除自己与自己的子孙之外的全部收藏夹（与 [FavoriteLibrary.move] 的拒绝规则同源）。 */
@Composable
private fun MoveDialog(
    items: List<FavoriteItem>,
    moving: FavoriteItem,
    confirm: (Long?) -> Unit,
    dismiss: () -> Unit,
) {
    val candidates = remember(items, moving) {
        val blocked = FavoriteLibrary.descendantIds(items, setOf(moving.id)) + moving.id
        items.filter { it.kind == FavoriteKind.FOLDER && it.id !in blocked }
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("移动到") },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                MoveTargetRow(text = "收藏夹根级", depth = 0, onClick = { confirm(null) })
                candidates
                    .sortedBy { FavoriteLibrary.ancestors(items, it.id).size }
                    .forEach { folder ->
                        MoveTargetRow(
                            text = folder.title,
                            depth = FavoriteLibrary.ancestors(items, folder.id).size,
                            onClick = { confirm(folder.id) },
                        )
                    }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = dismiss) { Text("取消") } },
    )
}

@Composable
private fun MoveTargetRow(text: String, depth: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = (12 + depth * 16).dp, top = 12.dp, end = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Default.Folder, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DeleteDialog(item: FavoriteItem, descendantCount: Int, confirm: () -> Unit, dismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(if (item.kind == FavoriteKind.FOLDER) "删除收藏夹" else "取消收藏") },
        text = {
            Text(
                if (descendantCount > 0) {
                    "「${item.title}」及里面的 $descendantCount 项会一并删除，且不可撤销。"
                } else {
                    "确定要删除「${item.title}」吗？不可撤销。"
                },
            )
        },
        confirmButton = { TextButton(onClick = confirm) { Text("删除") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("取消") } },
    )
}

/**
 * 收藏页的**一层**（根级或某个夹）——两层共用同一份渲染，保证钻上钻下看到的是同一套。
 *
 * 抽出来的理由：退场那一发需要两层**同时在场**（同库页文件夹下钻），
 * 写成一个 `Column` 就没法同时画两个层级。
 */
@Composable
private fun FavoriteLevel(
    items: List<FavoriteItem>,
    levelId: Long?,
    byKey: Map<String, LibraryVideo>,
    childCounts: Map<Long?, Int>,
    bottomInset: Dp,
    callbacks: FavoriteCallbacks,
    onOpenFolder: (Long) -> Unit,
    onJump: (Long?) -> Unit,
    onNewFolder: () -> Unit,
    onMove: (FavoriteItem) -> Unit,
    onDelete: (FavoriteItem) -> Unit,
) {
    val rows = FavoriteLibrary.children(items, levelId)
    Column(Modifier.fillMaxSize()) {
        FavoriteBreadcrumb(items = items, openedFolderId = levelId, onJump = onJump)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = libraryContentPadding(bottomInset),
        ) {
            item(key = "new-folder") { NewFolderRow(onClick = onNewFolder) }
            if (rows.isEmpty()) {
                item(key = "empty") {
                    EmptyStateHint(
                        title = if (levelId == null) "还没有收藏" else "这个收藏夹是空的",
                        subtitle = if (levelId == null) {
                            "在视频库长按视频 → 顶栏点「收藏」"
                        } else {
                            "用行尾「移动到…」把收藏放进来"
                        },
                    )
                }
            } else {
                items(rows, key = { it.id }) { item ->
                    FavoriteRow(
                        item = item,
                        video = byKey[item.targetKey],
                        childCount = childCounts[item.id] ?: 0,
                        onClick = {
                            when (item.kind) {
                                FavoriteKind.FOLDER -> onOpenFolder(item.id)
                                FavoriteKind.VIDEO -> byKey[item.targetKey]?.let { callbacks.onOpenVideo(it) }
                            }
                        },
                        onMove = { onMove(item) },
                        onDelete = { onDelete(item) },
                    )
                }
            }
        }
    }
}
