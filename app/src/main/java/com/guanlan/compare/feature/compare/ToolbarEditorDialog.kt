package com.guanlan.compare.feature.compare

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

/** 功能项在编辑器里的图标——与真工具栏同一套，免得"编辑器里认得出、上工具栏认不出"。 */
internal fun ToolbarItem.icon(): ImageVector = when (this) {
    ToolbarItem.PLAY_ALL -> Icons.Default.PlayArrow
    ToolbarItem.SCOPE -> Icons.AutoMirrored.Filled.CallMerge
    ToolbarItem.SYNC_RESTORE -> Icons.Default.Sync
    ToolbarItem.AUTO_REPLAY -> Icons.Default.Replay
    ToolbarItem.VOLUME -> Icons.AutoMirrored.Filled.VolumeUp
    ToolbarItem.BRIGHTNESS -> Icons.Default.BrightnessMedium
    ToolbarItem.ORIENTATION -> Icons.Default.ScreenRotation
    ToolbarItem.CONTROL -> Icons.Default.Tune
    ToolbarItem.INSPECT -> Icons.Default.Visibility
    ToolbarItem.LAYOUT -> Icons.Default.GridView
}

// 36dp：6 个滚动格 + 2 个固定槽在一排 390dp 上排得下（实测 44dp 时一排只排下 4~5 个，
// 达不到「一排 6 个」）。320dp 窄屏会在第 5 个换行——这是物理宽度决定的，不是配置问题。
/**
 * 拖动过程中的少量可变量。
 *
 * 刻意用普通类而非 `mutableStateOf`：这些值只在手势回调里读写，进快照只会白白触发重组。
 */
private class DragTracker {
    /** 正在被拖的功能项。 */
    var item: ToolbarItem? = null

    /** 手指当前的屏幕坐标（松手时判固定槽命中用）。 */
    var rootAt: Offset = Offset.Zero
}

/** 一格只读一次、只在回调里用的容器（**刻意不进快照态**）。 */
private class OffsetHolder {
    var value: Offset = Offset.Zero
}

/** 同上，装一个功能项引用。 */
private class ItemHolder {
    var value: ToolbarItem? = null
}

/** 一排最多几个（用户拍板：一排 6 个，多了换行）。 */
private const val PER_ROW_MAX = 6

/** 格子间距。可选项区与保存区必须用同一个值，否则两处观感不一致。 */
private val GAP = 4.dp

/**
 * 保存区：可拖动排序的功能格。
 *
 * 为什么不用「每格挂一个 pointerInput + 松手才归位」：
 *  ① 拖动过程中其他格子**不会让位**，用户看不出会落到哪（真机报障）；
 *  ② 每格的 pointerInput 在列表重排时被反复重建，**拖过一次就再也拖不动**（真机报障）。
 * 改用业界通行做法（Nutrient 的 drag-to-reorder、StackOverflow 高赞答案）：
 * **手势挂在容器上**，拖到哪一格就**立即 swap 列表**，靠 `Modifier.animateItem()`
 * 让其他格子滑开让位；位移用 `positionChange()` **累加**，并在槽位变化时把差值反向补掉，
 * 否则格子换了槽位会整体跳一格（这是该实现最容易错的一处）。
 *
 * 高度显式算出来再 `animateDpAsState`：🚫 不用 `animateContentSize`——
 * 换行时 wrap-content 高度与内部重排互相反馈会持续闪烁。
 */
