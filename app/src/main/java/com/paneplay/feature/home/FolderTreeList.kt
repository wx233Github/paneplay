package com.paneplay.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.paneplay.media.library.LibraryVideo
import com.paneplay.ui.theme.ListRowSubtitleTextStyle
import com.paneplay.ui.theme.ListRowTitleTextStyle
import com.paneplay.ui.theme.rememberReducedMotion

/** 每一级缩进的宽度。与列表行的左内边距叠加，用来表达层级。 */
private val TreeIndentStep = 16.dp

/**
 * 树形目录列表。
 *
 * ## 交互口径
 * 点文件夹行 = **展开/折叠**（不是下钻）。树形模式的价值就在于「一次看到多层」；
 * 若点一下下钻一层，它就退化成文件夹模式多了一个图标。
 * 点视频行 = 打开视频（长按 = 进选择态，与其它形态一致）。
 *
 * ## 为什么用密封类型 [TreeRow] 而不是两个列表
 * 文件夹与视频要**按树的顺序交错**在同一列里（某目录的视频必须紧跟在它下面），
 * 拆成两个 LazyColumn 会各滚各的、层级也对不上。
 */
@Composable
internal fun FolderTreeList(
    rows: List<TreeRow>,
    listState: LazyListState,
    selecting: Boolean,
    selectedUris: Set<String>,
    fields: Set<LibraryDisplayField>,
    /** 副标题排版（临时 A/B，见 [LibrarySubtitleStyle]）。 */
    subtitleStyle: LibrarySubtitleStyle,
    onToggleFolder: (String) -> Unit,
    onOpenVideo: (LibraryVideo) -> Unit,
    onToggleSelect: (LibraryVideo) -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    /**
     * 顶部让位量，见 `libraryContentPadding`。
     *
     * **三档口径一致**：列表、文件夹总览、树形都由调用方传同一个数（玻璃顶栏让位 + 顶部
     * 覆盖式提示条高度）。故意不给默认值 —— 漏传就该编译失败，不许再静默让第二遍。
     */
    topInset: Dp,
    /** 这一帧是折叠帧（整棵子树同时消失）：不挂 `Modifier.animateItem()`，否则逐行位移会把按锚点做的定位拉回去。 */
    collapsingFrame: Boolean = false,
    /** 本次重查里**新增**的视频 URI（与列表/网格同一份，见 `VideoLibraryTab`）。 */
    newUris: Set<String>,
    /** 新增行高亮的进度（1 → 0）；在**绘制期**读。 */
    newRowFlashAlpha: () -> Float,
) {
    // 减动效：树形增删的位移动画整条不挂（项目纪律：减动效一律 snap，禁 EnterTransition.None）
    val reducedMotion = rememberReducedMotion()
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = libraryContentPadding(bottomInset, topInset = topInset),
    ) {
        items(rows.size, key = { index -> treeRowKey(rows[index]) }) { index ->
            // 展开/折叠是**有意的增删**，让位动画正是要看的东西 —— 与「拖拽重排只在拖动期间挂
            // animateItem」那条规则不冲突：那条挡的是"常驻导致首次测量/增删时多跑位移动画"，
            // 而这里增删本身就是被表达的对象。减动效时**整条不挂**（不许用空 spec 糊过去）。
            val animatedModifier = if (reducedMotion) Modifier else Modifier.animateItem()
            // 折叠那一帧例外：子树整体消失，逐行位移动画与「折叠前算好的锚点」争夺滚动位置，
            // 观感是先跳一下再慢慢挪回去 —— 这一帧只认锚点，不挂动画。
            val itemModifier = if (collapsingFrame) Modifier else animatedModifier
            when (val row = rows[index]) {
                is TreeRow.Folder -> Box(itemModifier) {
                    TreeFolderRow(
                        node = row.node,
                        expanded = row.expanded,
                        onClick = { onToggleFolder(row.node.path) },
                    )
                }

                is TreeRow.Video -> Box(itemModifier) {
                    LibraryVideoRow(
                        video = row.video,
                        selected = row.video.uri.toString() in selectedUris,
                        fields = fields,
                        subtitleStyle = subtitleStyle,
                        indent = TreeIndentStep * row.depth,
                        flash = if (row.video.uri.toString() in newUris) newRowFlashAlpha else null,
                        // 与列表/网格共用同一判定（32：这里曾漏掉 selecting，点击会直接播放）
                        onClick = { libraryRowClick(selecting, row.video, onOpenVideo, onToggleSelect) },
                        onLongClick = { onToggleSelect(row.video) },
                    )
                }
            }
        }
    }
}

/**
 * Lazy 列表的稳定 key。
 *
 * 目录行与视频行可能**同名同路径**（`A/x.mp4` 与 `A/x.mp4/` 不会发生，但目录 `A` 与视频 `A`
 * 在第一级就可能撞），故加前缀区分；视频再带上 URI（同名不同目录的视频是常态）。
 */
private fun treeRowKey(row: TreeRow): String = when (row) {
    is TreeRow.Folder -> "dir:${row.node.path}"
    is TreeRow.Video -> "vid:${row.video.uri}"
}

