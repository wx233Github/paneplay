package com.example.videocompare.ui.theme

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.videocompare.BuildConfig
import com.example.videocompare.diagnostics.RuntimeLog
import com.example.videocompare.playback.DecoderMode

/**
 * 设置弹窗是否打开（全局可见的最小状态）。
 *
 * 为什么需要它：位置轮询每 50ms 回写一次逻辑位置，会触发读该 state 的整页重组
 * （仓库已记录的面板掉帧主驱动），所以重浮层打开时要降到 250ms；但控制面板的开关
 * 在 MainActivity 手里，设置弹窗的开关却是各页面私有的 `remember`，主循环看不到，
 * 真机日志里设置页滑动段与面板段同一批热点。这里由弹窗内容自己登记开合，
 * 两个宿主页（项目库 / 对比页）共用同一份实现，弹窗关闭自动撤销。
 *
 * ⚠ 登记点必须在**弹窗最外层**（导航首页/二级页的共同父级）：挂到某一页上时，
 * 切页会把整段降频一起撤销。
 */
object SettingsVisibility {
    @Volatile
    var isOpen: Boolean = false
}

/**
 * 版本行：带上构建变体。
 *
 * 为什么必须显示它：`quick`（debuggable）与 `perf`（非 debuggable）外观、versionCode
 * 完全一致，但界面响应差 2~4 倍。不看变体就分不清手上是哪个包，性能结论会错到
 * 「拿 debug 包判卡顿」那种程度（本项目真踩过）。
 */
fun buildVariantLabel(): String = BuildConfig.VERSION_NAME + " · " + BuildConfig.BUILD_TYPE

/** 设置分组：首页一张导航卡 = 一个二级页。顺序即首页顺序。 */
enum class SettingsGroup(val title: String, val summary: String, val icon: ImageVector) {
    PLAYBACK("播放", "解码方式、回到上次播放状态、返回预测", Icons.Default.PlayArrow),
    APPEARANCE("外观", "明暗模式、配色方案、屏幕方向", Icons.Default.Palette),
    GESTURES("手势", "音量、亮度、进退、缩放、双击", Icons.Default.TouchApp),
    DIAGNOSTICS("诊断", "崩溃报告、运行日志", Icons.Default.BugReport),
    ABOUT("关于", "版本、开源许可", Icons.Default.Info),
}

/**
 * 共享设置弹窗内容：**首页（一卡一类的导航列表）+ 二级页**，首页与播放页唯一的设置实现。
 *
 * 形态 2026-09-14 按参考图重做：导航首页 → 二级页；组内容装在 `surfaceContainerHigh`
 * 圆角卡里（原先是无框小标题靠留白分段）。弹窗外壳不变：520dp 宽度上限、88dvh 内滚、
 * `shapes.extraLarge` 圆角、底部固定「完成」。
 *
 * **手势分组原先「默认收起」是被删掉的**：那把长内容压进单页的权宜之计；二级页本身就是
 * 收纳层，再套一层折叠是两层抽屉，所以 `gesturesExpanded` 及其动画一并删除（设置项一项不少）。
 *
 * ⚠ 参数表是这个页面与 `MainActivity` 之间的完整契约，**注释已压缩**：每项归属哪个二级页
 * 见 `SettingsGroup`，逐项含义见各 Section 实现（`PlaybackSection`/`AppearanceSection`/
 * `GesturesSection`/`DiagnosticsSection`/`AboutSection`），不要在这里再抄一遍。
 * 宿主调用点：`HomeScreen:191`、`CompareScreen:1050`。
 */
