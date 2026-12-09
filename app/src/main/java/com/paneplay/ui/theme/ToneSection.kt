package com.paneplay.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import android.graphics.Color as AndroidColor

/** 明度下限：0.10 而不是 0。2280 个样本实测，下限 0.10 时正文最低对比度 6.62:1、描边 3.18:1。 */
private val ToneValueMin = 0.10f

/** 饱和度下限：同上，留一点色相倾向，避免滑到最左直接变纯灰。 */
private val ToneSatMin = 0.10f

/** 拖动停止多久后写盘（同一批变化只写一次）。 */
private const val ToneWriteDebounceMs = 120L

/** 矩阵：12 列（色相 12 等分）× 5 行（明度 1.00 → 0.10）。 */
private const val ToneGridColumns = 12
private const val ToneGridRows = 5
private val ToneGridCellSize = 22.dp
private val ToneGridGap = 2.dp
private val ToneGridCellRadius = 4.dp

/** 色值输入：`#` 可省、大小写不敏感、必须满六位。 */
private val ToneHexPattern = Regex("^#?[0-9a-fA-F]{6}$")

/**
 * 「色调」取色器（2026-12-09 用户定案）。
 *
 * 结构：页首「色调」固定 → 中间内容滚动（我的色板 + 色值 → `网格取色 | 滑块取色` 双页签）
 * → 页脚「取消 / 完成」固定。
 *
 * **为什么删除「着色强度」**：强度恒为 1 之后它没有可用区间，留着就是一行无效设置。
 *
 * **为什么拖动才写盘**：拖动每帧都落一次盘会把 `SharedPreferences` 写放大到几十次/秒，
 * 而界面变色只需要内存态。所以拖动只走 [ToneEditorState.onPreview]，停手
 * [ToneWriteDebounceMs] 毫秒后才走 [ToneEditorState.onCommit] 写一次。
 *
 * **为什么取消要写回 prefs**：取消 = 撤销本次调整（回到进入弹窗时的色），
 * 而拖动期间可能已经落过盘，只改内存态会让「取消」在重启后失效。
 */