/**
 * 折叠/展开后的滚动锚点：`(新索引, 新偏移)`；`null` = 没有可用锚点（不该定位）。
 *
 * 为什么需要它：`rows` 一变，`LazyColumn` 只能按**索引**补偿滚动位置。折叠会把整棵子树
 * 从列表里删掉，原先在视口顶部的第 5 行变成第 1 行，列表于是整体上移 —— 箭头像是被
 * 「往下推」了。这里改成按 **key** 把「视口顶部那一行」的物理位置钉住。
 *
 * 锚点取**视口内第一个在新列表里仍然存在的行**（`visibleIndexes` 按索引升序，即自上而下）：
 * 折叠掉的几行根本没有新位置，`first { }` 在这种输入上会抛 `NoSuchElementException`，
 * 而「锚到一个并不在视口里的行」等于没锚。
 *
 * @param oldRows 变更前的可见行（`LibraryFolderTree.visibleRows` 的结果）
 * @param newRows 变更后的可见行
 * @param visibleIndexes 变更前视口内各行的索引（`LazyListState.layoutInfo.visibleItemsInfo.map { it.index }`）
 * @param firstVisibleIndex 变更前的 `LazyListState.firstVisibleItemIndex`
 * @param firstVisibleScrollOffset 变更前的 `LazyListState.firstVisibleItemScrollOffset`
 */
internal fun treeScrollAnchor(
    oldRows: List<TreeRow>,
    newRows: List<TreeRow>,
    visibleIndexes: List<Int>,
    firstVisibleIndex: Int,
    firstVisibleScrollOffset: Int,
): Pair<Int, Int>? {
    if (newRows.isEmpty()) return null
    val newIndexByKey = HashMap<String, Int>(newRows.size)
    newRows.forEachIndexed { index, row -> newIndexByKey[treeRowKey(row)] = index }
    val anchorOldIndex = visibleIndexes.firstOrNull { index ->
        oldRows.getOrNull(index)?.let { treeRowKey(it) in newIndexByKey } == true
    } ?: return null
    val newIndex = newIndexByKey.getValue(treeRowKey(oldRows[anchorOldIndex]))
    // 锚点换了行 → 原偏移不再与它同参照，归零；同一行则原样保留（行高没变的常态）。
    val offset = if (anchorOldIndex == firstVisibleIndex) firstVisibleScrollOffset else 0
    return newIndex to offset
}

/**
 * 「锚定被点击的目录行」的滚动锚点：`(新索引, 新偏移)`；`null` = 该目录不在视口里（退回 [treeScrollAnchor]）。
 *
 * 为什么不用 [treeScrollAnchor]：它锚的是「视口顶部仍在的那一行」。当被点目录的子目录正好占住视口
 * 顶部时（折叠/展开时顶部那一行是它的子孙），`treeScrollAnchor` 会锚到一个更靠下的存活行、并把偏移
 * 归零 —— 于是整表跳到那一行贴顶，用户看到的就是「打开/收起时位置偏了一下」。
 * 这里改成锚**被点的那一行目录**本身：它在新旧 rows 里的 key 不变、索引也不变（子树增删都在它下面），
 * 于是把它按「当前视口内所在像素位置」重新钉住，位置完全不动。
 *
 * `LazyListItemInfo.offset` 是该行顶部相对视口起点（可正可负）的像素；`requestScrollToItem` 的
 * `scrollOffset` 语义是「行顶部在视口起点上方多少像素」= `-offset`。首行时 `offset` 为负、
 * `scrollOffset = firstVisibleItemScrollOffset` 与该换算一致。
 */
internal fun treeFolderAnchor(
    oldRows: List<TreeRow>,
    newRows: List<TreeRow>,
    folderPath: String,
    /**
     * 变更前该目录行在视口内的顶部像素偏移（`LazyListItemInfo.offset`，可为负）；不在视口内返回 null。
     *
     * 用回调而非 `List<LazyListItemInfo>`：真实调用方从 `layoutInfo.visibleItemsInfo` 里查，
     * 单测直接给纯整数，不必构造 Compose 内部的 `LazyListItemInfo`。
     */
    visibleOffsetOf: (oldIndex: Int) -> Int?,
): Pair<Int, Int>? {
    val folderKey = "dir:$folderPath"
    val oldIndex = oldRows.indexOfFirst { treeRowKey(it) == folderKey }
    if (oldIndex < 0) return null
    val newIndex = newRows.indexOfFirst { treeRowKey(it) == folderKey }
    if (newIndex < 0) return null
    val offset = visibleOffsetOf(oldIndex) ?: return null
    return newIndex to -offset
}

/** 一行文件夹：缩进 + 展开箭头 + 目录图标 + 名称 + 含子孙的条数。 */
@Composable
internal fun TreeFolderRow(
    node: FolderTreeNode,
    expanded: Boolean,
    onClick: () -> Unit,
    /**
     * 箭头的独立点击。为 null 时箭头跟着整行走（视频库的树形就是这样：点哪儿都是进/展开）。
     * 范围页要的是「箭头管展开、行的其余部分管勾选」，所以给它一个自己的动作。
     */
    onArrowClick: (() -> Unit)? = null,
    /** 行尾插槽（范围页放勾选框）。 */
    trailing: @Composable (() -> Unit)? = null,
    /**
     * 名称下方的一行小字（范围页：`128 个视频 · 4 个子目录`）。
     *
     * 为什么单独给一个参数而不是让调用方自己拼：名称在**权重 1** 的那一格，副标题必须和它
     * 同宽同缩进；调用方拿不到那个布局槽。null = 不占行高（视频库树形页保持原样）。
     */
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(start = TreeIndentStep * node.depth, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (expanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowRight,
            contentDescription = if (expanded) "折叠" else "展开",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(28.dp)
                .then(
                    if (onArrowClick != null) Modifier.clickable(onClick = onArrowClick) else Modifier,
                ),
        )
        Icon(
            imageVector = Icons.Default.Folder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                node.name,
                style = com.paneplay.ui.theme.ListRowTitleTextStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = com.paneplay.ui.theme.ListRowSubtitleTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing == null) {
            Text(
                "${node.totalCount} 个视频",
                style = com.paneplay.ui.theme.ListRowSubtitleTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            trailing()
        }
    }
}
