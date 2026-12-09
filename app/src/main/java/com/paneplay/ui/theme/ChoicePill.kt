package com.paneplay.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.hypot

/** A 方案波纹时长：mockup 里 620ms 的缓慢扩散（M3 默认约 150–200ms，观感偏「快」）。 */
private const val ChoiceBlockRippleDurationMs = 620

/**
 * 未选中选项底片的透明度乘数。默认 1f（全应用其余处原观感不变）。
 *
 * 用途：面板玻璃档下，未选中的选项底片（`surfaceContainerHighest`）**随材质一起变淡**，
 * 否则一排完全不透明的色块叠在玻璃上，玻璃白做（用户 2026-09-26 真机截图：选项胶囊是
 * 一堆实色块，把玻璃遮死）。
 *
 * **三道约束**（缺一条就会出真机缺陷）：
 * 1. **选中态不乘这个系数**：`primaryContainer` 是「这就是当前选项」的唯一视觉信号，
 *    随材质漂会让选中态在浅色视频上发白、看不出选中。
 * 2. **不得取 0（全透明）**：本组件的 KDoc 已写明理由——纯透明时成排的选项在浅色卡面上
 *    只剩文字，看像「散落的文字」而不是「一组选项」。
 * 3. **不通过覆盖 `ColorScheme` 实现**：那会连带改掉 `Slider` 轨道、`Switch` 未选中态、
 *    `HorizontalDivider` 等 M3 自发取色的控件，令面板内观感与全应用其余处不一致。
 *    本组件只乘**自己显式取的那个底色**，影响面就这一点。
 */
val LocalUnselectedPillAlpha = staticCompositionLocalOf { 1f }

/**
 * 全应用统一的选择器：**独立圆角胶囊、裸排、选中填 `primaryContainer`**（2026-09-11 拍板）。
 *
 * 为什么不用 M3 的 `SingleChoiceSegmentedButtonRow`：
 * - 它把各选项**缝在一起**（共用竖边、内建描边），与项目其余「独立圆角块」的语言不一致；
 * - 内部用 `IntrinsicSize.Min` 做内在测量 + 每子项两趟 measure + 每按钮一个 `Animatable`，
 *   在 1.9G 内存的真机上属已知掉帧疑点；
 * - 选中态只能靠描边/填色区分，项目已拍板「全应用选中态去勾」，它的默认勾图标要额外传 `icon = {}`。
 *
 * 形态（对照参考图选定）：选项高 40dp、`shapes.large` 16dp 圆角、彼此间距 4dp、**无外层槽**；
 * 选中项填 `primaryContainer` + `onPrimaryContainer` 文字。
 *
 * 未选中底片取 `surfaceContainerHighest`——这是**压在卡片上的值**（控制面板、设置页的卡片分组
 * 都是 `surfaceContainerHigh`，两层刚好差一档）。
 * 选项**直接坐在弹出窗体面上**时不要用这个组件：窗体面（`surfaceContainerLowest`）与
 * `Highest` 只差 3~6% 亮度，成排看像一排灰印子。那个场景用
 * [ChoiceBlock]（底片取 `surfaceContainerLowest`，与面板同色、靠选中色与形状区分）。
 *
 * 选中态用容器色而非 `primary` 实心：与工具栏/面板一致（纯主色实心在浅底上过饱和、抢画面）。
 */
@Composable
fun ChoicePillGroup(
    modifier: Modifier = Modifier,
    spacing: Dp = 4.dp,
    /**
     * 各选项均分整排宽度（默认）。**放进横向滚动容器时必须传 false**：
     * 无限宽约束下 `weight` 解析为 0 宽度，选项会缩成看不见的细条。
     */
    distribute: Boolean = true,
    /** `distribute = false` 时每项的最小宽度（成为等宽项的唯一来源）。 */
    itemMinWidth: Dp = 64.dp,
    content: @Composable ChoicePillGroupScope.() -> Unit,
) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChoicePillGroupScope(this, distribute, itemMinWidth).content()
    }
}

/**
 * `ChoicePillGroup` 的作用域：把所在 `Row` 的 `weight` 能力转交给 `ChoicePill`，
 * 让每个选项均分剩余宽度（调用侧不再需要自己写 `Modifier.weight(1f)`）。
 */