@Composable
fun ToneEditor(
    state: ToneEditorState,
    tonePalette: List<Int>,
    onTonePaletteChange: (List<Int>) -> Unit,
) {
    // 写盘节流：拖动只改内存态；停下来 120ms 才落一次盘（同一批变化只写一次）。
    LaunchedEffect(state.pendingArgb, state.savedEffectiveArgb) {
        if (state.pendingArgb == state.savedEffectiveArgb) return@LaunchedEffect
        delay(ToneWriteDebounceMs)
        state.commit()
    }

    val focusManager = LocalFocusManager.current
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant

    Column(Modifier.fillMaxWidth().heightIn(max = 640.dp)) {
        Text(
            "色调",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp),
        )
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Text(
                "我的色板",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 10.dp, bottom = 8.dp),
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tonePalette.forEach { argb ->
                    PaletteChip(
                        argb = argb,
                        isSelected = argb == state.pendingArgb,
                        onClick = { state.pickPaletteColor(argb) },
                        onRemove = {
                            onTonePaletteChange(tonePalette - argb)
                            // 沿用旧行为：移除的正是当前色时回落到固定色调
                            if (argb == state.pendingArgb) state.revertToFixedTone()
                        },
                    )
                }
                AddPaletteChip(
                    enabled = state.pendingArgb !in tonePalette,
                    onClick = { onTonePaletteChange(tonePalette + state.pendingArgb) },
                )
            }
            if (tonePalette.isEmpty()) {
                Text(
                    "调好颜色后点「+」加入色板。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            // 色值行：左侧实时预览色块，右侧**可编辑**色值（手改比拖矩阵更准）
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 14.dp),
            ) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(customSeedColor(state.pendingArgb))
                        .border(1.dp, outlineVariant, RoundedCornerShape(10.dp)),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "颜色值",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    BasicTextField(
                        value = state.hexText,
                        onValueChange = { state.typeHex(it) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            // 非法输入只把这一格文字染红，不弹窗、不闪错
                            color = if (state.hexInvalid) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                state.normalizeHex()
                                focusManager.clearFocus()
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            // 失焦回落：半截输入补成 #RRGGBB，不留一个看着生效其实没生效的值
                            .onFocusChanged { if (!it.isFocused) state.normalizeHex() }
                            .semantics { contentDescription = "预览色" },
                    )
                }
            }

            // 双页签：与设置页其它「多选一」同源（ChoiceBlockGroup），不另造一套分段控件
            ChoiceBlockGroup(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                ChoiceBlock("网格取色", selected = state.page == 0, onClick = { state.page = 0 })
                ChoiceBlock("滑块取色", selected = state.page == 1, onClick = { state.page = 1 })
            }

            if (state.page == 0) {
                Column(Modifier.padding(top = 10.dp)) {
                    ToneColorMatrix(
                        hue = state.hue,
                        sat = state.sat,
                        value = state.value,
                        onPick = { hue, value -> state.pickMatrix(hue, value) },
                    )
                    Spacer(Modifier.height(12.dp))
                    ToneSlider(
                        "饱和度",
                        state.sat,
                        ToneSatMin..1f,
                        description = "饱和",
                        trackOf = { satTrack(state.hue, state.value) },
                    ) { state.pickSat(it) }
                }
            } else {
                Column(Modifier.padding(top = 6.dp)) {
                    ToneSlider("色相", state.hue, 0f..360f, trackOf = { hueTrack() }) { state.pickHue(it) }
                    ToneSlider(
                        "饱和度",
                        state.sat,
                        ToneSatMin..1f,
                        description = "饱和",
                        trackOf = { satTrack(state.hue, state.value) },
                    ) { state.pickSat(it) }
                    ToneSlider("明度", state.value, ToneValueMin..1f, trackOf = { valueTrack(state.hue, state.sat) }) {
                        state.pickValue(it)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        // 页脚固定（不随内容滚动）：两个 TextButton 同高、同字重、同圆角、各占半宽、都不填充，
        // 只有文字颜色不同 —— 取消是次级色，完成是强调色。写法照设置页既有的 confirm/dismiss 槽位。
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(
                onClick = { state.cancel() },
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.weight(1f).height(44.dp),
            ) {
                Text("取消", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(
                onClick = { state.finish() },
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.weight(1f).height(44.dp),
            ) {
                Text("完成", color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/**
 * 色调编辑器的编辑态：三分量、色值文本、页签，以及「待应用色 / 已落盘色」这一对。
 *
 * 由 [ToneEditorDialog] 持有并传给 [ToneEditor]：页脚的取消/完成、返回手势、
 * 色板移除回落都走同一份状态，不会出现「界面回滚了但 prefs 没回滚」。
 */
@Stable
class ToneEditorState internal constructor(
    /** 进入弹窗时生效的自定义色（null = 用固定色调）；取消回滚到它。 */
    private val entryCustomSeed: Int?,
    entryColor: Color,
    /** 固定色调主色：移除当前色后回落到它。 */
    private val fixedToneColor: Color,
    /** 只改内存态（拖动中每帧调）。 */
    private val onPreview: (Int) -> Unit,
    /** 写盘（节流到期、点完成、点取消时调）。 */
    private val onCommit: (Int?) -> Unit,
    private val onDismiss: () -> Unit,
) {
    private val initialHsv = hsvOf(entryColor)

    var hue by mutableStateOf(initialHsv[0])
        private set
    var sat by mutableStateOf(initialHsv[1].coerceIn(ToneSatMin, 1f))
        private set
    var value by mutableStateOf(initialHsv[2].coerceIn(ToneValueMin, 1f))
        private set

    /** 当前待应用色（已即时预览，可能还没落盘）。 */
    var pendingArgb by mutableStateOf(argbOf(entryColor))
        private set

    /**
     * 已经落盘生效的色。与 [pendingArgb] 相等即无需再写。
     * 压平成颜色比较：`customSeed = null` 与「等于固定色调主色」在界面上是同一个色。
     */
    var savedEffectiveArgb by mutableStateOf(argbOf(entryColor))
        private set

    /** 色值输入框里的原文。[hexInvalid] 为真时该格文字染红且不提交。 */
    var hexText by mutableStateOf(formatHex(argbOf(entryColor)))
        private set
    var hexInvalid by mutableStateOf(false)
        private set

    /** 0 = 网格取色，1 = 滑块取色。 */
    var page by mutableStateOf(0)

    fun pickHue(next: Float) {
        hue = next.coerceIn(0f, 360f)
        applyComponents()
    }

    fun pickSat(next: Float) {
        sat = next.coerceIn(ToneSatMin, 1f)
        applyComponents()
    }

    fun pickValue(next: Float) {
        value = next.coerceIn(ToneValueMin, 1f)
        applyComponents()
    }

    /** 矩阵一次给两个分量（横轴色相、纵轴明度）：合成一次，只发一次预览。 */
    fun pickMatrix(nextHue: Float, nextValue: Float) {
        hue = nextHue.coerceIn(0f, 360f)
        value = nextValue.coerceIn(ToneValueMin, 1f)
        applyComponents()
    }

    /**
     * 色值手改：满六位十六进制即生效（`#` 可省、大小写不敏感），
     * 非法输入只标红不提交。
     */
    fun typeHex(text: String) {
        hexText = text
        val valid = ToneHexPattern.matches(text)
        hexInvalid = !valid
        if (!valid) return
        val argb = text.removePrefix("#").toInt(16)
        syncComponents(argb)
        publish(argb)
    }

    /** 失焦或回车：把输入框补成规范的 `#RRGGBB`（非法输入回落到最近一次合法色）。 */
    fun normalizeHex() {
        hexText = formatHex(pendingArgb)
        hexInvalid = false
    }

    /** 点色板色块：切到该色，三分量同步对齐（切页签不跳变），并立即落盘（点选是离散动作，不是拖动）。 */
    fun pickPaletteColor(argb: Int) {
        syncComponents(argb)
        hexText = formatHex(argb)
        hexInvalid = false
        publish(argb)
        commit()
    }

    /** 移除的正是当前色：回落到固定色调（沿用旧行为），prefs 写回 null。 */
    fun revertToFixedTone() {
        val argb = argbOf(fixedToneColor)
        val hsv = hsvOf(fixedToneColor)
        hue = hsv[0]
        sat = hsv[1].coerceIn(ToneSatMin, 1f)
        value = hsv[2].coerceIn(ToneValueMin, 1f)
        hexText = formatHex(argb)
        hexInvalid = false
        pendingArgb = argb
        savedEffectiveArgb = argb
        onPreview(argb)
        onCommit(null)
    }

    /** 写盘一次（节流到期或收尾时调）。 */
    internal fun commit() {
        if (pendingArgb == savedEffectiveArgb) return
        savedEffectiveArgb = pendingArgb
        onCommit(pendingArgb)
    }

    /** 「完成」：先补写还没落盘的当前色，再关闭。 */
    fun finish() {
        commit()
        onDismiss()
    }

    /** 「取消」：prefs 与界面都回到进入弹窗时的色。 */
    fun cancel() {
        onCommit(entryCustomSeed)
        onDismiss()
    }

    private fun applyComponents() {
        val argb = argbOf(colorOf(hue, sat, value))
        hexText = formatHex(argb)
        hexInvalid = false
        publish(argb)
    }

    private fun syncComponents(argb: Int) {
        val hsv = hsvOf(customSeedColor(argb))
        hue = hsv[0]
        sat = hsv[1].coerceIn(ToneSatMin, 1f)
        value = hsv[2].coerceIn(ToneValueMin, 1f)
    }

    private fun publish(argb: Int) {
        pendingArgb = argb
        onPreview(argb)
    }
}

/** 建一个 [ToneEditorState]；回调读最新值（宿主每次重组都会新建 lambda）。 */
@Composable
fun rememberToneEditorState(
    entryCustomSeed: Int?,
    entryColor: Color,
    fixedToneColor: Color,
    onPreview: (Int) -> Unit,
    onCommit: (Int?) -> Unit,
    onDismiss: () -> Unit,
): ToneEditorState {
    val latestPreview by rememberUpdatedState(onPreview)
    val latestCommit by rememberUpdatedState(onCommit)
    val latestDismiss by rememberUpdatedState(onDismiss)
    return remember(entryCustomSeed, entryColor, fixedToneColor) {
        ToneEditorState(
            entryCustomSeed = entryCustomSeed,
            entryColor = entryColor,
            fixedToneColor = fixedToneColor,
            onPreview = { latestPreview(it) },
            onCommit = { latestCommit(it) },
            onDismiss = { latestDismiss() },
        )
    }
}

/** 色调取色对话框：外壳只负责 Dialog 窗口与 Surface，内容全在 [ToneEditor]。 */
@Composable
fun ToneEditorDialog(
    toneSeed: ToneSeed,
    customSeed: Int?,
    /** 拖动中的即时预览：只改内存态，不落盘。 */
    onCustomSeedPreview: (Int) -> Unit,
    /** 落盘（含取消回滚、完成补写）。 */
    onCustomSeedChange: (Int?) -> Unit,
    tonePalette: List<Int>,
    onTonePaletteChange: (List<Int>) -> Unit,
    isDark: Boolean,
    colorStyle: ColorStyle,
    colorSpecVersion: ColorSpecVersion,
    onDismiss: () -> Unit,
) {
    // 进入弹窗时的值必须冻住：编辑中 customSeed 会随预览变化，用它当 remember 键会把状态整块重建
    // （拖动表现为「滑杆拖不动」—— 与 ToneSlider 注释里那条真机报障同一个根因）。
    val entryCustomSeed = remember { customSeed }
    val fixedToneColor = remember(toneSeed, isDark, colorStyle, colorSpecVersion) {
        toneSeed.primaryColor(isDark, colorStyle, colorSpecVersion)
    }
    val entryColor = remember { entryCustomSeed?.let { customSeedColor(it) } ?: fixedToneColor }
    val state = rememberToneEditorState(
        entryCustomSeed = entryCustomSeed,
        entryColor = entryColor,
        fixedToneColor = fixedToneColor,
        onPreview = onCustomSeedPreview,
        onCommit = onCustomSeedChange,
        onDismiss = onDismiss,
    )
    // 返回手势（系统返回 / 点窗外）等同「完成」：保留当前色，并补写还没落盘的那一笔
    Dialog(onDismissRequest = { state.finish() }) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            ToneEditor(
                state = state,
                tonePalette = tonePalette,
                onTonePaletteChange = onTonePaletteChange,
            )
        }
    }
}

/**
 * 色相 × 明度矩阵：横轴色相 0..360、纵轴明度 1.00..0.10（上亮下暗），饱和度由下方滑条给。
 *
 * 12 列 × 5 行的圆角格（格 22dp、圆角 4dp、缝 2dp）只是**视觉分区**，取色仍连续跟手
 * （不做 snapToStep：吸附会让「再往左一点」变成跳一格）。
 *
 * 为什么格色走 `drawWithCache`：列色相是常量（12 等分），整块只在**饱和度或尺寸**变化时重建，
 * 拖动改色相/明度不重建 —— 拖动每帧重算 60 个色值纯属白烧帧预算。
 */
@Composable
private fun ToneColorMatrix(
    hue: Float,
    sat: Float,
    value: Float,
    onPick: (hue: Float, value: Float) -> Unit,
) {
    val currentOnPick by rememberUpdatedState(onPick)

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // 窄屏（320dp）放不下 12 × 22dp：格子按可用宽度等比缩到略小于 22dp，不横向溢出
        val cell = minOf(ToneGridCellSize, (maxWidth - ToneGridGap * (ToneGridColumns - 1)) / ToneGridColumns)
        val matrixWidth = cell * ToneGridColumns + ToneGridGap * (ToneGridColumns - 1)
        val matrixHeight = cell * ToneGridRows + ToneGridGap * (ToneGridRows - 1)

        Box(
            Modifier
                .size(matrixWidth, matrixHeight)
                .align(Alignment.Center)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        emitPick(offset.x, offset.y, size.width.toFloat(), size.height.toFloat(), currentOnPick)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        emitPick(
                            change.position.x,
                            change.position.y,
                            size.width.toFloat(),
                            size.height.toFloat(),
                            currentOnPick,
                        )
                    }
                }
                .semantics {
                    contentDescription = "色域"
                    // 二维矩阵对读屏只能报一个轴：报纵轴（明度），色相/饱和度另有滑杆
                    progressBarRangeInfo = ProgressBarRangeInfo(value, ToneValueMin..1f)
                    setProgress { target ->
                        currentOnPick(hue, target)
                        true
                    }
                }
                .drawWithCache {
                    // 列色相固定 → 只在饱和度/尺寸变化时重建
                    val cellPx = cell.toPx()
                    val gapPx = ToneGridGap.toPx()
                    val radius = CornerRadius(ToneGridCellRadius.toPx())
                    val cells = List(ToneGridRows) { row ->
                        val rowValue = valueOfRow(row)
                        List(ToneGridColumns) { column -> colorOf(hueOfColumn(column), sat, rowValue) }
                    }
                    onDrawBehind {
                        cells.forEachIndexed { row, rowColors ->
                            rowColors.forEachIndexed { column, color ->
                                drawRoundRect(
                                    color = color,
                                    topLeft = Offset(column * (cellPx + gapPx), row * (cellPx + gapPx)),
                                    size = Size(cellPx, cellPx),
                                    cornerRadius = radius,
                                )
                            }
                        }
                    }
                },
        ) {
            Canvas(Modifier.matchParentSize()) {
                // 准星：黑 45% 外圈 + 白内圈，压在任意底色上都看得见（沿用原画法）。
                // 内缩半径让圆环不越出矩阵边界。
                val inset = 11.dp.toPx()
                val cx = (size.width * (hue.coerceIn(0f, 360f) / 360f)).coerceIn(inset, size.width - inset)
                val cy = (size.height * (1f - (value - ToneValueMin) / (1f - ToneValueMin)))
                    .coerceIn(inset, size.height - inset)
                val center = Offset(cx, cy)
                drawCircle(
                    color = Color.Black.copy(alpha = 0.45f),
                    radius = 10.dp.toPx(),
                    center = center,
                    style = Stroke(width = 3.dp.toPx()),
                )
                drawCircle(
                    color = Color.White,
                    radius = 10.dp.toPx(),
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
    }
}

/** 矩阵取色：横轴 → 色相 0..360，纵轴 → 明度 1.00..0.10（连续，不吸附）。 */
private fun emitPick(x: Float, y: Float, width: Float, height: Float, onPick: (Float, Float) -> Unit) {
    if (width <= 0f || height <= 0f) return
    val hue = (x / width).coerceIn(0f, 1f) * 360f
    val value = 1f - (y / height).coerceIn(0f, 1f) * (1f - ToneValueMin)
    onPick(hue, value)
}

private fun hueOfColumn(column: Int): Float = 360f * column / ToneGridColumns

private fun valueOfRow(row: Int): Float =
    1f - row * (1f - ToneValueMin) / (ToneGridRows - 1)

/** 色板条目：32dp 圆角方块（radius 10dp）；点=应用该色，长按=移除（沿用原有移除行为）。 */
@Composable
private fun PaletteChip(
    argb: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val color = customSeedColor(argb)
    val ring = MaterialTheme.colorScheme.primary
    val chipShape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .size(44.dp)
            // 波纹随 44dp 点击区裁成圆角方块（2026-12-09 用户报「色板涟漪是方的」：
            // 此前只有在 32dp 色块上 clip，点击区本身没裁，波纹铺成方形）。
            .clip(RoundedCornerShape(12.dp))
            // 移除改成长按：原来压在色块右上角的 × 只有 24dp、又和「选中」抢点击区，
            // 读屏播报「从色板删除」却常常落成「选中该色」。
            .combinedClickable(
                onLongClickLabel = "从色板删除",
                onLongClick = onRemove,
                onClick = onClick,
            )
            .semantics {
                contentDescription = "我的色板 " + customToneAccessibilityName(argb) +
                    if (isSelected) "已选中" else ""
            },
        contentAlignment = Alignment.Center,
    ) {
        // 选中时外圈描边（v6 稿：2dp 强调色环，留 2dp 间隙）
        Box(
            Modifier
                .size(if (isSelected) 36.dp else 32.dp)
                .then(
                    if (isSelected) Modifier.border(2.dp, ring, RoundedCornerShape(12.dp))
                    else Modifier,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(chipShape)
                    .background(color),
            )
            if (isSelected) {
                // 右上角 × 徽标：点它移除该色（长按为兜底入口）
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 6.dp, y = (-6).dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .clickable(onClickLabel = "从色板删除", onClick = onRemove)
                        .semantics {
                            contentDescription = "从色板删除 " + customToneAccessibilityName(argb)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
    }
}

/** 色板末尾的「+」：把当前色加入色板；已存在则置灰（不重复添加）。 */
@Composable
private fun AddPaletteChip(enabled: Boolean, onClick: () -> Unit) {
    val outline = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = "加入色板" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(32.dp)
                .drawWithCache {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
                    val corner = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                    onDrawBehind {
                        drawRoundRect(
                            color = outline,
                            style = Stroke(width = 1.5.dp.toPx(), pathEffect = dash),
                            cornerRadius = corner,
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.Add,
                contentDescription = null,
                tint = if (enabled) outline else outline.copy(alpha = DisabledAlpha),
                modifier = Modifier.size(16.dp),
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
 * 语义上补齐 `progressBarRangeInfo` + `setProgress`：自绘滑杆不补这两个，TalkBack 既读不出值也调不动。
 */
@Composable
/**
 * 一条取色滑杆。
 *
 * @param label 可见文案
 * @param value 当前值
 * @param range 取值范围（端点即滑块两端）
 * @param description 无障碍朗读名，默认与可见文案相同；可见文案是「饱和度」而朗读名沿用「饱和」时单独传
 * @param trackOf 轨道渐变色，随当前色变化
 * @param onChange 拖动/点击时回调新值
 */
private fun ToneSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    description: String = label,
    trackOf: () -> List<Color>,
    onChange: (Float) -> Unit,
) {
    // pointerInput 的 block 只在 key 变化时重启，**启动时捕获的 lambda 会一直用旧的**。
    // 面板切换主色调时状态对象会被换掉，旧 lambda 仍在写已被丢弃的旧对象 —— 滑杆表现为「拖不动」
    // （用户报障：选中主色调后色相无法调整）。必须走 rememberUpdatedState 读最新回调。
    val currentOnChange by rememberUpdatedState(onChange)
    // 轨道几何：把手半径 10dp，轨道两端留出把手宽度，避免把手凸出容器
    val thumbRadius = 10.dp
    val trackHeight = 8.dp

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
            maxLines = 1,
            modifier = Modifier.width(52.dp),
        )
        val outline = MaterialTheme.colorScheme.onSurfaceVariant
        val surface = MaterialTheme.colorScheme.surfaceContainerHigh
        Box(
            Modifier
                .weight(1f)
                .height(40.dp)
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
                    contentDescription = description
                    progressBarRangeInfo = ProgressBarRangeInfo(value, range)
                    setProgress { target ->
                        currentOnChange(target.coerceIn(range.start, range.endInclusive))
                        true
                    }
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
                    cornerRadius = CornerRadius(h / 2f),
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
    listOf(colorOf(hue, ToneSatMin, value), colorOf(hue, 1f, value))

private fun valueTrack(hue: Float, sat: Float): List<Color> =
    listOf(colorOf(hue, sat, ToneValueMin), colorOf(hue, sat, 1f))

// ---------- 颜色换算：只服务本文件的矩阵与滑杆，宿主取色仍走 material-kolor ----------

private fun hsvOf(color: Color): FloatArray {
    val argb = color.toArgb()
    val hsv = FloatArray(3)
    AndroidColor.RGBToHSV((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF, hsv)
    return hsv
}

private fun colorOf(hue: Float, sat: Float, value: Float): Color =
    Color(AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)))

private fun argbOf(color: Color): Int = color.toArgb() and 0xFFFFFF

private fun formatHex(argb: Int): String = "#" + String.format("%06X", argb and 0xFFFFFF)

/**
 * 「色调」入口行（外观 → 主题颜色）：左侧标题「色调」，右侧「色值(左) → 色块(右) → 箭头」，
 * 点击打开 [ToneEditorDialog]。莫奈开/主色调关时置灰（[enabled]=false，连点击一并封掉）。
 *
 * [hint] 非空时在「色调」下方补一行副标题（莫奈开启时是「由壁纸决定」）：此时色调不参与取色，
 * 与其留一个灰行让人猜，不如直接说明来源。
 */
@Composable
fun ToneColorRow(
    hex: String,
    swatch: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    hint: String? = null,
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
        Column(Modifier.weight(1f)) {
            Text("色调", style = MaterialTheme.typography.bodyLarge)
            if (hint != null) {
                Text(
                    hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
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
