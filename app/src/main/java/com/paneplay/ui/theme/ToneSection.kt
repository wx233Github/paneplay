package com.paneplay.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import android.graphics.Color as AndroidColor

/**
 * 「色调」段：固定色调网格（4 列 × 2 行）+ 一行默认收起的「自定义色调」。
 *
 * **显示归属（别搞反）**：
 * - 「自定义色调」行左侧的小色点 = **当前生效的色调**（与网格里的选中项一致，是状态位）；
 * - 展开区里的色块与 `#RRGGBB` = **滑杆当前的实时色**（拖动才变、点「直接使用」才生效）。
 *
 * **为什么滑杆是自绘而不是 M3 `Slider`**：M3 默认滑杆是「纯主色轨道 + 4dp 竖条把手」，
 * 而色相/饱和/明度这三条**必须让轨道自己表达取值范围**（彩虹环、灰→纯色、黑→本色→白），
 * 否则用户看不出往左往右是什么。轨道要渐变就只能自绘；把手随之画成圆（与渐变轨道同一套视觉）。
 * 这也正是参考实现 `HsvPicker` 的做法。
 */
@Composable
fun ToneSection(
    toneSeed: ToneSeed,
    onToneSeedChange: (ToneSeed) -> Unit,
    /** 非 null 表示当前生效的是自定义色（网格里固定色一律不显示选中，两者互斥）。 */
    customSeed: Int?,
    onCustomSeedChange: (Int?) -> Unit,
    tonePalette: List<Int>,
    onTonePaletteChange: (List<Int>) -> Unit,
    isDark: Boolean,
    /** 色点显示的实时主色随这两项变化：用户改风格/色彩空间后色点必须跟着变，否则对着旧值挑色。 */
    colorStyle: ColorStyle = ColorStyle.DEFAULT,
    colorSpecVersion: ColorSpecVersion = ColorSpecVersion.DEFAULT,
    /** 莫奈取色开启时置灰：种子由壁纸给出，色调与自定义色板均不再参与取色。 */
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    // 置灰时**强制收起**：展开区里的自绘滑杆走 pointerInput，只靠 alpha 挡不住触摸
    // （alpha 不拦事件，滑杆照样能拖）。
    val panelExpanded = expanded && enabled
    val customColor = customSeed?.let { customSeedColor(it) }
    // 必须 remember：`primaryColor` 内部是**一整条色阶生成**（实测 ~0.8ms），
    // 在每帧重组里现算就是白烧帧预算（真机报障「和色调有关的操作之后滑动掉帧」的同源问题）。
    val seedPrimaryColor = remember(toneSeed, isDark, colorStyle, colorSpecVersion) {
        toneSeed.primaryColor(isDark, colorStyle, colorSpecVersion)
    }
    val activeColor = customColor ?: seedPrimaryColor

    Column(Modifier.fillMaxWidth().alpha(if (enabled) 1f else DisabledAlpha)) {
        ToneDotGrid(
            selected = toneSeed,
            isDark = isDark,
            customSelected = customSeed,
            colorStyle = colorStyle,
            colorSpecVersion = colorSpecVersion,
            enabled = enabled,
            onSelect = { tone -> onCustomSeedChange(null); onToneSeedChange(tone) },
            modifier = Modifier.padding(top = 2.dp),
        )

        ToneCustomRow(
            // 行内小点 = 当前生效色（用自定义色时是它，否则是所选固定色调的主色）
            activeColor = activeColor,
            expanded = panelExpanded,
            enabled = enabled,
            onToggle = { if (enabled) expanded = !expanded },
        )

        // 展开/折叠要有过渡。原先 `if (expanded)` 硬切，面板整块瞬移出现/消失；
        // 用 AnimatedVisibility 让高度自然撑开/收起（与工具栏编辑器换行同一观感）。
        androidx.compose.animation.AnimatedVisibility(visible = panelExpanded) {
            ToneCustomPanel(
                activeColor = activeColor,
                palette = tonePalette,
                currentCustom = customSeed,
                onUse = onCustomSeedChange,
                onAddToPalette = { argb -> if (argb !in tonePalette) onTonePaletteChange(tonePalette + argb) },
                onRemoveFromPalette = { argb ->
                    onTonePaletteChange(tonePalette - argb)
                    if (customSeed == argb) onCustomSeedChange(null)
                },
                onSelectPalette = onCustomSeedChange,
            )
        }
    }
}

