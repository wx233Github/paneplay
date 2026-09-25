package com.guanlan.compare.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.pow

/** 每行色点数。8 个固定色调 ÷ 4 = 两行；改它必须同步 `PaletteDotRowTest` 的列数断言。 */
internal const val ToneDotColumns = 4

/** 色点直径。44dp = Material 最小触控目标，也是本项目色点的既有规格。 */
internal val ToneDotSize = 44.dp

/**
 * 固定色调色点网格：**每行 4 个，8 个色调正好两行**。
 *
 * **为什么不是一行 8 个 / 一行 5 个**：5 个是旧色板（5 套手写配色）时的上限；色调扩到 8 个后，
 * 一排放 8 个在 320dp 窄机（分段内容宽 284dp）下每格仅约 35dp，色点之间一个空隙都不剩、
 * 选中勾会被容器切掉，只能靠横向滑动看全。4 列两行后每格 71dp，44dp 色点还剩 27dp 余量，
 * **320dp 到 200% 字阶都稳定两行四列**（`PaletteDotRowTest` 守这条）。
 *
 * ⚠ 色点显示的是**该色调在当前明暗档下实际生效的主色**（种子 `#FBC02D` 的黄显示为 `#795900`）——
 * 用户对着色点挑的是「屏幕会变成什么样」，不是种子值本身。也因此**必须传当前档位的明暗**，
 * 🚫 不要读 `isSystemInDarkTheme()`：用户选「深色」而系统停在浅色时，那排点会全显示浅色版主色。
 */
@Composable
fun ToneDotGrid(
    selected: ToneSeed?,
    isDark: Boolean,
    onSelect: (ToneSeed) -> Unit,
    modifier: Modifier = Modifier,
    /** 自定义色被选中时非 null：此时固定色一律不显示选中（两者互斥）。 */
    customSelected: Int? = null,
    /** 色点显示的实时主色随风格/色彩空间变化（见 ToneSeed.primaryColor 注释）。 */
    colorStyle: ColorStyle = ColorStyle.DEFAULT,
    colorSpecVersion: ColorSpecVersion = ColorSpecVersion.DEFAULT,
    /** 莫奈取色开启时置灰，且不再响应点击。 */
    enabled: Boolean = true,
) {
    // ⚠ 色点主色必须**一次性批量算出并 remember**（2026-09-25 真机掉帧修正）：
    // 每调一次 `primaryColor` 就是**一整条色阶生成**（实测 ~0.8ms），8 个色点在每帧重组里
    // 逐个现算 = 6.2ms/帧，而 60fps 帧预算只有 16.7ms——设置页一滚动就必然掉帧。
    // 缓存键 = 影响的全部入参（明暗档 + 风格 + 色彩空间）。
    val dotColors = remember(isDark, colorStyle, colorSpecVersion) {
        ToneSeed.entries.associateWith { it.primaryColor(isDark, colorStyle, colorSpecVersion) }
    }
    Column(
        modifier.alpha(if (enabled) 1f else DisabledAlpha),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ToneSeed.entries.chunked(ToneDotColumns).forEach { rowItems ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                rowItems.forEach { tone ->
                    ToneDot(
                        color = dotColors.getValue(tone),
                        label = tone.label,
                        isSelected = customSelected == null && tone == selected,
                        enabled = enabled,
                        onClick = { onSelect(tone) },
                    )
                }
            }
        }
    }
}

/**
 * 单个色点（44dp 圆 + 下方标签 + 选中白色单色勾、无描边）。自定义色板条目也复用它。
 *
 * @param accessibilityName 无障碍名称；标签被截短时（自定义色只显示 hex 后三位）读全值。
 */
@Composable
internal fun ToneDot(
    color: Color,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    accessibilityName: String = label,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 2.dp, vertical = 2.dp)
            // 触控目标 ≥44dp：色点本身已 44dp，但标签窄于色点时整格会缩，这里兜住最小宽高
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics {
                this.selected = isSelected
                contentDescription = "色调 $accessibilityName"
            },
    ) {
        Box(
            Modifier
                .size(ToneDotSize)
                .clip(CircleShape)
                .background(color),
        ) {
            if (isSelected) ToneCheckMark(color = toneCheckMarkColor(color))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isSelected) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

/**
 * 选中勾：**白色单色勾、无描边**（参考图样式）。
 *
 * 几何：两段直线 + `StrokeCap.Round`，端点落在 24 格制下的 (6.5,12.5)→(10,16)→(17.5,8.5)
 * （即原型的 `M6.5 12.5 10 16 17.5 8.5`），线宽 24 格制下的 3 = 12.5%。
 *
 * **为什么不再是双色勾**：双色为了深色主题的亮主色（如 `#D0BCFF`，白勾只有 1.7:1）牺牲勾本身尺寸，
 * 在 44dp 里叠两层描边后勾只剩 10dp。参考图的做法是纯白勾、不做衬底。
 * ⚠ 深色主题的勾色由调用方按「主色亮度」给（[toneCheckMarkColor]）——八色调里的浅紫/浅蓝/黄/青绿
 * 四色在白底白字上不够，得改用深色；这比统一衬底描边轻，也不丢勾的尺寸。
 */
@Composable
internal fun ToneCheckMark(
    color: Color,
    diameter: androidx.compose.ui.unit.Dp = ToneDotSize,
) {
    Canvas(Modifier.size(diameter)) {
        // 24 格制 → 实际尺寸；线宽 3/24 = 12.5%
        val unit = size.width / 24f
        val start = Offset(6.5f * unit, 12.5f * unit)
        val mid = Offset(10f * unit, 16f * unit)
        val end = Offset(17.5f * unit, 8.5f * unit)
        val stroke = 3f * unit
        drawLine(color, start, mid, strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(color, mid, end, strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

/**
 * 勾色：按**色点自身亮度**选白或深色。
 *
 * 为什么不能统一白色：深色主题的主色是很亮的浅紫 `#D0BCFF`（白勾对比度 1.7:1，等于看不见），
 * 而浅色主题的黄 `#795900` 白勾够用。按相对亮度分界（0.45）即可覆盖两套主题的八个色调——
 * 这比给每枚勾衬一圈描边轻，也不牺牲勾的尺寸。
 */
internal fun toneCheckMarkColor(dotColor: Color): Color =
    if (dotColor.luminance() > 0.45f) Color(0xFF1C1B1F) else Color.White

/** 相对亮度（WCAG 定义），用于决定叠在色块上的文字/图标用白还是深色。 */
internal fun Color.luminance(): Float {
    fun channel(v: Float): Float = if (v <= 0.03928f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    return 0.2126f * channel(red) + 0.7152f * channel(green) + 0.0722f * channel(blue)
}

/** 自定义色的短标签：hex 后三位（完整值给无障碍名称，避免窄屏折行）。 */
internal fun customToneLabel(argb: Int): String = String.format("%06X", argb and 0xFFFFFF).takeLast(3)

/** 自定义色的无障碍名称：完整 hex。 */
internal fun customToneAccessibilityName(argb: Int): String = "#" + String.format("%06X", argb and 0xFFFFFF)
