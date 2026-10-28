package com.guanlan.compare.feature.home

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.guanlan.compare.media.library.LibraryVideo
import com.guanlan.compare.navigation.predictivePageBack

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
    /** 「返回预测」开关：开启时返回走跟手预览（与设置页二级页同一套变换），关闭时退回普通返回。 */
    predictiveBackEnabled: Boolean,
    /**
     * 底部为底栏让出的高度（停靠档 = `BottomBarHeight`，玻璃档 = `FloatingBarReserve`）。
     *
     * ⚠ 这一页是**根层整窗 Surface**：不给自己留这条缝，它会把首页底栏整条盖住
     * （真机 2026-10-28 报「进入显示范围/管理文件夹没有底栏了」）。口径与设置页同一份。
     */
    contentBottomInset: androidx.compose.ui.unit.Dp = 0.dp,
    onDismiss: () -> Unit,
) {
    // ⚠ 整页覆盖层必须自己吃掉系统返回：不注册的话这一发会落到 Activity 的默认处理 → 回桌面
    //（真机报障；与视频信息独立页是同一个遗漏，已全仓扫过：整页覆盖层只此一处漏）
    // 开了「返回预测」时交给下面的 PredictiveBackHandler，两条按开关互斥。
    BackHandler(enabled = !predictiveBackEnabled) { onDismiss() }
    // 与设置页二级页**同一套**离场变换与补间（用户指出过「返回效果和设置页的不一样」）
    // ⚠ 初值必须是 1f（已在屏外）：原先写 0f，首帧先按「已就位」画出来，`LaunchedEffect` 再把它跳成 1
    //   → 用户看到「进入时闪一下」。进场补间随后把它补到 0。
    val backProgress = remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    val backFling = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val backDeviceCorner = com.guanlan.compare.navigation.rememberDeviceCornerRadiusDp()
    // **进入动画**：这一页原先是 `folderScopeSheet?.let { ... }` 硬出现（用户报「进入没有动画」）。
    // 复用同一个进度：进场时把它从 1 补到 0（= 从右侧滑入到位），与返回手势/补间共用一条变换，
    // 不另造一套。时长与曲线取 `ENTER_DURATION_MS` / `enterInterpolator()`（与设置页二级页进场同源）。
    var backCommitAnimating by remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        backFling.floatValue = 0f
        com.guanlan.compare.navigation.animatePredictiveBack(
            backProgress, backFling, 0f, entering = true,
        )
    }
    PredictiveBackHandler(enabled = predictiveBackEnabled) { events ->
        if (backCommitAnimating) {
            // 提交补间进行中：吞掉这一发（连按两次返回 = 想退两层）
            events.collect { }
            return@PredictiveBackHandler
        }
        // 告诉下层（设置页）：第 3 层正在返回
        com.guanlan.compare.navigation.OverlayBackBackdrop.begin(3, 1, backProgress, backFling)
        com.guanlan.compare.diagnostics.RuntimeLog.log("back:scope-gesture begin depth=3")
        // 打断起步：从当前实际位移续上
        val from0 = com.guanlan.compare.navigation.PredictiveBackMotion.interruptStart(
            backProgress.floatValue, backFling.floatValue,
        )
        backFling.floatValue = 0f
        backProgress.floatValue = from0
        try {
            events.collect {
                backProgress.floatValue = com.guanlan.compare.navigation.PredictiveBackMotion
                    .applyGestureProgress(from0, it.progress)
                com.guanlan.compare.navigation.logGestureProgress(
                    "scope", backProgress.floatValue,
                )
            }
            backCommitAnimating = true
            com.guanlan.compare.navigation.animatePredictiveBack(backProgress, backFling, 1f) {
                backCommitAnimating = false
                com.guanlan.compare.navigation.OverlayBackBackdrop.end()
                onDismiss()
            }
        } catch (e: java.util.concurrent.CancellationException) {
            com.guanlan.compare.navigation.animatePredictiveBack(backProgress, backFling, 0f) {
                backCommitAnimating = false
                com.guanlan.compare.navigation.OverlayBackBackdrop.end()
            }
        }
    }

    val tree = remember(videos) { LibraryFolderTree.build(videos) }
    // 平铺成带缩进的单列：勾选列表不需要展开/折叠（要么全列出来，要么先折叠再勾一层）
    // **复用树形目录的结构**（用户 2026-10 要求）：箭头管展开/折叠，行的其余部分管勾选。
    var expanded by remember { mutableStateOf(emptySet<String>()) }
    val rows = remember(tree, expanded) { visibleNodes(tree, expanded) }

    // **子界面形态**（2026-10 用户要求：照参考实现做成子页，不再是底部弹层）：
    // 整页 + 顶栏标题 + 左上角返回，与设置页的二级页同形。状态与回调仍由宿主持有，
    // 所以这次只换了呈现，没有动接线。
    Surface(
        Modifier.fillMaxSize()
            .padding(bottom = contentBottomInset)
            .predictivePageBack(backProgress, backFling, backDeviceCorner),
        color = MaterialTheme.colorScheme.background,
    ) {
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
                // 与视频库树形页**同一套内边距**（用户要求）：不再自己加 20dp 横向内缩，
                // 行的对齐靠 `TreeFolderRow` 内的 4dp + 16dp×层级（两页逐像素同形）。
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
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
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                contentPadding = libraryContentPadding(0.dp),
            ) {
                items(rows.size, key = { rows[it].path }) { index ->
                    val node = rows[index]
                    // 勾选判据与 [LibraryScope.matches] 同源（勾了父目录，子目录行也显示为已勾）
                    val checked = selected.any {
                        LibraryScope.matches(node.path, it) || LibraryScope.matches(it, node.path)
                    }
                    val toggle: () -> Unit = {
                        onSelectionChange(
                            if (node.path in selected) selected - node.path else selected + node.path,
                        )
                    }
                    TreeFolderRow(
                        node = node,
                        expanded = node.path in expanded,
                        onClick = toggle,
                        onArrowClick = {
                            expanded = if (node.path in expanded) expanded - node.path
                            else expanded + node.path
                        },
                        // 勾选框约束成与右侧文字同高（20dp）：M3 默认最小触控尺寸会把行撑高，
                        // 于是范围页的行距看起来与树形页不一致（用户报障）。
                        trailing = {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { toggle() },
                                modifier = Modifier.size(20.dp),
                            )
                        },
                    )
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