/** 「自定义色调」入口行：左侧小色点（当前生效色）+ 标题 + 展开箭头。 */
@Composable
private fun ToneCustomRow(
    activeColor: Color,
    expanded: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                // 置灰时不能只靠 alpha 挡：clickable 仍会响应，这里直接封掉
                enabled = enabled,
                onClick = onToggle,
            )
            .semantics { contentDescription = "自定义色调" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp).clip(CircleShape).background(activeColor))
        Spacer(Modifier.size(12.dp))
        Text("自定义色调", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.weight(1f))
        // 展开箭头：必须用矢量图标。原先用 Text("⌃"/"⌄") 文字充当图标，
        // 不同字体会渲染成不同形状/基线，且违 rules-ui「 Emoji/文字伪图标」。
        Icon(
            if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 自定义色调展开区。**滑杆当前值不写入主题**——只有「直接使用」或点色板条目才生效，
 * 否则用户每拖一下整个界面都跟着重建（4K 播放期间代价明显）。
 */
@Composable
private fun ToneCustomPanel(
    activeColor: Color,
    palette: List<Int>,
    currentCustom: Int?,
    onUse: (Int) -> Unit,
    onAddToPalette: (Int) -> Unit,
    onRemoveFromPalette: (Int) -> Unit,
    onSelectPalette: (Int) -> Unit,
) {
    // 展开时的起始色 = 当前生效色；此后三个分量自己就是真源
    // （ 不要每帧从颜色反解 HSV：灰阶上色相不可恢复，滑杆会自己跳回 0）
    val initial = remember(activeColor) { hsvOf(activeColor) }
    var hue by remember(activeColor) { mutableStateOf(initial[0]) }
    var sat by remember(activeColor) { mutableStateOf(initial[1]) }
    var value by remember(activeColor) { mutableStateOf(initial[2]) }
    val pending = remember(hue, sat, value) { colorOf(hue, sat, value) }
    val pendingArgb = remember(pending) { argbOf(pending) }

    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
        ) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(pending))
            Spacer(Modifier.size(12.dp))
            Text(
                "#" + String.format("%06X", pendingArgb),
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.semantics { contentDescription = "预览色" },
            )
            Spacer(Modifier.weight(1f))
            Text(
                "实时预览",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        ToneSlider("色相", hue, 0f..360f, trackOf = { hueTrack() }) { hue = it }
        ToneSlider("饱和", sat, 0f..1f, trackOf = { satTrack(hue, value) }) { sat = it }
        ToneSlider("明度", value, 0f..1f, trackOf = { valueTrack(hue, sat) }) { value = it }

        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { onUse(pendingArgb) }) { Text("直接使用") }
            TextButton(onClick = { onAddToPalette(pendingArgb) }, enabled = pendingArgb !in palette) {
                Text("加入色板")
            }
            TextButton(onClick = { onRemoveFromPalette(pendingArgb) }, enabled = pendingArgb in palette) {
                Text("移出色板")
            }
        }

        Text(
            "我的色板",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
        )
        if (palette.isEmpty()) {
            Text(
                "还没有自定义色调，用上面的滑杆调好后点「加入色板」。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                palette.forEach { argb ->
                    PaletteChip(
                        argb = argb,
                        isSelected = argb == currentCustom,
                        onClick = { onSelectPalette(argb) },
                        onRemove = { onRemoveFromPalette(argb) },
                    )
                }
            }
        }
    }
}

/**
 * 色板条目：44dp 圆 + 右上角删除钮；**选中用与固定色调同一枚白勾**（不缩圆、不加环）。
 *
 * 不要给色板单独换一套选中语言（曾用过「缩成 32dp + 底色缝 + 主色环」）：
 * 同一个页面里的「选中」必须只有一种样子，否则用户要学两套语义。
 */