@Composable
fun SettingsDialogContent(
    decoderMode: DecoderMode,
    onDecoderModeChange: (DecoderMode) -> Unit,
    resumeLastState: Boolean,
    onResumeLastStateChange: (Boolean) -> Unit,
    predictiveBackEnabled: Boolean,
    onPredictiveBackEnabledChange: (Boolean) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    palette: AppPalette,
    onPaletteChange: (AppPalette) -> Unit,
    screenOrientation: Int,
    onScreenOrientationChange: (Int) -> Unit,
    /** 视频表面手势开关（全局偏好，与解码方式同库）；不可给默认值：漏传必须编译失败 */
    gestureSettings: com.example.videocompare.playback.GestureSettings,
    onGestureSettingsChange: (com.example.videocompare.playback.GestureSettings) -> Unit,
    crashReportAvailable: Boolean,
    onExportCrashReport: () -> Unit,
    onExportRuntimeLog: () -> Unit,
    exportFeedback: String?,
    onDismissExportFeedback: () -> Unit,
    onOpenLicenses: () -> Unit,
    onDismiss: () -> Unit,
) {
    val maxDialogHeight = (LocalConfiguration.current.screenHeightDp * 0.88f).dp
    // 位置轮询降频门控（见 SettingsVisibility 注释）：挂在最外层，切子页不撤销
    DisposableEffect(Unit) {
        SettingsVisibility.isOpen = true
        onDispose { SettingsVisibility.isOpen = false }
    }
    // 运行日志手动开关：不持久化；导出成功后 MainActivity 置 enabled=false，
    // exportFeedback 变化时回读同步开关状态
    var recording by remember { mutableStateOf(RuntimeLog.enabled) }
    LaunchedEffect(recording) { RuntimeLog.enabled = recording }
    LaunchedEffect(exportFeedback) { recording = RuntimeLog.enabled }

    var currentGroup by remember { mutableStateOf<SettingsGroup?>(null) }
    // 二级页的返回 = 回首页；首页再返回才交给系统关闭弹窗（弹窗本体的 onDismissRequest）
    BackHandler(enabled = currentGroup != null) { currentGroup = null }

    Surface(
        modifier = Modifier
            // 基准 .dialog 宽 min(520px, 100vw-24px)：两侧各留 12dp
            .padding(horizontal = 12.dp)
            // widthIn 必须在 fillMaxWidth 之前：反序时 fillMaxWidth 的最小宽与 max 冲突、min 赢，
            // 横屏会撑到 1200dp+ 溢出屏幕
            .widthIn(max = 520.dp)
            .fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(Modifier.heightIn(max = maxDialogHeight)) {
            Crossfade(
                targetState = currentGroup,
                animationSpec = tween(180),
                modifier = Modifier.weight(1f, fill = false),
                label = "settingsPage",
            ) { group ->
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (group == null) {
                        SettingsHome(onOpen = { currentGroup = it })
                    } else {
                        SettingsSubPage(
                            group = group,
                            onBack = { currentGroup = null },
                            decoderMode = decoderMode,
                            onDecoderModeChange = onDecoderModeChange,
                            resumeLastState = resumeLastState,
                            onResumeLastStateChange = onResumeLastStateChange,
                            predictiveBackEnabled = predictiveBackEnabled,
                            onPredictiveBackEnabledChange = onPredictiveBackEnabledChange,
                            themeMode = themeMode,
                            onThemeModeChange = onThemeModeChange,
                            palette = palette,
                            onPaletteChange = onPaletteChange,
                            screenOrientation = screenOrientation,
                            onScreenOrientationChange = onScreenOrientationChange,
                            gestureSettings = gestureSettings,
                            onGestureSettingsChange = onGestureSettingsChange,
                            crashReportAvailable = crashReportAvailable,
                            onExportCrashReport = onExportCrashReport,
                            onExportRuntimeLog = onExportRuntimeLog,
                            recording = recording,
                            onRecordingChange = { recording = it },
                            onOpenLicenses = onOpenLicenses,
                        )
                    }
                }
            }
            // 导出反馈所在的诊断子页自己显示（留在 Dialog 窗口内，不能用 Popup/Snackbar：
            // 层级低于 Dialog 窗口，设置页开着时提示会被整个盖住等于没提示）
            if (currentGroup == SettingsGroup.DIAGNOSTICS && exportFeedback != null) {
                Text(
                    exportFeedback,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .padding(horizontal = 18.dp),
                )
            }
            // 「完成」固定底部（footer），内容超高时不再被滚动吞掉；两层都在
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 18.dp).padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(onClick = onDismiss) { Text("完成") }
            }
        }
    }
}

