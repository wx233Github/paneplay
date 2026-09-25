package com.guanlan.compare.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * 禁用态不透明度（Material 既有值）。置灰但**仍保持可读**——用户要看得见「这里有什么」，
 * 才能在关掉莫奈取色后知道回来能调什么。🚫 不要为了「更明显」调到 0.2 以下。
 */
internal const val DisabledAlpha = 0.38f

/**
 * 横排**可滚动胶囊**单选：用于选项多、且每项用**一两个字的短标签**就能自明的设置
 * （色彩风格 9 种，参考 `LyraVoid/FolkPatch` 的 `ColorStylePicker`）。
 *
 * **为什么与 [ChoiceOptionList] 并存而不是二选一**：两者解决的是不同的排布问题——
 * - 选项少（2~3 个）但**每项都要解释**：纵向列表放得下副标题，用 [ChoiceOptionList]；
 * - 选项多（9 个）且**靠肉眼比对**：纵向列表会把设置页撑到很长，横排一行滑完更快，
 *   用本组件。色彩风格正属后者（用户口径：「一个个点着试才知道效果」）。
 *
 * 形态照参考实现：圆角 20dp、选中填 `primaryContainer` + 放大 1.05x（弹性动画）、
 * 未选中 `surfaceContainerLow`（比卡片低一档，成排看是一组浅色片）。
 * ⚠ 必须 `distribute = false`：横向滚动是**无限宽约束**，均分的 weight 会解析成 0 宽，
 * 选项会缩成看不见的细条（`ChoicePillGroup` 的参数文档已点名此坑）。
 */
@Composable
internal fun ChoiceScrollRow(
    labels: List<String>,
    selectedIndex: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    // 两侧渐隐：9 个胶囊在窄屏必然放不下，没有渐隐时右端会被硬切一半、
    // 用户看不出「还能往右滑」（与主题模式/双击间隔同一套提示，走统一实现 ScrollFadeBox）。
    ScrollFadeBox(scrollState = scrollState, modifier = modifier, fadeHeight = 44.dp) { rowModifier ->
        Row(
            rowModifier
                .alpha(if (enabled) 1f else DisabledAlpha)
                // 胶囊排两端要贴齐段内边距，故此处不加 padding，交给外层 SettingsSegment 的 16dp
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            labels.forEachIndexed { index, label ->
                SelectableChip(
                    label = label,
                    selected = index == selectedIndex,
                    enabled = enabled,
                    onClick = { onSelect(index) },
                )
            }
        }
    }
}

/**
 * 单个可选胶囊。选中时填 `primaryContainer` 并轻微放大（弹性动画，给「按下去有反馈」的手感）。
 *
 * ⚠ 放大只作用于**视觉**，不改测量尺寸：`graphicsLayer` 之后才缩放，否则相邻项会互相推挤、
 * 滚动位置也会跳（参考实现用 `Modifier.scale`，同样不参与测量）。
 */
@Composable
private fun SelectableChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.05f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "chipScale",
    )
    Box(
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(20.dp))
            .background(
                when {
                    !enabled -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
                    selected -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                },
            )
            // selectable 而不是 clickable：一组里只能选一个，语义必须是 Role.RadioButton，
            // 读屏才会播报「单选按钮，已选中 2/9」。
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            // 点击区域要够大（≥40dp 高），胶囊本身可以更矮——纯视觉与触控分离
            .heightIn(min = 40.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = DisabledAlpha)
                selected -> MaterialTheme.colorScheme.onPrimaryContainer
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
        )
    }
}