@Composable
private fun PaletteChip(
    argb: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val color = customSeedColor(argb)
    Box(Modifier.padding(top = 2.dp, end = 2.dp)) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(color)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                )
                .semantics {
                    contentDescription = "我的色板 " + customToneAccessibilityName(argb) +
                        if (isSelected) "已选中" else ""
                },
        ) {
            if (isSelected) ToneCheckMark(color = toneCheckMarkColor(color), diameter = 44.dp)
        }
        Box(
            Modifier
                // 24dp 触控区（视觉仍是 20dp 圆）：原先这里**没有 clickable**，
                // 点击直接穿透到外层 44dp 的 onClick（=选中该色），而形参 onRemove
                // 在整个函数体里 0 次调用 —— 读屏播报「从色板删除」、实际却是选中，
                // 播报与行为相反。
                .size(24.dp)
                .align(Alignment.TopEnd)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onRemove,
                ),
        ) {
            Icon(
                Icons.Default.Close,
                contentDescription = "从色板删除 " + customToneAccessibilityName(argb),
                modifier = Modifier.size(12.dp).align(Alignment.Center),
                tint = MaterialTheme.colorScheme.surface,
            )
        }
    }
}

/**
 * 自绘滑杆：左侧定宽标签 + 渐变轨道 + 圆形把手。
 *
 * 轨道用横向渐变（`Brush.horizontalGradient`），两侧端点颜色由调用方给（见三个 `*Track`）。
 * 把手是**实心圆 + 一圈底色描边**——压在渐变轨道上任何位置都看得见，不需要按位置换把手色。
 *
 * 触摸区域是整个轨道高度 40dp（轨道本身只 8dp 高），手指不用精准落在细轨道上。
 */
@Composable
private fun ToneSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    trackOf: () -> List<Color>,
    onChange: (Float) -> Unit,
) {
    // pointerInput 的 block 只在 key 变化时重启，**启动时捕获的 lambda 会一直用旧的**。
    // 面板切换主色调时 `remember(activeColor)` 会把 hue/sat/value 换成新的 state 对象，
    // 旧 lambda 仍在写已被丢弃的旧对象 —— 写进去没人读，滑杆表现为「拖不动」
    // （用户报障：选中主色调后色相无法调整）。必须走 rememberUpdatedState 读最新回调，
    // 与 `VideoPane` 手势闭包读 `latestControls` 是同一解法。
    val currentOnChange by rememberUpdatedState(onChange)
    // 轨道几何：把手半径 10dp，轨道两端留出把手宽度，避免把手凸出容器
    val thumbRadius = 10.dp
    val trackHeight = 8.dp
    var trackWidth by remember { mutableStateOf(0f) }

    fun fractionToValue(fraction: Float): Float {
        val f = fraction.coerceIn(0f, 1f)
        return range.start + (range.endInclusive - range.start) * f
    }

    fun valueToFraction(v: Float): Float {
        val span = range.endInclusive - range.start
        return if (span <= 0f) 0f else ((v - range.start) / span).coerceIn(0f, 1f)
    }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(36.dp),
        )
        val outline = MaterialTheme.colorScheme.onSurfaceVariant
        val surface = MaterialTheme.colorScheme.surfaceContainerHigh
        Box(
            Modifier
                .weight(1f)
                .height(40.dp)
                .onSizeChanged { trackWidth = it.width.toFloat() }
                .pointerInput(range) {
                    detectTapGestures { offset ->
                        currentOnChange(fractionToValue(offset.x / size.width))
                    }
                }
                .pointerInput(range) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        currentOnChange(fractionToValue(change.position.x / size.width))
                    }
                }
                .semantics {
                    contentDescription = label
                },
        ) {
            val colors = trackOf()
            Canvas(Modifier.fillMaxWidth().height(40.dp)) {
                val cy = size.height / 2f
                val inset = thumbRadius.toPx()
                val left = inset
                val right = size.width - inset
                val h = trackHeight.toPx()
                // 轨道：圆角矩形 + 横向渐变
                drawRoundRect(
                    brush = Brush.horizontalGradient(colors, startX = left, endX = right),
                    topLeft = Offset(left, cy - h / 2f),
                    size = Size(right - left, h),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2f),
                )
                // 把手：实心圆 + 一圈底色描边（压在渐变上任何位置都看得见）
                val cx = left + (right - left) * valueToFraction(value)
                val r = thumbRadius.toPx()
                drawCircle(surface, radius = r, center = Offset(cx, cy))
                drawCircle(outline, radius = r, center = Offset(cx, cy), style = Stroke(width = 2.dp.toPx()))
            }
        }
    }
}