/** 设置首页：一段一类的分段列表，整段可点。 */
@Composable
private fun SettingsHome(onOpen: (SettingsGroup) -> Unit) {
    Text(
        "设置",
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 8.dp),
    )
    // ⚠ 必须走 SettingsSegmentColumn（带 3dp 段间距）：直接塞进普通 Column 时段与段相连，
    // 只有相邻边界抗锯齿的一线浅色，看起来仍是一整块——「首末大圆角、中间小圆角」就白做了
    Column(Modifier.padding(horizontal = 12.dp)) {
        SettingsSegmentColumn {
            SettingsGroup.entries.forEachIndexed { index, group ->
                SettingsSegment(index = index, count = SettingsGroup.entries.size, onClick = { onOpen(group) }) {
                    Row(
                        Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(group.icon, null, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(group.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                group.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForwardIos,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 二级页：返回行 + 该组内容（内容装在卡片里）。 */
@Composable
private fun SettingsSubPage(
    group: SettingsGroup,
    onBack: () -> Unit,
    decoderMode: DecoderMode,
    onDecoderModeChange: (DecoderMode) -> Unit,
    resumeLastState: Boolean,
    onResumeLastStateChange: (Boolean) -> Unit,
    predictiveBackEnabled: Boolean,
    onPredictiveBackEnabledChange: (Boolean) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    palette: AppPalette,
    onPaletteChange: (AppPalette) -> Unit,
    screenOrientation: Int,
    onScreenOrientationChange: (Int) -> Unit,
    gestureSettings: com.example.videocompare.playback.GestureSettings,
    onGestureSettingsChange: (com.example.videocompare.playback.GestureSettings) -> Unit,
    crashReportAvailable: Boolean,
    onExportCrashReport: () -> Unit,
    onExportRuntimeLog: () -> Unit,
    recording: Boolean,
    onRecordingChange: (Boolean) -> Unit,
    onOpenLicenses: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 6.dp, end = 18.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回设置", modifier = Modifier.size(20.dp))
        }
        Text(
            group.title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.weight(1f),
        )
    }
    Column(Modifier.padding(horizontal = 12.dp)) {
        when (group) {
            SettingsGroup.PLAYBACK -> PlaybackSection(
                decoderMode, onDecoderModeChange,
                resumeLastState, onResumeLastStateChange,
                predictiveBackEnabled, onPredictiveBackEnabledChange,
            )
            SettingsGroup.APPEARANCE -> AppearanceSection(
                themeMode, onThemeModeChange, palette, onPaletteChange,
                screenOrientation, onScreenOrientationChange,
            )
            SettingsGroup.GESTURES -> GesturesSection(gestureSettings, onGestureSettingsChange)
            SettingsGroup.DIAGNOSTICS -> DiagnosticsSection(
                crashReportAvailable, onExportCrashReport, onExportRuntimeLog,
                recording, onRecordingChange,
            )
            SettingsGroup.ABOUT -> AboutSection(onOpenLicenses)
        }
    }
}

/**
 * 设置列表的「段」：**首段圆上两角、末段圆下两角，中间段四角都是 4dp**。
 *
 * 来自参考图的实测（`img01`，1440 宽 / 3x，用最小二乘拟合圆角半径）：段间距 8px =
 * **2.7dp**，首段上角 / 末段下角 **≈18dp**（raw 55px），中间所有角 **≈6dp**（raw 18px）。
 * 也就是说整屏读起来是**一条列表被细缝分成若干段**，而不是一叠各自独立的卡片——每张卡都给自己画 24dp 圆角时，视觉上会散成
 * 5 张浮卡（本项目改前就是这样）。
 *
 * 实现上不做「嵌套容器 + 内部行」，而是**每一行本身就是一段**：段与段之间只有 3dp，
 * 圆角按位置取，于是首末自动成外框。
 */
@Composable
private fun SettingsSegment(
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = segmentShape(index, count)
    val color = MaterialTheme.colorScheme.surfaceContainerHigh
    val body: @Composable () -> Unit = { Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { content() } }
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = shape, color = color) { body() }
    } else {
        Surface(modifier = modifier.fillMaxWidth(), shape = shape, color = color) { body() }
    }
}

/**
 * 段圆角：首段上两角、末段下两角 16dp（= 本主题 `shapes.large`），其余一律 8dp
 * （= `shapes.small`）。
 *
 * 数值直接与 token 对齐而不是另定一套：参考图实测首末角 ≈18dp、中间角 ≈6dp，
 * 最接近仓库既有的 large/small 两档；另写「24+6」会与外层弹窗、底部按钮的圆角体系脱钩。
 * （写成常量而非读 `MaterialTheme.shapes`：本函数不是 `@Composable`。）
 */
private fun segmentShape(index: Int, count: Int): RoundedCornerShape {
    val outer = 16.dp
    val inner = 8.dp
    return RoundedCornerShape(
        topStart = if (index == 0) outer else inner,
        topEnd = if (index == 0) outer else inner,
        bottomStart = if (index == count - 1) outer else inner,
        bottomEnd = if (index == count - 1) outer else inner,
    )
}

/** 段列表的容器：段间 3dp（参考图实测 2.7dp）。 */
@Composable
private fun SettingsSegmentColumn(content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { content() }
}

@Composable
private fun PlaybackSection(
    decoderMode: DecoderMode,
    onDecoderModeChange: (DecoderMode) -> Unit,
    resumeLastState: Boolean,
    onResumeLastStateChange: (Boolean) -> Unit,
    predictiveBackEnabled: Boolean,
    onPredictiveBackEnabledChange: (Boolean) -> Unit,
) {
    // 每项各自一段：段与段之间只有 3dp，等同参考图里「一条列表被细缝分成若干段」
    SettingsSegmentColumn {
        SettingsSegment(index = 0, count = 3) {
            SettingLabel("解码方式")
            ChoiceBlockGroup(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                DecoderMode.entries.forEach { mode ->
                    ChoiceBlock(mode.label, selected = mode == decoderMode, onClick = { onDecoderModeChange(mode) })
                }
            }
        }
        SettingsSegment(index = 1, count = 3) {
            SettingsSwitchRow("回到上次播放状态", "重开会话时恢复到上次播放位置与独立态", resumeLastState, onResumeLastStateChange)
        }
        SettingsSegment(index = 2, count = 3) {
            SettingsSwitchRow("返回预测", "返回手势中预览播放器或项目库", predictiveBackEnabled, onPredictiveBackEnabledChange)
        }
    }
}

@Composable
private fun AppearanceSection(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    palette: AppPalette,
    onPaletteChange: (AppPalette) -> Unit,
    screenOrientation: Int,
    onScreenOrientationChange: (Int) -> Unit,
) {
    SettingsSegmentColumn {
        SettingsSegment(index = 0, count = 3) {
            SettingLabel("明暗模式")
            ChoiceBlockGroup(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                ThemeMode.entries.forEach { mode ->
                    ChoiceBlock(mode.label, selected = mode == themeMode, onClick = { onThemeModeChange(mode) })
                }
            }
        }
        SettingsSegment(index = 1, count = 3) {
            SettingLabel("配色方案")
            PaletteDotRow(selected = palette, onSelect = onPaletteChange)
        }
        SettingsSegment(index = 2, count = 3) {
            SettingLabel("屏幕方向")
            ChoiceBlockGroup(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                listOf(
                    "跟随设备" to android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                    "竖屏" to android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
                    "横屏" to android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
                ).forEach { (label, value) ->
                    ChoiceBlock(label, selected = screenOrientation == value, onClick = { onScreenOrientationChange(value) })
                }
            }
        }
    }
}

/**
 * 手势组：原先默认收起（内容长、且属偶尔才调的一组）。
 *
 * 二级页本身就是收纳层，再套一层折叠是两层抽屉（用户口径同「子页不再折叠」），所以这里
 * 直接全量展开；设置项一个不少。
 */
@Composable
private fun GesturesSection(
    gestures: com.example.videocompare.playback.GestureSettings,
    onChange: (com.example.videocompare.playback.GestureSettings) -> Unit,
) {
    // 每项一段（与参考图一致：开关行各自成段、段间 3dp 细缝）
    val switches: List<Triple<String, String, Pair<Boolean, (Boolean) -> Unit>>> = listOf(
        Triple("音量手势", "右半屏上下滑动调该路音量", gestures.volumeEnabled to { v: Boolean -> onChange(gestures.copy(volumeEnabled = v)) }),
        Triple("亮度手势", "左半屏上下滑动调屏幕亮度", gestures.brightnessEnabled to { v: Boolean -> onChange(gestures.copy(brightnessEnabled = v)) }),
        Triple("记住亮度级别", "下次启动沿用亮度（默认不记，亮度是运行时工具）", gestures.rememberBrightness to { v: Boolean -> onChange(gestures.copy(rememberBrightness = v)) }),
        Triple("滑动可进退", "左右滑动控制进度", gestures.seekEnabled to { v: Boolean -> onChange(gestures.copy(seekEnabled = v)) }),
        Triple("双指缩放", "两根手指放大/缩小画面", gestures.pinchZoomEnabled to { v: Boolean -> onChange(gestures.copy(pinchZoomEnabled = v)) }),
        Triple("轻按两下可进退", "双击屏幕左右边缘快退/快进", gestures.doubleTapSeekEnabled to { v: Boolean -> onChange(gestures.copy(doubleTapSeekEnabled = v)) }),
    )
    val total = switches.size + 2
    SettingsSegmentColumn {
        switches.forEachIndexed { index, (title, hint, state) ->
            SettingsSegment(index = index, count = total) {
                SettingsSwitchRow(title, hint, state.first, state.second)
            }
        }
        SettingsSegment(index = switches.size, count = total) {
            SettingLabel("轻按两下的时间延迟")
            // 6 档在 320dp 上放不下：横向滚动兜底。横向滚动里 **不能均分**（无限宽约束下 weight 恒为 0）
            Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                ChoiceBlockGroup(distribute = false, itemMinWidth = 72.dp) {
                    com.example.videocompare.playback.GestureSettings.doubleTapSeekOptionsSec.forEach { sec ->
                        ChoiceBlock(
                            "$sec 秒",
                            selected = gestures.doubleTapSeekMs == sec * 1000L,
                            onClick = { onChange(gestures.copy(doubleTapSeekMs = sec * 1000L)) },
                        )
                    }
                }
            }
        }
        SettingsSegment(index = switches.size + 1, count = total) {
            SettingsSwitchRow(
                "轻按两下可播放 / 暂停",
                "双击屏幕中央切换播放状态",
                gestures.doubleTapPlayEnabled,
            ) { onChange(gestures.copy(doubleTapPlayEnabled = it)) }
        }
    }
}

@Composable
private fun DiagnosticsSection(
    crashReportAvailable: Boolean,
    onExportCrashReport: () -> Unit,
    onExportRuntimeLog: () -> Unit,
    recording: Boolean,
    onRecordingChange: (Boolean) -> Unit,
) {
    SettingsSegmentColumn {
        SettingsSegment(index = 0, count = 2) {
            DiagnosticRow(label = "崩溃报告") {
                // 无记录时按钮置灰而不说明原因会被当成坏了（用户报过「导不出去」），
                // 所以状态直接写在按钮左边
                Text(
                    if (crashReportAvailable) "" else "无记录",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onExportCrashReport, enabled = crashReportAvailable) { Text("导出") }
            }
        }
        SettingsSegment(index = 1, count = 2) {
            DiagnosticRow(label = "运行日志") {
                Text(
                    if (recording) "记录中" else "未开启",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // 状态文字与开关之间要有间距：出图实测两者贴在一起，开关像文字的一部分
                Switch(
                    checked = recording,
                    onCheckedChange = onRecordingChange,
                    modifier = Modifier.padding(start = 8.dp),
                )
                TextButton(onClick = onExportRuntimeLog, enabled = recording) { Text("导出") }
            }
        }
    }
}

/** 诊断页的“标签 + 行尾控件”行（开关与状态文字都在行尾）。 */
@Composable
private fun DiagnosticRow(label: String, trailing: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun AboutSection(onOpenLicenses: () -> Unit) {
    SettingsSegmentColumn {
        SettingsSegment(index = 0, count = 2) {
            DiagnosticRow(label = "版本") {
                Text(
                    buildVariantLabel(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }
        SettingsSegment(index = 1, count = 2) {
            DiagnosticRow(label = "开源许可") {
                TextButton(onClick = onOpenLicenses) { Text("查看") }
            }
        }
    }
}

/** 设置页的「标题 + 说明 + 开关」行。 */
@Composable
private fun SettingsSwitchRow(
    title: String,
    hint: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SettingLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}