@Composable
private fun SaveArea(
    items: List<ToolbarItem>,
    onDragStart: (ToolbarItem) -> Unit,
    onDragMoved: (Offset) -> Unit,
    onMove: (ToolbarItem, Int) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    onRemove: (ToolbarItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val cellPx = with(density) { CELL.toPx() }
    val gapPx = with(density) { GAP.toPx() }
    val stepPx = cellPx + gapPx

    // 一排几个**按实测宽度算**：格子是固定尺寸（要的是稳定触控目标），
    // 用 GridCells.Fixed(6) 硬写会在窄屏把列宽压到小于格子 → 格子互相挤爆。
    // 只在宽度真的变了才写（收敛，不会形成测量↔重组回环）。
    var gridWidth by remember { mutableStateOf(0f) }
    val perRow = if (gridWidth <= 0f) PER_ROW_MAX
    else ((gridWidth + gapPx) / stepPx).toInt().coerceIn(1, PER_ROW_MAX)

    val rows = ((items.size + perRow - 1) / perRow).coerceAtLeast(1)
    // 行数变化是**瞬时**的，不做逐帧高度动画：
    // `animateDpAsState` 每帧改一次 Dp → 整个 SaveArea 每帧重组 → LazyGrid 每帧重测量，
    // 一行↔两行切换时就是用户看到的掉帧（报障两次）。行数只在增删功能时变，
    // 为这点过渡让全页每帧重组不划算。
    val height = CELL * rows + GAP * (rows - 1)

    var dragging by remember { mutableStateOf<ToolbarItem?>(null) }
    var dragDelta by remember { mutableStateOf(Offset.Zero) }
    val origin = remember { OffsetHolder() }

    // ⚠️ pointerInput 的 block 只在 key 变化时重启，**捕获的变量会一直是旧的**；而拖动期间
    // 绝不能重启（会中断手势）。所以用 rememberUpdatedState 读最新值 —— 这正是色相滑杆
    // 「切换主色调后拖不动」的同一条坑。
    val latestItems by rememberUpdatedState(items)
    // perRow 会随宽度变化，而 pointerInput 的 block 不重启 → 必须读最新值
    val latestPerRow by rememberUpdatedState(perRow)
    val latestOnMove by rememberUpdatedState(onMove)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragMoved by rememberUpdatedState(onDragMoved)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val latestOnDragCancel by rememberUpdatedState(onDragCancel)
    val draggingRef = remember { ItemHolder() }

    /** 上一次事件的指针位置——用绝对坐标自己算位移（见 [onDrag] 里的说明）。 */
    val lastPointer = remember { OffsetHolder() }

    // 均匀网格：不必测量每格，按尺寸直接算下标与格子左上角（换行也成立）
    fun indexAt(position: Offset, size: Int, columns: Int): Int {
        val col = (position.x / stepPx).toInt().coerceIn(0, columns - 1)
        val row = (position.y / stepPx).toInt().coerceAtLeast(0)
        return (row * columns + col).coerceIn(0, (size - 1).coerceAtLeast(0))
    }

    fun cellTopLeft(index: Int, columns: Int): Offset =
        Offset((index % columns) * stepPx, (index / columns) * stepPx)

    LazyVerticalGrid(
        columns = GridCells.Fixed(perRow),
        state = rememberLazyGridState(),
        userScrollEnabled = false,
        horizontalArrangement = Arrangement.spacedBy(GAP),
        verticalArrangement = Arrangement.spacedBy(GAP),
        modifier = modifier
            .height(height)
            // 只记原点供「换算到屏幕坐标」用，写的是**非快照**容器 → 不触发重组
            .onGloballyPositioned {
                origin.value = it.boundsInRoot().topLeft
                val w = it.size.width.toFloat()
                if (w != gridWidth) gridWidth = w
            }
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { at ->
                        val list = latestItems
                        list.getOrNull(indexAt(at, list.size, latestPerRow))?.let { item ->
                            draggingRef.value = item
                            dragging = item
                            dragDelta = Offset.Zero
                            lastPointer.value = at
                            latestOnDragStart(item)
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val item = draggingRef.value ?: return@detectDragGesturesAfterLongPress
                        val list = latestItems
                        val from = list.indexOf(item)
                        if (from < 0) return@detectDragGesturesAfterLongPress
                        val pointer = change.position
                        // ⚠️ 位移**必须自己用绝对坐标差分**，不能用 onDrag 的第二个参数
                        // （= change.positionChange()）：在本版本实测它恒为 0，而表现恰好是
                        // 「其他格子实时让位（那用的是绝对坐标）、被拖的格子却停在原地」
                        // —— 因为每次换位的补偿项 -Δ槽位 精确抵消了槽位移动，
                        // 视觉位置 = 槽位 + 累积位移 恒等于初始位置。绝对坐标是可靠的。
                        val step = pointer - lastPointer.value
                        lastPointer.value = pointer
                        latestOnDragMoved(origin.value + pointer)
                        val columns = latestPerRow
                        val to = indexAt(pointer, list.size, columns)
                        if (to == from) {
                            dragDelta += step
                        } else {
                            // 槽位从 from 挪到了 to：把这段位置差从累积位移里扣掉，视觉上才不跳
                            dragDelta += step - (cellTopLeft(to, columns) - cellTopLeft(from, columns))
                            latestOnMove(item, to)
                        }
                    },
                    onDragEnd = {
                        draggingRef.value = null
                        dragging = null
                        dragDelta = Offset.Zero
                        latestOnDragEnd()
                    },
                    onDragCancel = {
                        draggingRef.value = null
                        dragging = null
                        dragDelta = Offset.Zero
                        latestOnDragCancel()
                    },
                )
            },
    ) {
        itemsIndexed(items, key = { _, item -> item }) { _, item ->
            EditorCell(
                item = item,
                showRemove = true,
                onRemove = { onRemove(item) },
                dragging = dragging == item,
                dragDelta = if (dragging == item) dragDelta else Offset.Zero,
                // 让**其他**格子滑开让位——只有 Lazy 布局提供 animateItem。
                // ⚠️ 被拖的那一格绝不能加：animateItem 会把槽位变化做成一段动画，
                // 而我同时用 dragDelta 把槽位差**瞬时**补掉了 —— 一个慢慢动、一个要求立刻到位，
                // 叠加的结果就是「格子跟不上手指」（用户报障两次）。
                // ⚠️ 位移动画**只在拖动期间**挂：
                //  · 不拖时挂上 → 首次测量（perRow 从默认值收敛）会触发一次排列动画，
                //    用户看到「刚进编辑器它自己排了一次队」（报障）；
                //  · 不拖时挂上 → 增删功能引起的行数变化会同时跑 10 路位移动画，
                //    与高度变化互相拉扯 = 掉帧（报障两次）。
                // 让位只在拖动时需要，所以只在拖动时开。
                modifier = if (dragging == null || dragging == item) {
                    Modifier
                } else {
                    // 只让位、不做淡入淡出：这里不需要淡入淡出，白白多两路动画只会抢帧
                    Modifier.animateItem(
                        fadeInSpec = null,
                        placementSpec = tween(durationMillis = 180),
                        fadeOutSpec = null,
                    )
                },
            )
        }
    }
}

