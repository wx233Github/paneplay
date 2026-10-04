package com.guanlan.compare.feature.compare

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.guanlan.compare.ui.theme.UndoTipFadeSpec
import com.guanlan.compare.ui.theme.UndoTipShiftSpec
import com.guanlan.compare.ui.theme.rememberReducedMotion
import kotlin.math.roundToInt

/** 槽位高度（规格 §一 几何表 `rowSlot`）：删除前是原行、删除后是矮条，**前后恒定 48dp**。 */
internal val UndoPlaceholderSlotHeight = 48.dp

/** 矮条体高度（规格 §一 几何表 `placeholderBar`）：在槽位内居中，上下各留 8dp。 */
internal val UndoPlaceholderBarHeight = 32.dp

/** 原行内容向上平移淡出的幅度（规格 §一「上下平移」）。 */
internal val UndoRowLiftOffset = (-8).dp

/** 矮条从下方 10dp 平移就位（等价原型 `.bar { transform: translateY(10px) }`）。 */
internal val UndoBarDropOffset = 10.dp

/** 条底进度线高度。 */
internal val UndoPlaceholderTrackHeight = 2.dp

/** 撤销窗口时长：进度线在 3.5 秒内线性走满；窗口内不显示任何数字读数。 */
internal const val UndoPlaceholderWindowMs = 3_500L

/** 矮条右侧撤销入口文案。 */
private const val UndoPlaceholderUndoLabel = "撤销"

/** 未激活撤销入口的字色透明度（与面板禁用图标同观感）。 */
private const val UndoPlaceholderIdleAlpha = 0.38f

/**
 * 进度线目标值：占位中为 `1f`（进度块线性走满），其余为 `null`（**不显示进度线**）。
 *
 * 减动效时返回 `null`：3.5 秒窗口仍然有效，只是静默——不画进度线，也不提示剩余时间。
 *
 * @param deleted 该行是否已进入删除占位
 * @param reducedMotion 是否处于减动效
 * @return 进度块的目标比例；`null` 表示不组合进度线
 */
internal fun undoPlaceholderProgress(deleted: Boolean, reducedMotion: Boolean): Float? =
    if (deleted && !reducedMotion) 1f else null

/**
 * 行内撤销占位「槽位」：高度恒 [UndoPlaceholderSlotHeight]，内部二选一渲染原行内容或矮占位条。
 *
 * 状态语义（规格 §三）：删除时原行**原地**向上平移 [UndoRowLiftOffset] 并淡出、矮条从下方
 * [UndoBarDropOffset] 平移就位并淡入，两者同时进行、**全程不动高度**；撤销按同一组 spec 原路反向
 * 回放。到点提交删除不在本组件内——那时整行随列表内容消失，本组件不参与高度动画。
 *
 * 命中屏蔽：未激活的矮条**不组合**（`deleted` 为 false 且回放归零后从树里移除），因为 Compose 里
 * `alpha = 0` 或 `clickable(enabled = false)` 的元素仍是语义节点、仍会挡掉下层原行 ✕/✎ 的点击
 * （可点原型踩过 `opacity: 0` 仍参与命中测试的坑）。
 *
 * @param deleted 是否已进入删除占位（true = 显示矮条、原行退出命中）
 * @param placeholderText 矮条内左侧文案（如「已删除循环」「已删除标记」）
 * @param onUndo 3.5 秒窗口内点「撤销」的回调：只做恢复，不触发删除落地
 * @param modifier 作用于槽位外层；高度由本组件按 [UndoPlaceholderSlotHeight] 兜底
 * @param reducedMotion 减动效：位移/透明度一律 `snap()`，且不显示进度线
 * @param content 原行内容，入参 `interactable` 为 false 时必须关掉行内所有点击（✕/✎/跳转等）
 */
@Composable
internal fun UndoPlaceholderSlot(
    deleted: Boolean,
    placeholderText: String,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = rememberReducedMotion(),
    content: @Composable (interactable: Boolean) -> Unit,
) {
    // ⚠ 两个动画必须**无条件**组合：animateFloatAsState 在首次组合时把 target 当起点，
    // 若按 deleted 条件调用，矮条一出现就是终值，没有任何入场过程。
    val shift by animateFloatAsState(
        targetValue = if (deleted) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else UndoTipShiftSpec,
        label = "undoPlaceholderShift",
    )
    val fade by animateFloatAsState(
        targetValue = if (deleted) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else UndoTipFadeSpec,
        label = "undoPlaceholderFade",
    )

    val density = LocalDensity.current
    val liftPx = with(density) { UndoRowLiftOffset.roundToPx() }
    val dropPx = with(density) { UndoBarDropOffset.roundToPx() }
    val barVisible = deleted || shift > 0.001f

    Box(
        modifier = modifier.heightIn(min = UndoPlaceholderSlotHeight),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(0, (liftPx * shift).roundToInt()) }
                .alpha(1f - fade),
        ) {
            content(!deleted)
        }

        if (barVisible) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(0, (dropPx * (1f - shift)).roundToInt()) }
                    .alpha(fade),
                contentAlignment = Alignment.Center,
            ) {
                // 视觉条：32dp，只有底色（primaryContainer）+ 底部进度线
                UndoPlaceholderBar(
                    progress = undoPlaceholderProgress(deleted, reducedMotion),
                    modifier = Modifier.fillMaxWidth(),
                )
                // 命中层：撑满槽位 48dp，保证「撤销」的触控目标 ≥44dp（M3 TextButton 默认 48dp 下限）
                Row(
                    modifier = Modifier.fillMaxWidth().height(UndoPlaceholderSlotHeight),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = placeholderText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 12.dp),
                    )
                    UndoPlaceholderUndoAffordance(enabled = deleted, onUndo = onUndo)
                }
            }
        }
    }
}