// ---------- 轨道渐变（三条滑杆各自的取值范围） ----------

private fun hueTrack(): List<Color> = listOf(
    Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00),
    Color(0xFF00FFFF), Color(0xFF0000FF), Color(0xFFFF00FF), Color(0xFFFF0000),
)

private fun satTrack(hue: Float, value: Float): List<Color> =
    listOf(colorOf(hue, 0f, value), colorOf(hue, 1f, value))

private fun valueTrack(hue: Float, sat: Float): List<Color> =
    listOf(Color.Black, colorOf(hue, sat, 1f))

// ---------- 颜色换算：只服务本文件的滑杆，宿主取色仍走 material-kolor ----------

private fun hsvOf(color: Color): FloatArray {
    val argb = color.toArgb()
    val hsv = FloatArray(3)
    AndroidColor.RGBToHSV((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF, hsv)
    return hsv
}

private fun colorOf(hue: Float, sat: Float, value: Float): Color =
    Color(AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)))

private fun argbOf(color: Color): Int = color.toArgb() and 0xFFFFFF

/**
 * 「色调」入口行（外观 → 主题颜色）：左侧标题「色调」，右侧「色值(左) → 色块(右) → 箭头」，
 * 点击打开 [ToneEditorDialog]。莫奈开/主色调关时置灰（[enabled]=false，连点击一并封掉）。
 */
@Composable
fun ToneColorRow(
    hex: String,
    swatch: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .alpha(if (enabled) 1f else DisabledAlpha)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .semantics { contentDescription = "色调 $hex" }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("色调", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            hex,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(swatch)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp)),
        )
        Spacer(Modifier.width(6.dp))
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 色调取色编辑器（对话框）：复用 [ToneSection] 的「网格取色 + 滑块取色 + 我的色板」，
 *  另加「着色强度」滑杆。改动即时生效（与原先内联一致），「完成」仅关闭。 */
@Composable
fun ToneEditorDialog(
    toneSeed: ToneSeed,
    onToneSeedChange: (ToneSeed) -> Unit,
    customSeed: Int?,
    onCustomSeedChange: (Int?) -> Unit,
    tonePalette: List<Int>,
    onTonePaletteChange: (List<Int>) -> Unit,
    isDark: Boolean,
    colorStyle: ColorStyle,
    colorSpecVersion: ColorSpecVersion,
    strength: Float,
    onStrengthChange: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                Text("色调", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                ToneSection(
                    toneSeed = toneSeed,
                    onToneSeedChange = onToneSeedChange,
                    customSeed = customSeed,
                    onCustomSeedChange = onCustomSeedChange,
                    tonePalette = tonePalette,
                    onTonePaletteChange = onTonePaletteChange,
                    isDark = isDark,
                    colorStyle = colorStyle,
                    colorSpecVersion = colorSpecVersion,
                    enabled = true,
                )
                Spacer(Modifier.height(12.dp))
                Text("着色强度", style = MaterialTheme.typography.bodyMedium)
                val strengthTrack = listOf(
                    MaterialTheme.colorScheme.surfaceVariant,
                    MaterialTheme.colorScheme.primary,
                )
                ToneSlider(
                    label = "强度",
                    value = strength.coerceIn(0f, 1f) * 100f,
                    range = 0f..100f,
                    trackOf = { strengthTrack },
                    onChange = { onStrengthChange((it / 100f).coerceIn(0f, 1f)) },
                )
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("完成") }
                }
            }
        }
    }
}
