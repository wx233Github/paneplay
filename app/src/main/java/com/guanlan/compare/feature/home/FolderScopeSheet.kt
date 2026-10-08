package com.guanlan.compare.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.guanlan.compare.media.library.LibraryFolderPath
import com.guanlan.compare.media.library.LibraryVideo

/** 勾选语义：白名单（只显示这些）还是黑名单（排除这些）。 */
internal enum class FolderScopeKind(
    val title: String,
    val hint: String,
    /** 一个都没勾时右侧那句状态读数。 */
    val emptySummary: String,
) {
    INCLUDED(
        title = "显示范围",
        hint = "只显示勾选的目录（含子目录）。一个都不勾 = 不限范围。",
        emptySummary = "不限范围",
    ),
    EXCLUDED(
        title = "管理文件夹",
        hint = "勾选的目录（含子目录）不会出现在媒体库列表里。",
        emptySummary = "不排除任何目录",
    ),
}

/**
 * 目录白/黑名单的勾选面板（参考实现「扫描目录 / 管理文件夹」两行对应到这里）。
 *
 * ## 为什么是弹层而不是设置页的二级页
 * 它管的是**视频库怎么显示**，与「隐藏文件/目录」「忽略 .nomedia」同族，都住在库里那一页的
 * 溢出菜单里；搬进设置页会让「库的显示设置」分居两处。参考实现放在设置里是它的导航结构使然。
 *
 * ## 勾选中不落盘、点了立刻生效
 * 与「显示方式」面板同一口径（即时生效）：每个勾选直接回调整份集合，没有「确定」。
 *
 * ## 只列**有视频的目录**
 * 树来自当前库里的视频（`LibraryFolderTree`），不是全盘目录树 —— 列一堆空目录只会让人挑不着重点，
 * 而我们本来也只过滤视频。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FolderScopePage(
    kind: FolderScopeKind,
    videos: List<LibraryVideo>,
    selected: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val tree = remember(videos) { LibraryFolderTree.build(videos) }
    // 平铺成带缩进的单列：勾选列表不需要展开/折叠（要么全列出来，要么先折叠再勾一层）
    val rows = remember(tree) { flatten(tree) }

    // **子界面形态**（2026-10 用户要求：照参考实现做成子页，不再是底部弹层）：
    // 整页 + 顶栏标题 + 左上角返回，与设置页的二级页同形。状态与回调仍由宿主持有，
    // 所以这次只换了呈现，没有动接线。
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text(kind.title) },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
            Text(
                kind.hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (selected.isEmpty()) "当前：${kind.emptySummary}" else "已选 ${selected.size} 个目录",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                // 一个都不勾 = 恢复默认（不限范围 / 不排除），需要一个明确出口，
                // 否则用户只能把勾好的几十个逐个点掉。
                TextButton(onClick = { onSelectionChange(emptySet()) }, enabled = selected.isNotEmpty()) {
                    Text("清除")
                }
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                items(rows.size, key = { rows[it].path }) { index ->
                    val node = rows[index]
                    ScopeRow(
                        node = node,
                        checked = selected.any { LibraryScope.matches(node.path, it) || LibraryScope.matches(it, node.path) },
                        onToggle = {
                            onSelectionChange(
                                if (node.path in selected) selected - node.path else selected + node.path,
                            )
                        },
                    )
                }
            }
        }
    }
    }
}

/** 行数据：路径 + 显示名 + 缩进层级 + 含子孙的条数。 */
private data class ScopeRowData(val path: String, val name: String, val depth: Int, val count: Int)

private fun flatten(nodes: List<FolderTreeNode>): List<ScopeRowData> = buildList {
    fun walk(node: FolderTreeNode) {
        // 根层的目录用 `nameOf` 而不是裸路径段：卷根下的目录在界面上要显示成人读的名字
        add(ScopeRowData(node.path, LibraryFolderPath.nameOf(node.path), node.depth, node.totalCount))
        node.children.forEach { walk(it) }
    }
    nodes.forEach { walk(it) }
}

/**
 * 一行目录 + 复选框。
 *
 * ⚠ 勾选态用**前缀双向匹配**算：勾了 `A` 之后，`A/B` 这一行虽然不在集合里，但它确实被 `A`
 * 覆盖着 —— 显示成未勾会让人以为「A 的子目录没被算进去」，于是再勾一次 `A/B`（多一条冗余项）。
 */
@Composable
private fun ScopeRow(node: ScopeRowData, checked: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(start = 4.dp + 16.dp * node.depth, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Icon(
            Icons.Default.Folder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            node.name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            "${node.count} 个",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
