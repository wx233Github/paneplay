package com.paneplay.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBar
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.paneplay.ui.theme.ListRowSubtitleTextStyle
import com.paneplay.ui.theme.ListRowTitleTextStyle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.paneplay.media.library.LibraryVideo
import com.paneplay.session.FavoriteItem
import com.paneplay.session.FavoriteKind
import com.paneplay.session.FavoriteLibrary
import com.paneplay.session.favoriteKeyOf
import com.paneplay.ui.format.DisplayFormat
import com.paneplay.ui.AppDropdownMenu
import com.paneplay.ui.theme.newRowFlash
import com.paneplay.ui.theme.NewRowFlashHoldProgress
import com.paneplay.ui.theme.NewRowHighlightTimeoutMs
import kotlinx.coroutines.delay

/** 收藏页的全部回调。**不可给默认值**：漏传必须编译失败。 */
data class FavoriteCallbacks(
    /** 在当前打开的收藏夹里新建一个夹子。 */
    /**
     * 新建收藏夹，**返回新夹的 id**。
     *
     * 为什么要回传 id：建完要「滚到它并着色」。早先只计数（`createdToken`）、假定它必然排第一，
     * 一旦列表层级/排序变化或该层还有更新加入的夹子，就会滚到错的行或干脆不动
     * （用户 2026-11-02「新建收藏夹怎么不像视频库那样直接定位过去」）。
     * 现在按 id 找它在当前层的**真实下标**。
     */
    val onAddFolder: (title: String, parentId: Long?) -> Long,
    /** 把一个收藏项移到某个夹子下（null = 根级）。 */
    val onMove: (ids: Set<Long>, parentId: Long?) -> Unit,
    /** 删除一个收藏项及其全部子孙。 */
    val onDelete: (ids: Set<Long>) -> Unit,
    /** 打开收藏里的一个视频（走单视频播放页）。 */
    val onOpenVideo: (LibraryVideo, List<LibraryVideo>) -> Unit,
    /** 失联行重新定位：把这条收藏的目标换成 [newKey]（改完后不再失联）。 */
    val onRelocate: (id: Long, newKey: String, newTitle: String) -> Unit,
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
 * 搜索：词在宿主（顶栏搜索框），这里只按标题过滤**当前这一层**的行。不跨层搜 ——
 * 跨层要么得画路径，要么命中的行点进去落到别处，两种都比「就地过滤」更难解释。
 */
@Composable
internal fun FavoritesTab(
    items: List<FavoriteItem>,
    videos: List<LibraryVideo>,
    callbacks: FavoriteCallbacks,
    bottomInset: Dp,

    /** 顶栏搜索框的词（宿主持有，切 tab 时会被清空）。 */
    searchQuery: String,
    /** 「新建收藏夹」对话框的开合：**由宿主持有**，因为入口在顶栏 ＋（不在列表里）。 */
    newFolderDialogOpen: Boolean,
    onNewFolderDialogOpenChange: (Boolean) -> Unit,
    /** 渲染哪一层：null = 根级；非 null = 该收藏夹内部（由宿主的页面层渲染，标题栏也归那一层）。 */
    levelId: Long?,
    /** 点开一层收藏夹：**由宿主把它压进页面栈**，本页不自己移动图层。 */
    onOpenFolder: (Long) -> Unit,
    /** 面包屑「返回上一级」：null = 回根级（宿主播退场）。 */
    onJumpToLevel: (Long?) -> Unit,
    /** 根级空态的「去视频库挑一支」：切到「视频」tab（由宿主提供）。 */
    onGoToLibrary: () -> Unit,
) {
    val byKey = remember(videos) { videos.associateBy { favoriteKeyOf(it) } }


    // 新建成功后要「滚回列表顶部 + 让第一行闪一下」：新夹按 addedAtMs 倒序永远落在当前层第一条，
    // 所以不需要 id 通路——计一个 token，交给列表那边滚到 0 并闪第一行（用户 2026-11-02 拍板甲）。
    var createdToken by remember { mutableIntStateOf(0) }
    // 新建的那个夹子的 id：定位与着色都按它找，不再假定「新夹一定在第一条」
    var createdFolderId by remember { mutableStateOf<Long?>(null) }

    var moveTarget by remember { mutableStateOf<FavoriteItem?>(null) }
    var deleteTarget by remember { mutableStateOf<FavoriteItem?>(null) }
    var relocateTarget by remember { mutableStateOf<FavoriteItem?>(null) }
    // 候选 = 媒体库里与这条收藏**同名**的视频（收藏只存身份，重扫后路径变了但名字通常还在）
    val candidatesOf: (FavoriteItem) -> List<LibraryVideo> = { item ->
        videos.filter { it.displayName.equals(item.title, ignoreCase = true) }
    }

    val videoCounts = remember(items) {
        items.filter { it.kind == FavoriteKind.VIDEO }.groupingBy { it.parentId }.eachCount()
    }
    val folderCounts = remember(items) {
        items.filter { it.kind == FavoriteKind.FOLDER }.groupingBy { it.parentId }.eachCount()
    }
    LibraryContentFrame {
        FavoriteLevel(
            items = items,
            levelId = levelId,
            byKey = byKey,
            videoCounts = videoCounts,
            folderCounts = folderCounts,
            searchQuery = searchQuery,
            bottomInset = bottomInset,
            callbacks = callbacks,
            // 下钻与回退都交给宿主的页面栈（与设置二级页同一套整页过渡）。
            // 以前这里自己维护 openedFolderId + drillProgress 两层叠着画，两个变量一个存一个不存，
            // 切 tab 回来进度归零、夹内那层透明度为 0 → 整页发白（用户 2026-10-31 报）。
            onOpenFolder = onOpenFolder,
            onJump = { target -> onJumpToLevel(target) },
            onMove = { moveTarget = it },
            onDelete = { deleteTarget = it },
            onRelocate = { relocateTarget = it },
            canRelocate = { item -> candidatesOf(item).isNotEmpty() },
            createdToken = createdToken,
            createdFolderId = createdFolderId,
            onGoToLibrary = onGoToLibrary,
        )
    }

    if (newFolderDialogOpen) {
        NewFolderDialog(
            confirm = { title ->
                createdFolderId = callbacks.onAddFolder(title, levelId)
                createdToken++
                onNewFolderDialogOpenChange(false)
            },
            dismiss = { onNewFolderDialogOpenChange(false) },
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

    relocateTarget?.let { lost ->
        RelocateDialog(
            item = lost,
            candidates = candidatesOf(lost),
            confirm = { picked ->
                callbacks.onRelocate(lost.id, favoriteKeyOf(picked), picked.displayName)
                relocateTarget = null
            },
            dismiss = { relocateTarget = null },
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

/**
 * 收藏夹内部那一层（页面级目的地）：**整页滑入**、自带标题栏，与设置二级页同一套过渡。
 *
 * 为什么单独抽出来：以前这层由 [FavoritesTab] 自己在内部叠一层 + 自己注册返回处理器，
 * 一是与设置/全部会话的动效各写一套（用户要求统一），二是「在第几层」与「叠层进度」两个状态
 * 一个存一个不存 —— 切 tab 回来进度归零、夹内那层透明度为 0，整页看着是白的（用户 2026-10-31 报）。
 * 现在层级由宿主的页面栈持有，本页只按 [levelId] 画一层。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FavoritesFolderPage(
    title: String,
    items: List<FavoriteItem>,
    videos: List<LibraryVideo>,
    callbacks: FavoriteCallbacks,
    bottomInset: Dp,
    searchQuery: String,
    newFolderDialogOpen: Boolean,
    onNewFolderDialogOpenChange: (Boolean) -> Unit,
    levelId: Long?,
    onOpenFolder: (Long) -> Unit,
    onJumpToLevel: (Long?) -> Unit,
    /** 顶栏 ← 与手势返回共用：宿主的退场动画（整页右滑 + 底页补位） */
    onCloseAnimated: () -> Unit,
    /** 只透传给内层根级空态用；本页 levelId 永不为 null，实际不会画那个按钮。 */
    onGoToLibrary: () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                // 标题就是这一层的夹名：整页滑入时它跟着一起动（甲方案只滑列表，用户 2026-10-31 选乙）
                title = {
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    IconButton(onClick = onCloseAnimated) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
            )
            FavoritesTab(
                items = items,
                videos = videos,
                callbacks = callbacks,
                bottomInset = bottomInset,
                searchQuery = searchQuery,
                newFolderDialogOpen = newFolderDialogOpen,
                onNewFolderDialogOpenChange = onNewFolderDialogOpenChange,
                levelId = levelId,
                onOpenFolder = onOpenFolder,
                onJumpToLevel = onJumpToLevel,
                onGoToLibrary = onGoToLibrary,
            )
        }
    }
}

/**
 * 文件夹行左侧：与视频缩略图**同尺寸**的底片 + 与失联占位**同尺寸**的图标。
 *
 * 底片早先就与缩略图等大了；图标先后是 24dp → 28dp → **44dp**（用户 2026-11-04：
 * 「收藏夹的文件图标改成和影片大小一样」）—— 同一列里「文件夹」与「文件不在了」两枚图标
 * 现在必须一样大，尺寸只留 [LostMediaIconSize] 这一处定义。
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
            modifier = Modifier.size(LostMediaIconSize),
        )
    }
}

@Composable
private fun FavoriteRow(
    item: FavoriteItem,
    video: LibraryVideo?,
    videoCount: Int,
    folderCount: Int,
    onClick: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    /**
     * 失联行「重新定位…」：给一个可用的新身份（null = 媒体库里找不到同名视频，入口置灰）。
     * 失联行本身仍然不可点开——它没有可播放的目标。
     */
    onRelocate: (() -> Unit)?,
    /** 「刚建好的夹子」高亮进度（1 → 0）；null = 不画。见 `newRowFlash`。 */
    flash: (() -> Float)? = null,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isFolder = item.kind == FavoriteKind.FOLDER
    // 视频找不到对应行 = 失联：行**留在原位**（不消失、不错位），只是不可点并说明原因
    val lost = !isFolder && video == null
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .then(if (flash != null) Modifier.newRowFlash(MaterialTheme.colorScheme.primary, flash) else Modifier)
            .clickable(enabled = !lost, onClick = onClick)
            // 横向留白由滚动区的 libraryContentPadding(16dp) 提供：行内再加一层就会把缩略图推到 28dp，
            // 比同页顶栏标题多缩 12dp（用户 2026-10-31 报：列表和标题不在一条线上）
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when {
            isFolder -> FolderBadge()
            video != null -> LibraryVideoThumbnail(video = video, size = rememberThumbnailSize())
            // 失联行也要占住 104×64：只摆一枚 24dp 星形会让这一行的文字整体左移 80dp，
            // 一列扫下来像错位（用户 2026-10-30 报「最后一行缩进到一半」）
            // 文件不在了：与历史页共用同一份占位（[LostMediaBadge]），不再各画一套
            else -> LostMediaBadge()
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = com.paneplay.ui.theme.ListRowTitleTextStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle: String? = when {
                isFolder -> folderSubtitle(videoCount, folderCount)
                video != null -> DisplayFormat.subtitle(video.sizeBytes, video.dateModifiedMs)
                else -> "找不到该文件"
            }
            if (subtitle != null) Text(
                text = subtitle,
                style = com.paneplay.ui.theme.ListRowSubtitleTextStyle,
                // 失联不再用 error 红：那颜色在本页只该用来报警，而「文件被删了」是既成事实、
                // 不是要让用户操作的错误；红字在整列里也最抢眼，把正常的收藏压在后面
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(Icons.Default.MoreVert, "更多", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            AppDropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                if (lost) {
                    DropdownMenuItem(
                        text = { Text("重新定位…") },
                        enabled = onRelocate != null,
                        onClick = {
                            menuExpanded = false
                            onRelocate?.invoke()
                        },
                    )
                }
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

/** 收藏夹行的副标题：说清「有几个视频、几个子收藏夹」，不再用含义模糊的「N 项」。 */
private fun folderSubtitle(videoCount: Int, folderCount: Int): String {
    val parts = buildList {
        if (videoCount > 0) add("$videoCount 个视频")
        if (folderCount > 0) add("$folderCount 个收藏夹")
    }
    return if (parts.isEmpty()) "还没有内容" else parts.joinToString(" · ")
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
            .clip(MaterialTheme.shapes.medium)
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
 * 失联收藏的重新定位：列出媒体库里**同名**的视频，点一个就把收藏的目标换成它。
 *
 * 不做系统文件选择器：SAF 给的 URI 拿不到绝对路径，而收藏存的就是绝对路径；
 * 用同名候选是能直接验证的做法（找不到同名就说明这条收藏该清理了）。
 */
@Composable
private fun RelocateDialog(
    item: FavoriteItem,
    candidates: List<LibraryVideo>,
    confirm: (LibraryVideo) -> Unit,
    dismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("重新定位") },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                Text(
                    "「${item.title}」现在找不到。下面这些是媒体库里同名的视频，选一个重新绑定：",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                candidates.forEach { video ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { confirm(video) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LibraryVideoThumbnail(video = video, size = rememberThumbnailSize())
                        Column(Modifier.weight(1f)) {
                            Text(
                                video.displayName,
                                style = com.paneplay.ui.theme.ListRowTitleTextStyle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            DisplayFormat.subtitle(video.sizeBytes, video.dateModifiedMs)?.let { line ->
                                Text(
                                    line,
                                    style = com.paneplay.ui.theme.ListRowSubtitleTextStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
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
    videoCounts: Map<Long?, Int>,
    folderCounts: Map<Long?, Int>,
    searchQuery: String,
    bottomInset: Dp,
    callbacks: FavoriteCallbacks,
    onOpenFolder: (Long) -> Unit,
    onJump: (Long?) -> Unit,
    onMove: (FavoriteItem) -> Unit,
    onDelete: (FavoriteItem) -> Unit,
    onRelocate: (FavoriteItem) -> Unit,
    /** 失联行能否重新定位（媒体库里存在同名视频）。 */
    canRelocate: (FavoriteItem) -> Boolean,
    /** 每新建一个夹子 +1；变化时按 [createdFolderId] 定位并着色（见 [FavoriteRow] 的 flash）。 */
    createdToken: Int = 0,
    /** 刚新建的那个夹子的 id：按它在当前层的**真实下标**定位，不假定「新夹在第一条」。 */
    createdFolderId: Long? = null,
    /** 根级空态的「去视频库挑一支」。 */
    onGoToLibrary: () -> Unit,
) {
    val allRows = FavoriteLibrary.children(items, levelId)
    // 搜索只过当前这一层：跨层搜要么得画路径，要么点进去落到别的层，两种都难解释
    val query = searchQuery.trim()
    val rows = if (query.isEmpty()) {
        allRows
    } else {
        allRows.filter { it.title.contains(query, ignoreCase = true) }
    }
    // 收藏页「眼前这一批」＝当前层按显示顺序排出的视频（夹子行不参与）：
    // 从收藏点开一支，上一支/下一支就是它上下的邻居。
    val favoriteVideos = remember(rows) {
        rows.mapNotNull { byKey[it.targetKey] }
    }
    val listState = rememberLazyListState()
    // 新建夹子后的「定位」：滚到第一条 + 第一行闪一下（复用刷新新增行的同一套高亮）
    //
    // 只认 `createdToken`：早先把它和 `rows.firstOrNull()?.id` 一起当键，结果**删掉第一条**
    // 时首行 id 变了、`createdToken` 仍 != 0，于是一次删除也闪一下（用户 2026-11-02 报障）。
    // 现在用「已消费的 token」去重，`rows` 只用来等新夹真的落到列表里。
    //
    // 高亮**不靠动画**（2026-11-02 与库页同一条口径）：新夹那一行**保持着色**，直到用户自己滚动列表。
    // 一次性闪光要求用户恰好在那一秒看屏幕，真机上反复读成「新建完没有任何反馈」。
    var highlightedId by remember { mutableStateOf<Long?>(null) }
    var flashedToken by remember { mutableIntStateOf(0) }
    var autoScrolling by remember { mutableStateOf(false) }
    LaunchedEffect(createdToken, createdFolderId, rows.size) {
        if (createdToken == 0 || createdToken == flashedToken) return@LaunchedEffect
        // 新夹要等它真的出现在列表里再滚：`createdToken` 先于新数据到达
        val targetId = createdFolderId ?: return@LaunchedEffect
        val index = rows.indexOfFirst { it.id == targetId }
        if (index < 0) return@LaunchedEffect
        flashedToken = createdToken
        highlightedId = targetId
        com.paneplay.diagnostics.RuntimeLog.log(
            "fav:flash token=$createdToken rows=${rows.size} index=$index",
        )
        // 与视频库同一套：先等一帧让新行真的落位，再滚到**它自己的下标**
        withFrameNanos { }
        autoScrolling = true
        try {
            listState.animateScrollToItem(index, scrollOffset = 0)
        } finally {
            autoScrolling = false
        }
    }
    // 我们自己那次定位滚动不算「用户滚动」，否则刚滚完就把着色清掉
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling && !autoScrolling) highlightedId = null
        }
    }
    // 着色最多留 3 秒（2026-11-03 用户拍板），够看清新建了哪一行，又不至于一直泛着像选中态。
    LaunchedEffect(highlightedId) {
        if (highlightedId == null) return@LaunchedEffect
        delay(NewRowHighlightTimeoutMs)
        highlightedId = null
    }
    // 任何按下也算「有别的操作」：点行、点顶栏、开始滑 —— 按下即收，不必等动作做完。
    val dismissHighlightOnPress = Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press && highlightedId != null) highlightedId = null
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        // 夹内不再画页内面包屑：这一页是页面级目的地，顶栏（`FavoritesFolderPage`）已经给了
        // 「← + 夹名」——再画一行「← 当前文件夹名」就是同一页两个返回入口（2026-10-31 出图发现）。
        LazyColumn(
            modifier = Modifier.fillMaxSize().then(dismissHighlightOnPress),
            state = listState,
            contentPadding = libraryContentPadding(bottomInset),
        ) {
            if (rows.isEmpty()) {
                item(key = "empty") {
                    if (query.isNotEmpty()) {
                        EmptyStateHint(
                            title = "没有匹配的收藏",
                            subtitle = "换个词试试，或清掉顶栏搜索框里的关键字",
                        )
                    } else {
                        EmptyStateHint(
                            title = if (levelId == null) "还没有收藏" else "这个收藏夹是空的",
                            subtitle = if (levelId == null) {
                                "在视频库长按视频 → 顶栏点「收藏」"
                            } else {
                                "用行尾「移动到…」把收藏放进来"
                            },
                            // 图标与动作只给根级空态：夹内空态的下一步是「移动到…」（行内动作），不在这一页
                            icon = if (levelId == null) Icons.Outlined.StarBorder else null,
                            actionLabel = if (levelId == null) "去视频库挑一支" else null,
                            onAction = if (levelId == null) onGoToLibrary else null,
                        )
                    }
                }
            } else {
                itemsIndexed(rows, key = { _, item -> item.id }) { index, item ->
                    FavoriteRow(
                        item = item,
                        flash = if (item.id == highlightedId) {
                            { NewRowFlashHoldProgress }
                        } else {
                            null
                        },
                        video = byKey[item.targetKey],
                        videoCount = videoCounts[item.id] ?: 0,
                        folderCount = folderCounts[item.id] ?: 0,
                        onClick = {
                            when (item.kind) {
                                FavoriteKind.FOLDER -> onOpenFolder(item.id)
                                FavoriteKind.VIDEO -> byKey[item.targetKey]?.let { callbacks.onOpenVideo(it, favoriteVideos) }
                            }
                        },
                        onMove = { onMove(item) },
                        onDelete = { onDelete(item) },
                        onRelocate = if (canRelocate(item)) {
                            { onRelocate(item) }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}