/**
 * 格子边长。**不要为了"一排塞 6 个"把它调小**：用户报障「图标太小、会误触」，
 * 36dp 时误触率明显偏高。44dp 是"一排 5 个"与"点得准"之间的取舍点；
 * 若要回到一排 6 个，把这里改成 40.dp 即可（一排几个是按实测宽度算出来的，不用另改）。
 */
private val CELL = 44.dp

/**
 * 底部工具栏编辑器。
 *
 * 交互（用户拍板）：
 *  · 点「可选项」里的图标 → 追加到滚动区末尾
 *  · 点图标右上角 × → 退回「可选项」
 *  · 点图标本身 → **无动作**（避免误触改配置）
 *  · **长按图标拖动** → 滚动区内调序；拖到左右固定槽 = 钉住
 *  · 固定槽各 1 个、**无文字无箭头**，靠位置与主色调底区分（最左 = 钉左、最右 = 钉右）
 *  · 右上角三个图标键：重置 / 取消 / 确认
 *
 * 为什么拖动用「测量每个格子的屏幕矩形 + 指针落点命中」而不是「按下标算位移」：
 * 滚动区一排最多 6 个、会换行，纯按 x 位移算下标在换行处会算错目标位置。
 * 命中矩形在换行、字阶放大、横屏下都成立。
 *
 * ⚠ 坐标系：`detectDragGesturesAfterLongPress` 给的指针位置是**该格子自己的局部坐标**，
 * 而命中判定要与 [boundsInRoot] 测出的矩形比较，必须先把局部坐标换算到根坐标。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolbarEditorDialog(
    initial: ToolbarConfig,
    onConfirm: (ToolbarConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        ToolbarEditorContent(initial = initial, onConfirm = onConfirm, onDismiss = onDismiss)
    }
}

/**
 * 编辑器内容（不含 [Dialog] 外壳）。
 *
 * 单独抽出来是为了**能离线出图与被测试直接渲染**——`Dialog` 会开独立窗口，
 * `captureRoboImage` 抓测试根节点时抓不到窗口内容。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolbarEditorContent(
    initial: ToolbarConfig,
    onConfirm: (ToolbarConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    var config by remember { mutableStateOf(initial) }

    // 拖动状态分两处：
    //  · 视觉部分（被拖的格子、位移）由 SaveArea 自己持有，那里要重画；
    //  · 这里只留「松手要判什么」所需的两样——固定槽矩形与手指屏幕坐标，**都不进快照**。
    //    测量回调（onGloballyPositioned）里写快照态会形成测量↔重组回环，就是换行闪烁的来源。
    val slotBounds = remember { arrayOfNulls<Rect>(2) }
    val drag = remember { DragTracker() }

    /**
     * 拖动中手指落在哪个固定槽（-1 = 没落上）。
     *
     * 必须有这个反馈：没有它，用户在拖动时完全看不出「拖到左右两端＝固定」这件事，
     * 只能瞎试（用户报障「两边的固定位置不会跟拖动图标联动」）。
     */
    var hoveredSlot by remember { mutableStateOf(-1) }

    /**
     * 松手时只判一件事：有没有落在左右固定槽里。
     *
     * 滚动区内的顺序**在拖动过程中就已实时排好**（见 [SaveArea]），所以这里不再需要
     * 逐格矩形做命中判定——「拖动时不动、松手才归位」那套根本不给用户「其他键让位」的反馈。
     */
    fun settleDrag() {
        val item = drag.item ?: return
        drag.item = null
        hoveredSlot = -1
        config = when {
            slotBounds[0]?.contains(drag.rootAt) == true -> config.pin(item, toLeft = true)
            slotBounds[1]?.contains(drag.rootAt) == true -> config.pin(item, toLeft = false)
            else -> config
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            // ── 标题 + 右上角三个图标键 ───────────────────────────────
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "编辑工具栏",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { config = ToolbarConfig.DEFAULT }) {
                    Icon(Icons.Default.RestartAlt, "重置为默认布局")
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, "取消")
                }
                IconButton(onClick = { onConfirm(config) }) {
                    Icon(Icons.Default.Check, "确认")
                }
            }

            Spacer(Modifier.height(12.dp))

            // ── 可选项：点一下直接进保存区 ─────────────────────────────
            Text("可选项", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            // 空态与「至少有一项」**必须同高**（都是一行格子）：
            // 原先空态是一句文案、有一项时是 44dp 的格子行，首个功能进来时文案被挤走、
            // 整页跟着跳一下（用户报障）。两者放进同一个 heightIn(min = CELL) 的容器即可。
            Box(
                Modifier.fillMaxWidth().heightIn(min = CELL),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (config.available.isEmpty()) {
                    Text(
                        "全部功能都在工具栏上",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    // 去掉 animateContentSize：它逐帧改高度，是跳动的另一半来源
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        maxItemsInEachRow = 6,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        config.available.forEach { item ->
                            EditorCell(
                                item = item,
                                onClick = { config = config.appendToScrolling(item) },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // ── 最终保存样式：左固定 ┆ 滚动区（可拖动）┆ 右固定 ──────────
            Text("最终保存样式", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Top,
            ) {
                PinSlot(
                    item = config.pinnedLeft,
                    highlighted = hoveredSlot == 0,
                    onClear = { config = config.hide(it) },
                    onBounds = { slotBounds[0] = it },
                )

                SaveArea(
                    items = config.scrolling,
                    modifier = Modifier.weight(1f),
                    onDragStart = { item -> drag.item = item },
                    onDragMoved = { rootAt ->
                        drag.rootAt = rootAt
                        hoveredSlot = when {
                            slotBounds[0]?.contains(rootAt) == true -> 0
                            slotBounds[1]?.contains(rootAt) == true -> 1
                            else -> -1
                        }
                    },
                    onMove = { item, index -> config = config.moveInScrolling(item, index) },
                    onRemove = { config = config.hide(it) },
                    onDragEnd = { settleDrag() },
                    onDragCancel = { drag.item = null; hoveredSlot = -1 },
                )

                PinSlot(
                    item = config.pinnedRight,
                    highlighted = hoveredSlot == 1,
                    onClear = { config = config.hide(it) },
                    onBounds = { slotBounds[1] = it },
                )
            }

        }
    }
}

/** 固定槽：主色调底、无文字无箭头（用户拍板）。空格子显示虚线提示。 */
@Composable
private fun PinSlot(
    item: ToolbarItem?,
    onClear: (ToolbarItem) -> Unit,
    onBounds: (Rect) -> Unit,
    highlighted: Boolean = false,
) {
    val filled = item != null
    Box(
        Modifier
            .size(CELL)
            // 被拖到头上时放大一点 + 描主色边：这是「松手就会固定到这里」的唯一提示
            .graphicsLayer {
                scaleX = if (highlighted) 1.15f else 1f
                scaleY = if (highlighted) 1.15f else 1f
            }
            .clip(RoundedCornerShape(12.dp))
            .then(
                when {
                    highlighted -> Modifier
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                    filled -> Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                    else -> Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                },
            )
            .onGloballyPositioned { onBounds(it.boundsInRoot()) },
        contentAlignment = Alignment.Center,
    ) {
        if (item == null) {
            Text(
                "+",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Icon(
                item.icon(),
                item.label,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            RemoveBadge(label = item.label, onClick = { onClear(item) })
        }
    }
}

/** 编辑器里的一格：图标 + 右上角 ×。 */
@Composable
private fun EditorCell(
    item: ToolbarItem,
    onClick: (() -> Unit)? = null,
    showRemove: Boolean = false,
    onRemove: (() -> Unit)? = null,
    dragging: Boolean = false,
    dragDelta: Offset = Offset.Zero,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(CELL)
            // 被拖的那一格必须画在邻居之上，否则换行后会被下一行的格子盖住
            .zIndex(if (dragging) 1f else 0f)
            // 位移用 offset（**布局阶段**生效）而不是只改 graphicsLayer 的平移：
            // 布局位移对任何测量/裁剪都成立，也更容易被观察到；缩放与阴影仍走绘制层。
            .offset {
                IntOffset(dragDelta.x.roundToInt(), dragDelta.y.roundToInt())
            }
            .graphicsLayer {
                scaleX = if (dragging) 1.1f else 1f
                scaleY = if (dragging) 1.1f else 1f
                // 阴影必须带**圆角外形**：不设 shape 时投影按矩形图层外框算，
                // 四个角就冒出方块阴影，看着像图标变成了正方形（用户报障）。
                shape = RoundedCornerShape(12.dp)
                clip = false
                shadowElevation = if (dragging) 12f else 0f
            }
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (dragging) MaterialTheme.colorScheme.surfaceContainerHighest
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            .then(
                if (onClick != null) {
                    Modifier.pointerInput(item) { detectTapGestures { onClick() } }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(item.icon(), item.label, modifier = Modifier.size(24.dp))
        if (showRemove && onRemove != null) RemoveBadge(label = item.label, onClick = onRemove)
    }
}

/** 右上角的小 ×。用独立的 pointerInput 而不是 clickable：与所在格子的拖动/点击互不抢事件。 */
@Composable
private fun BoxScope.RemoveBadge(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .align(Alignment.TopEnd)
            .size(16.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .pointerInput(Unit) { detectTapGestures { onClick() } },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.Close, "移出$label", modifier = Modifier.size(10.dp))
    }
}
