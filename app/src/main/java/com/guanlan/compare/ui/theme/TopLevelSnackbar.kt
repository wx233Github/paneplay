package com.guanlan.compare.ui.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 窗口级顶层通知（账本 UI-21）：基准 `.snackbar z-index:40` 高于弹层 31，
 * Dialog/ModalBottomSheet 是独立窗口会盖住 Scaffold 内的 SnackbarHost。
 *
 * 视觉规格与页面内 Snackbar 一致：M3 默认下 maxWidth 约 600dp 且宽度只按内容撑，
 * 在窄屏看是「短条浮在屏幕中下部」；这里显式给它**贴屏幕两侧 + 至少 1/2 屏宽**，
 * 靠近底部控制区，读起来像系统级提示而不是页面内小气泡。
 *
 * **进出场**：从底升起、反向落回（[undoTipEnter]/[undoTipExit]，撤销类浮层的唯一运动实现），
 * 横滑仍可甩掉。这里必须自己管退场帧：M3 的 `SnackbarHost` 在 `currentSnackbarData` 为 null 时
 * **什么都不画**（内部 `keys.fastFilterNotNull()` 丢掉 null 项，反编译 1.4.0 核实），
 * 所以最后一条数据要留到退场动画跑完、窗口拆除为止，否则只能得到硬切。
 *
 * @param bottomOffset 底部避让：对比页传工具条胶囊脚位，避免压住胶囊。
 *   必须落在 **Popup 自身的 offset** 上、不能写成内容内部的 padding——Popup 窗口按内容尺寸量，
 *   内容带内边距时窗口会把那片空白也盖住，变成吞触摸的死区（真机现象：提示在屏时工具条点不动）。
 */
/**
 * 发一条贴底提示，**先把上一条顶掉**。
 *
 * 为什么不直接用 `showSnackbar`：M3 的 `SnackbarHostState` 是**排队**的 —— 上一条走完才轮到下一条，
 * 于是「收藏 → 再取消收藏」会看到第二条**等**第一条（用户报障）。贴底提示是"当前状态的一句话"，
 * 旧的那句已经过期，顶掉比排队更对。
 */
internal suspend fun androidx.compose.material3.SnackbarHostState.showReplacing(
    message: String,
    duration: androidx.compose.material3.SnackbarDuration =
        androidx.compose.material3.SnackbarDuration.Short,
) {
    currentSnackbarData?.dismiss()
    showSnackbar(message, duration = duration)
}

/**
 * 带动作的「顶掉上一条」提示（删除撤销用）：同样先 `dismiss` 掉在显示的那条。
 *
 * 为什么单独一个：动作型提示要传 `actionLabel` + `Indefinite`，与 [showReplacing] 的两种用法
 * 混在一起会变成「默认参数满天飞」；两处都还是只调一次 `showSnackbar`，业务侧一律走这两个 helper。
 */
internal suspend fun androidx.compose.material3.SnackbarHostState.showActionReplacing(
    message: String,
    actionLabel: String,
    duration: androidx.compose.material3.SnackbarDuration =
        androidx.compose.material3.SnackbarDuration.Indefinite,
): androidx.compose.material3.SnackbarResult {
    currentSnackbarData?.dismiss()
    return showSnackbar(message = message, actionLabel = actionLabel, duration = duration)
}

@Composable
fun TopLevelSnackbarHost(hostState: SnackbarHostState, bottomOffset: Dp = 24.dp) {
    val snackbarData = hostState.currentSnackbarData
    val visibleState = rememberUndoTipVisible(snackbarData != null)
    // 退场帧要照原样再画一次（见类文档）。用普通字段而非 mutableStateOf：本组件每帧都会读到
    // 上游的 currentSnackbarData，重组由它驱动，这里再写一次状态只会在组合期造成反向失效。
    val last = remember { LastSnackbar() }
    if (snackbarData != null) last.data = snackbarData
    val shown = snackbarData ?: last.data
    // 横滑位移按**显示中**这条数据记（退场帧沿用同一实例）：
    // 甩掉时不能把位移重置成 0，否则退场那一下会先横向跳回去。
    var dragX by remember(shown) { mutableFloatStateOf(0f) }
    // pointerInput 的 block 不随重组重启，块内读外部状态一律走 rememberUpdatedState
    // （否则退场期仍会读到旧的非空数据，把已消费的提示再收一次）。
    val liveData by rememberUpdatedState(snackbarData)
    if (shown == null || !visibleState.needsUndoTipHost()) return
    val liftPx = with(LocalDensity.current) { bottomOffset.roundToPx() }
    // 贴底 + 左右留白：Popup 内先按至少半个屏宽铺开，SnackbarHost 再在其内定位
    val minWidth = LocalConfiguration.current.screenWidthDp / 2
    Popup(alignment = Alignment.BottomCenter, offset = IntOffset(0, -liftPx)) {
        AnimatedVisibility(
            visibleState = visibleState,
            enter = undoTipEnter(),
            exit = undoTipExit(),
            modifier = Modifier
                .widthIn(min = minWidth.dp)
                .padding(horizontal = 16.dp)
                .offset { IntOffset(dragX.roundToInt(), 0) }
                .pointerInput(shown) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, amount ->
                            // 退场期不再跟手：数据已消费，拖着也不会再收一次
                            if (liveData == null) return@detectHorizontalDragGestures
                            change.consume()
                            dragX += amount
                        },
                        onDragEnd = {
                            val data = liveData
                            if (data == null) return@detectHorizontalDragGestures
                            if (abs(dragX) >= 96f) data.dismiss() else dragX = 0f
                        },
                        onDragCancel = { if (liveData != null) dragX = 0f },
                    )
                },
        ) {
            if (snackbarData != null) {
                SnackbarHost(hostState) { data -> TopLevelSnackbarVisual(data) }
            } else {
                // 退场帧：过期的数据其 continuation 已完成 → performAction/dismiss 都是空操作，
                // 故这一帧的「撤销」点了不会重复回调（不像面板反馈行会凭空冒出新提示）。
                shown?.let { TopLevelSnackbarVisual(it) }
            }
        }
    }
}

/** 保留最后一条已消费的数据，供退场帧复用（非状态：重组由 `currentSnackbarData` 驱动）。 */
private class LastSnackbar {
    var data: SnackbarData? = null
}

/**
 * 提示视觉：顶层 Snackbar、恢复气泡、设置页 `SnackbarHost` **共用同一套语言**——
 * 底 `primaryContainer` + 字 `onPrimaryContainer` + 动作 `primary`，与行内「撤销占位条」同色系，
 * 一眼能认出是「撤销/恢复类」提示。
 *
 * **不再用 `inverseSurface`**：浅色主题下它是近黑大块，撞项目「禁止巨大黑色胶囊」的既有禁令；
 * 高度由 M3 `Snackbar` 单行 48dp 决定，故文案须保持一行（超长文案会换行并把高度顶到 68dp）。
 */
@Composable
internal fun TopLevelSnackbarVisual(snackbarData: SnackbarData) {
    Snackbar(
        snackbarData = snackbarData,
        shape = MaterialTheme.shapes.small,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        actionColor = MaterialTheme.colorScheme.primary,
    )
}