/**
 * 矮占位条本体：32dp 高、[androidx.compose.material3.MaterialTheme.shapes] 小圆角、`primaryContainer` 底，
 * 仅承载视觉（底色 + 底部 2dp 进度线）。文案与「撤销」由 [UndoPlaceholderSlot] 的命中层绘制，
 * 以便触控目标突破 32dp 条体高度。
 *
 * @param progress 进度块目标比例（`null` = 不显示进度线，用于减动效）
 * @param modifier 作用于条体；调用方负责宽度
 */
@Composable
internal fun UndoPlaceholderBar(
    progress: Float?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(UndoPlaceholderBarHeight)
            // ⚠ 必须先 clip 再涂底：否则底部 2dp 进度线（直角、贴满宽）会戳出小圆角——
            // 真机实测「超出了圆角范围」（对照原型 .holder 的 overflow:hidden）。
            .clip(MaterialTheme.shapes.small)
            .background(color = MaterialTheme.colorScheme.primaryContainer),
    ) {
        if (progress != null) {
            UndoPlaceholderTrack(
                progress = progress,
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth(),
            )
        }
    }
}

/**
 * 条底进度线：底色为 `primary` 25% alpha（等价原型 `rgba(103,80,164,.25)`），进度块在
 * [UndoPlaceholderWindowMs] 内线性 0→1 走满。
 *
 * ⚠ 这里的 `tween(UndoPlaceholderWindowMs, LinearEasing)` 是**时长表达**（撤销窗口有多长），
 * 不是运动 token：
 * 位移/透明度的运动 token 只在 `ui/theme/Motion.kt`（[UndoTipShiftSpec] / [UndoTipFadeSpec]）。
 *
 * @param progress 目标比例；[Animatable] 从当前值线性走到它
 */
@Composable
private fun UndoPlaceholderTrack(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val fraction = remember { Animatable(0f) }
    LaunchedEffect(progress) {
        fraction.animateTo(
            targetValue = progress,
            animationSpec = tween(
                durationMillis = UndoPlaceholderWindowMs.toInt(),
                easing = LinearEasing,
            ),
        )
    }
    Box(
        modifier = modifier
            .height(UndoPlaceholderTrackHeight)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.value.coerceIn(0f, 1f))
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

/**
 * 矮条内「撤销」入口：激活时是稳定的 M3 [TextButton]，未激活时退化为纯排版文本。
 *
 * 命中面积必须 ≥44dp，而条体只有 32dp —— 所以这里**显式**把按钮撑到槽位高度（48dp）：
 * M3 的最小触控尺寸在 1.4.0 上只扩触控区、不改布局尺寸（实测语义 bounds 仍是 40dp），
 * 靠它自己兜不住「≥44dp」这条判据，也无法被门读到。
 *
 * ⚠ 未激活分支**绝不能**挂 `clickable(enabled = false)`：那仍是命中路径上的节点，会挡掉下层原行的
 * ✕/✎。要彻底不参与命中，只能不挂任何 pointer 修饰符。
 *
 * @param enabled 占位是否处于可撤销状态
 * @param onUndo 点「撤销」的回调
 */
@Composable
private fun UndoPlaceholderUndoAffordance(
    enabled: Boolean,
    onUndo: () -> Unit,
) {
    if (enabled) {
        TextButton(onClick = onUndo, modifier = Modifier.height(UndoPlaceholderSlotHeight)) {
            Text(text = UndoPlaceholderUndoLabel, style = MaterialTheme.typography.labelLarge)
        }
    } else {
        UndoPlaceholderUndoLabelIdle()
    }
}

/** 未激活的「撤销」文案：只有排版，不参与命中（见 [UndoPlaceholderUndoAffordance]）。 */
@Composable
private fun UndoPlaceholderUndoLabelIdle() {
    Text(
        text = UndoPlaceholderUndoLabel,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary.copy(alpha = UndoPlaceholderIdleAlpha),
        modifier = Modifier.padding(horizontal = 12.dp),
    )
}
