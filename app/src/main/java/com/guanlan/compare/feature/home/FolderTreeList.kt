package com.guanlan.compare.feature.home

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
import com.guanlan.compare.ui.theme.rememberReducedMotion
import com.guanlan.compare.media.library.LibraryVideo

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
    onToggleFolder: (String) -> Unit,
    onOpenVideo: (LibraryVideo) -> Unit,
    onToggleSelect: (LibraryVideo) -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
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
        contentPadding = libraryContentPadding(bottomInset),
    ) {
        items(rows.size, key = { index -> treeRowKey(rows[index]) }) { index ->
            // 展开/折叠是**有意的增删**，让位动画正是要看的东西 —— 与「拖拽重排只在拖动期间挂
            // animateItem」那条规则不冲突：那条挡的是"常驻导致首次测量/增删时多跑位移动画"，
            // 而这里增删本身就是被表达的对象。减动效时**整条不挂**（不许用空 spec 糊过去）。
            val itemModifier = if (reducedMotion) Modifier else Modifier.animateItem()
            when (val row = rows[index]) {
                is TreeRow.Folder -> Box(itemModifier) {
                TreeFolderRow(
                    node = row.node,
                    expanded = row.expanded,
                    onClick = { onToggleFolder(row.node.path) },
                )
                }

                is TreeRow.Video -> Box(itemModifier) { LibraryVideoRow(
                    video = row.video,
                    selected = row.video.uri.toString() in selectedUris,
                    fields = fields,
                    indent = TreeIndentStep * row.depth,
                    flash = if (row.video.uri.toString() in newUris) newRowFlashAlpha else null,
                    // 与列表/网格共用同一判定（32：这里曾漏掉 selecting，点击会直接播放）
                    onClick = { libraryRowClick(selecting, row.video, onOpenVideo, onToggleSelect) },
                    onLongClick = { onToggleSelect(row.video) },
                ) }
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
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing == null) {
            Text(
                "${node.totalCount} 个视频",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            trailing()
        }
    }
}