class ChoicePillGroupScope internal constructor(
    private val row: RowScope,
    private val distribute: Boolean,
    private val itemMinWidth: Dp,
) {
    @Composable
    fun ChoicePill(
        label: String,
        selected: Boolean,
        onClick: () -> Unit,
        enabled: Boolean = true,
        icon: ImageVector? = null,
        /**
         * 相对权重（默认 1）。传 <1 让该项按比例收窄——**出现/消失动画的唯一正确做法**：
         * 均分行里各项宽度由权重决定，动画权重 = 新项从 0 宽长出来、其余项同步滑移；
         * 而 `AnimatedVisibility(expandHorizontally)` 在这里无效（宽度由 Row 施加，不是自身测量）。
         */
        weightFraction: Float = 1f,
    ) {
        Box(
            (if (distribute) with(row) { Modifier.weight(weightFraction.coerceAtLeast(0.0001f)) } else Modifier)
                .defaultMinSize(minWidth = itemMinWidth)
                .height(40.dp)
                .clip(MaterialTheme.shapes.large)
                // 未选中也要有一层浅色底片（参考图：选项是"浅色块"，选中项在其上填色）——
                // 纯透明的话在浅色卡面上只剩文字，成排看像散落的文字而不是一组选项
                .background(
                    when {
                        !enabled ->
                            MaterialTheme.colorScheme.surfaceContainerHigh
                                .copy(alpha = 0.5f * LocalUnselectedPillAlpha.current)
                        selected -> MaterialTheme.colorScheme.primaryContainer
                        else ->
                            MaterialTheme.colorScheme.surfaceContainerHighest
                                .copy(alpha = LocalUnselectedPillAlpha.current)
                    },
                )
                .clickable(enabled = enabled, onClick = onClick),
            // 刻意不加水平内边距：选中片应撑满该选项的整格（参考图里片比文字宽），
            // 文字由 Box 居中；长标签靠 maxLines=1 + Ellipsis 兜底
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.alpha(if (distribute) weightFraction.coerceIn(0f, 1f) else 1f),
            ) {
                if (icon != null) {
                    Icon(
                        icon,
                        null,
                        tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = when {
                        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                        selected -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = pillLabelWeight(selected),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * 参考图里的「大块选择器」：图标 + 标签的**高块**，只用于设置页（弹窗面/卡片面上）。
 *
 * 与 [ChoicePillGroup] 的差别只有三处：高 44dp（可带图标）、圆角 16dp、底片取
 * `surfaceContainerLowest`——即**与弹窗同色**。之所以不照参考图用「卡上的白块」：本项目的
 * 卡片本身就是浅色（`surfaceContainerHigh`），白块压在浅紫卡上会显出脏蓝头；
 * 同色块则靠选中填色 + 未选中的浅描边区分，在明暗两套主题下都成立。
 *
 * 形态与几何与 [ChoicePillGroup] 同源，只多了 `icon` 与高度差，**几何与交互继续由
 * `ChoicePillGeometryTest` / 设置页出图门覆盖**。
 */
@Composable
fun ChoiceBlockGroup(
    modifier: Modifier = Modifier,
    spacing: Dp = 4.dp,
    /** 放进横向滚动容器时必须传 false（无限宽约束下 weight 恒为 0）。 */
    distribute: Boolean = true,
    itemMinWidth: Dp = 64.dp,
    /**
     * 槽内每个选项的**最小高度**。默认 44dp（M3 最小触控）—— 只有「显示方式」面板传 40dp
     * （照参考更紧凑的观感），其余页面一律走默认值，别在别处改这个数。
     * 收起时用 `heightIn`（不是 `height`）：200% 字阶下固定高度会把标签裁掉半行。
     */
    itemMinHeight: Dp = 44.dp,
    /**
     * 是否由本组件自绘「整条槽」的底（clip + 背景 + 4dp 内边距）。
     * 放进 `ScrollFadeBox` 时必须传 false：渐隐用 `DstOut` 擦除滚动内容，
     * 槽底若也画在滚动层里会被一并擦掉、露出更浅的卡片色，看着像蒙了一层雾。
     * 此时槽底由调用方画在擦除层之外。
     */
    drawSlot: Boolean = true,
    content: @Composable ChoiceBlockGroupScope.() -> Unit,
) {
    // **一整条槽**（参考实现的形态，2026-10 用户要求照它做）：
    // 每个选项各带自己的底片会读成"一排浮块"；一条槽 + 槽内的选中块才读成"一组里选一个"。
    // 槽色取 surfaceContainerHighest，选中块取 surfaceContainerLowest（比槽亮一档，像凸起）。
    val slotModifier = if (drawSlot) {
        modifier
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(4.dp)
    } else {
        modifier
    }
    Box(slotModifier) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChoiceBlockGroupScope(this, distribute, itemMinWidth, itemMinHeight).content()
        }
    }
}

/** [ChoiceBlockGroup] 的作用域：把 `weight` 能力转交给 [ChoiceBlock]。 */
class ChoiceBlockGroupScope internal constructor(
    private val row: RowScope,
    private val distribute: Boolean,
    private val itemMinWidth: Dp,
    private val itemMinHeight: Dp,
) {
    @Composable
    fun ChoiceBlock(
        label: String,
        selected: Boolean,
        onClick: () -> Unit,
        icon: ImageVector? = null,
        weightFraction: Float = 1f,
        /**
         * 不可用（当前模式下这个选项没意义，如树形目录下的「网格」）。
         *
         * 默认 `true`：绝大多数选项永远可用。**不可用时只置灰、不隐藏**（行内控件不得随值出现/消失）。
         * 置灰档取 0.38f，与 `IconButton` 的禁用内容色同一档，全应用一致。
         */
        enabled: Boolean = true,
        /**
         * 收窄选项内部左右留白（外层 8dp→2dp、内层 4dp→0dp）。
         * 仅「主题模式」这类 5 项要在常规字号下挤进一行的场景使用；其余保持默认。
         */
        tightPadding: Boolean = false,
    ) {
        // 整格波纹（2026-12-09 用户三次对齐，照 mockups/ripple-align-options.html 的 A 方案 JS）：
        // 圆心 = 实际点击位置，半径 = 到该格最远角的距离，620ms 缓慢扩散，裁在选项圆角内。
        // 之前误做成「文字胶囊里的小圆」，故波纹只围着文字转，与 html 实际效果不符。
        val interactionSource = remember { MutableInteractionSource() }
        val ripple = remember { Animatable(0f) }
        var rippleKey by remember { mutableIntStateOf(0) }
        var pressPos by remember { mutableStateOf(Offset.Unspecified) }
        LaunchedEffect(interactionSource) {
            interactionSource.interactions.collect { interaction ->
                if (interaction is PressInteraction.Press) rippleKey++
            }
        }
        LaunchedEffect(rippleKey) {
            if (rippleKey > 0) {
                ripple.snapTo(0f)
                ripple.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = ChoiceBlockRippleDurationMs,
                        easing = CubicBezierEasing(0.2f, 0.6f, 0.2f, 1f),
                    ),
                )
            }
        }
        // 选中态**瞬切**（照 html 的 select()：直接换 class，无过渡），否则新旧两块交叉淡入
        // 会出现「同时半透明的两帧」，用户看到的就是「闪一下」。
        val blockBackground = if (selected) MaterialTheme.colorScheme.surfaceContainerLowest else Color.Transparent
        val contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant
        val rippleColor = MaterialTheme.colorScheme.onSurfaceVariant
        Box(
            (if (distribute) with(row) { Modifier.weight(weightFraction.coerceAtLeast(0.0001f)) } else Modifier)
                // alpha 放最外层：连底片一起压暗（只压文字会像"可选但没选中"）
                .alpha(if (enabled) 1f else 0.38f)
                .defaultMinSize(minWidth = itemMinWidth)
                // heightIn 而不是 height：200% 字阶下固定高度会把标签裁掉半行
                .heightIn(min = itemMinHeight)
                .clip(MaterialTheme.shapes.medium)
                // 选中块比槽亮一档（凸起感）；未选中完全透明 —— 槽色直接透出来。
                .background(blockBackground)
                // 记录真实按压点，供整格波纹定圆心（取 Initial 阶段，先于 clickable 消费）
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Press) {
                                pressPos = event.changes.first().position
                            }
                        }
                    }
                }
                .drawBehind {
                    if (ripple.value > 0f && ripple.value < 1f) {
                        val origin = if (pressPos != Offset.Unspecified) pressPos else center
                        val maxRadius = maxOf(
                            hypot(origin.x, origin.y),
                            hypot(size.width - origin.x, origin.y),
                            hypot(origin.x, size.height - origin.y),
                            hypot(size.width - origin.x, size.height - origin.y),
                        )
                        drawCircle(
                            color = rippleColor.copy(alpha = (1f - ripple.value) * 0.18f),
                            radius = maxRadius * ripple.value,
                            center = origin,
                        )
                    }
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    onClick = onClick,
                )
                .padding(horizontal = if (tightPadding) 2.dp else 8.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(horizontal = if (tightPadding) 0.dp else 4.dp, vertical = 2.dp)
                    .alpha(if (distribute) weightFraction.coerceIn(0f, 1f) else 1f),
            ) {
                if (icon != null) {
                    Icon(
                        icon,
                        null,
                        tint = contentColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor,
                    fontWeight = pillLabelWeight(selected),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * 等宽单项胶囊（用于不属于成组选择的独立开关，如检查页的闪烁间隔芯片）。
 */
@Composable
fun ChoicePillItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .height(40.dp)
            .clip(MaterialTheme.shapes.large)
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHighest
                    .copy(alpha = LocalUnselectedPillAlpha.current),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = pillLabelWeight(selected),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 选择器选中态的**唯一**字重规则：选中用 Medium、未选中 Normal。
 *
 * 此前这条规则在本文件里复制了三遍（胶囊 / 块式 / 行内三处各一份），改一处忘两处就会
 * 出现「同一个选中态两种字重」。字号仍走 `Type.kt` 的 bodyMedium。
 */
private fun pillLabelWeight(selected: Boolean): FontWeight =
    if (selected) FontWeight.Medium else FontWeight.Normal
