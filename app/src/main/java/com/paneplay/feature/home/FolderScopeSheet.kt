package com.paneplay.feature.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.paneplay.media.library.LibraryVideo

/**
 * 「显示范围 / 管理文件夹」的整页请求：数据与回调由**宿主**（`MainActivity`）持有，
 * 首页只负责把它当设置页之上的一层渲染（这样底页、压暗、离场变换、底栏采样都在同一容器里）。
 */
data class FolderScopeRequest(
    val kind: FolderScopeKind,
    val videos: List<LibraryVideo>,
    val selected: Set<String>,
    val onSelectionChange: (Set<String>) -> Unit,
)

/** 勾选语义：白名单（只显示这些）还是黑名单（排除这些）。 */
enum class FolderScopeKind(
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
 * 目录白/黑名单的整页子页（设置 → 媒体库 → 显示范围 / 管理文件夹）。
 *
 * ## 呈现
 * 与设置页的二级页**同形**：整窗 Surface + 顶栏「← + 标题」，由 [PredictivePageBackHost] 承担
 * 返回手势（本页**不再自己注册**返回处理器，也不自己做离场变换）。
 *
 * 表面必须铺满整窗：页面级预测返回的离场层就是"这一整张页"，留出底栏高度的 padding 会让
 * 返回时移动的只是"一块停在底栏上方的圆角卡片"（真机 2026-10-28 明确指出）。
 * 底栏由宿主画在页面**之上**；内容给底栏让位靠 [contentBottomInset] 落到列表的滚动内边距。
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
    /**
     * 内容底部为底栏让出的高度（停靠档 = `BottomBarHeight`，玻璃档 = `FloatingBarReserve`）。
     *
     * 只加进**列表的滚动内边距**，不要加在外层 Surface 上：外层会把整页截短，
     * 返回动效就只剩一块卡片在动（见上）。
     */
    contentBottomInset: androidx.compose.ui.unit.Dp = 0.dp,
    /** 顶栏 ←：交给宿主播完滑出再关（宿主注入，直接置空会丢掉离场动画）。 */
    onCloseAnimated: () -> Unit,
    /**
     * 说一句话给用户（当前只用于「这个目录已被上级包含」）。
     *
     * 界面里已有自己的提示宿主（`TopLevelSnackbarHost`），宿主注入比在这里另建一个更省事，
     * 也不会多出一条压住底栏的提示。
     */
    onHint: (String) -> Unit,
) {
    val tree = remember(videos) { LibraryFolderTree.build(videos) }
    // 平铺成带缩进的单列：勾选列表不需要展开/折叠（要么全列出来，要么先折叠再勾一层）
    // **复用树形目录的结构**（用户 2026-10 要求）：箭头管展开/折叠，行的其余部分管勾选。
    var expanded by remember { mutableStateOf(emptySet<String>()) }
    val rows = remember(tree, expanded) { visibleNodes(tree, expanded) }
    // 有子目录的节点（「展开全部 / 折叠全部」的作用对象）：叶子节点展开没有意义。
    val expandable = remember(tree) { tree.filter { it.children.isNotEmpty() }.map { it.path }.toSet() }
    // 整棵树的所有目录路径：勾父目录时用它求「整棵子树」，从而一次清干净。
    // 注意：tree 只有**根节点**，子孙挂在 children 上 —— 直接用 tree.map{it.path} 会漏掉子目录，
    // 于是「父目录清掉整棵子树」会在子目录被勾时失效（门 FolderScopePageLayoutTest 抓到过）。
    val allPaths = remember(tree) { LibraryFolderTree.allPaths(tree).toSet() }
    val allExpanded = expandable.isNotEmpty() && expanded.containsAll(expandable)

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            TopAppBar(
                title = { Text(kind.title) },
                navigationIcon = {
                    IconButton(onClick = onCloseAnimated) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
                actions = {
                    // 清除 = 顶栏右侧的纯图标 ✕（用户 2026-10 定）：只在有勾选时出现。
                    // 顶栏高度固定，故它的出现/消失不改变「页头到列表首行」的距离 —— 见下方说明行。
                    // 用 FilledTonalIconButton 而不是裸 IconButton：裸图标与顶栏文字同色同重，
                    // 读起来像装饰（用户 2026-10-30：「清理按键不显眼」）。带上 tonal 底色后
                    // 它才是一个看得出来的按键；仍不带文字，符合「✕ 纯图标」的口径。
                    if (selected.isNotEmpty()) {
                        FilledTonalIconButton(
                            onClick = { onSelectionChange(emptySet()) },
                            modifier = Modifier.padding(end = 8.dp),
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "清除勾选",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                },
            )
            Column(
                // 与视频库树形页**同一套内边距**（用户要求）：横向留白一律走
                // `libraryContentPadding` 与 [LibraryContentHorizontalPadding]，行内只留缩进。
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                // 说明：**常驻 + 至少两行**的空间。文案不随勾选变，所以页头高度也不会变 ——
                // 之前提示行勾选后消失，整个列表会向上跳一行（用户 2026-10 报障）。
                // 不设 `maxLines`：文案本身是常量，截断只会在 200% 字阶把「一个都不勾 = 不限范围」吃掉。
                Text(
                    kind.hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = LibraryContentHorizontalPadding,
                            end = LibraryContentHorizontalPadding,
                            top = 8.dp,
                            bottom = 8.dp,
                        ),
                )
                // 状态条带（S4）：通栏底色把「当前范围」与「折叠」收在一条线上，勾选只换字不换高。
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .padding(start = LibraryContentHorizontalPadding, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (selected.isEmpty()) "当前：${kind.emptySummary}" else "已选 ${selected.size} 个目录",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (expandable.isNotEmpty()) {
                            TextButton(
                                onClick = { expanded = if (allExpanded) emptySet() else expandable },
                            ) {
                                Text(if (allExpanded) "折叠全部" else "展开全部")
                            }
                        }
                    }
                }
                if (rows.isEmpty()) {
                    // 空态：库里一个视频都没有时，勾选列表是空的 —— 不说一句会像"页面没加载出来"。
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(LibraryContentHorizontalPadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "媒体库里还没有视频，导入后这里会出现可选目录。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    LazyColumn(
                        Modifier.fillMaxWidth().weight(1f),
                        contentPadding = libraryContentPadding(contentBottomInset),
                    ) {
                        items(rows.size, key = { rows[it].path }) { index ->
                            val node = rows[index]
                            val expandToggle: () -> Unit = {
                                expanded = if (node.path in expanded) expanded - node.path
                                else expanded + node.path
                            }
                            // 三态与点击判据同源（[FolderScopeSelection]）：自己勾了 = 实勾，
                            // 被上级捎带勾上 = 半选，都没勾 = 空。原来两套判据不一致，父目录永远点不掉。
                            val state = FolderScopeSelection.stateOf(node.path, selected, allPaths)
                            val toggle: () -> Unit = {
                                if (state == FolderScopeCheckState.INHERITED) {
                                    // 半选的勾选框点了没有"状态可切"：把原因说出来，而不是让它静默不动。
                                    onHint("「${node.name}」已包含在上级勾选的目录里，要取消请先取消上级目录。")
                                } else {
                                    onSelectionChange(
                                        FolderScopeSelection.toggle(node.path, selected, allPaths),
                                    )
                                }
                            }
                            TreeFolderRow(
                                node = node,
                                expanded = node.path in expanded,
                                // 用户 2026-10-30：**只有勾选框负责勾选**，整行（含箭头）负责展开/收起。
                                onClick = expandToggle,
                                onArrowClick = expandToggle,
                                // 副标题：目录里有几个视频（含子目录）+ 几个直接子目录 —— 勾选前先知道
                                // 「这个目录里到底有多少东西」，否则只能靠猜（用户 2026-10 评审意见）。
                                subtitle = buildString {
                                    append("${node.totalCount} 个视频")
                                    if (node.children.isNotEmpty()) {
                                        append(" · ${node.children.size} 个子目录")
                                    }
                                },
                                // 勾选框约束成与右侧文字同高（20dp）：M3 默认最小触控尺寸会把行撑高，
                                // 于是范围页的行距看起来与树形页不一致（用户报障）。
                                trailing = {
                                    TriStateCheckbox(
                                        state = when (state) {
                                            FolderScopeCheckState.ON -> ToggleableState.On
                                            FolderScopeCheckState.INHERITED -> ToggleableState.Indeterminate
                                            FolderScopeCheckState.PARTIAL -> ToggleableState.Indeterminate
                                            FolderScopeCheckState.OFF -> ToggleableState.Off
                                        },
                                        onClick = toggle,
                                        // 被上级包含的行「置灰」：半选 + 降透明度，读起来是"不可单独改"，
                                        // 而不是"可以点但点了没反应"（用户 2026-10-30 选了方案二）。
                                        modifier = Modifier
                                            .size(20.dp)
                                            .alpha(if (state == FolderScopeCheckState.INHERITED) 0.38f else 1f),
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 按展开态平铺：只把 [expanded] 里的节点的子层列出来（范围页要的是树形结构，不是一次全摊开）。 */
private fun visibleNodes(
    nodes: List<FolderTreeNode>,
    expanded: Set<String>,
): List<FolderTreeNode> = buildList {
    nodes.forEach { node ->
        add(node)
        if (node.path in expanded) addAll(visibleNodes(node.children, expanded))
    }
}
