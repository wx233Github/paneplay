package com.example.videocompare.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.videocompare.diagnostics.RuntimeLog
import com.example.videocompare.BuildConfig
import com.example.videocompare.playback.DecoderMode
import com.example.videocompare.ui.theme.ThemeMode

/**
 * 设置弹窗是否打开（全局可见的最小状态）。
 *
 * 为什么需要它：位置轮询每 50ms 回写一次逻辑位置，会触发读该 state 的整页重组
 * （仓库已记录的面板掉帧主驱动），所以重浮层打开时要降到 250ms；但控制面板的开关
 * 在 MainActivity 手里，设置弹窗的开关却是各页面私有的 `remember`，主循环看不到，
 * 真机日志里设置页滑动段与面板段同一批热点。这里由弹窗内容自己登记开合，
 * 两个宿主页（项目库 / 对比页）共用同一份实现，弹窗关闭自动撤销。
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

/**
 * 共享设置弹窗内容：首页与播放页唯一的设置实现。
 * 结构对齐 md3-live.html 基准 `.dialog`：surface-container-high 底、extraLarge 圆角、
 * 520dp 宽度上限、88dvh 高度上限内滚、组间分隔线、text 按钮 + filled「完成」。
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
    /** 视频表面手势开关（全局偏好，与解码方式同库） */
    gestureSettings: com.example.videocompare.playback.GestureSettings =
        com.example.videocompare.playback.GestureSettings(),
    onGestureSettingsChange: (com.example.videocompare.playback.GestureSettings) -> Unit = {},
    crashReportAvailable: Boolean,
    onExportCrashReport: () -> Unit,
    onExportRuntimeLog: () -> Unit,
    exportFeedback: String?,
    onDismissExportFeedback: () -> Unit,
    onOpenLicenses: () -> Unit,
    onDismiss: () -> Unit,
) {
    val maxDialogHeight = (LocalConfiguration.current.screenHeightDp * 0.88f).dp
    // 位置轮询降频门控（见 SettingsVisibility 注释）：弹窗存活期间登记，销毁即撤销
    DisposableEffect(Unit) {
        SettingsVisibility.isOpen = true
        onDispose { SettingsVisibility.isOpen = false }
    }
    // 运行日志手动开关：不持久化；导出成功后 MainActivity 置 enabled=false，
    // exportFeedback 变化时回读同步开关状态
    var recording by remember { mutableStateOf(RuntimeLog.enabled) }
    LaunchedEffect(recording) { RuntimeLog.enabled = recording }
    LaunchedEffect(exportFeedback) { recording = RuntimeLog.enabled }
    Surface(
        modifier = Modifier
            // 基准 .dialog 宽 min(520px, 100vw-24px)：两侧各留 12dp；用户拍板容器统一白色
            .padding(horizontal = 12.dp)
            // widthIn 必须在 fillMaxWidth 之前：反序时 fillMaxWidth 的最小宽与 max 冲突、min 赢，
            // 横屏会撑到 1200dp+ 溢出屏幕
            .widthIn(max = 520.dp)
            .fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(Modifier.heightIn(max = maxDialogHeight)) {
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp),
            ) {
            // 标题随内容滚动（用户拍板：不吸顶）
            Text(
                "设置",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp),
            )
            SettingsSection("播放") {
                SettingLabel("解码方式")
                ChoicePillGroup(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    DecoderMode.entries.forEach { mode ->
                        ChoicePill(mode.label, selected = mode == decoderMode, onClick = { onDecoderModeChange(mode) })
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("回到上次播放状态", style = MaterialTheme.typography.bodyMedium)
                        Text("重开会话时恢复到上次播放位置与独立态", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = resumeLastState, onCheckedChange = onResumeLastStateChange)
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("返回预测", style = MaterialTheme.typography.bodyMedium)
                        Text("返回手势中预览播放器或项目库", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = predictiveBackEnabled, onCheckedChange = onPredictiveBackEnabledChange)
                }
            }
            SettingsSection("外观") {
                SettingLabel("明暗模式")
                ChoicePillGroup(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        ChoicePill(mode.label, selected = mode == themeMode, onClick = { onThemeModeChange(mode) })
                    }
                }
                SettingLabel("配色方案", Modifier.padding(top = 4.dp, bottom = 4.dp))
                PaletteDotRow(selected = palette, onSelect = onPaletteChange)
                SettingLabel("屏幕方向", Modifier.padding(top = 4.dp, bottom = 4.dp))
                ChoicePillGroup(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    listOf(
                        "跟随设备" to android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                        "竖屏" to android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
                        "横屏" to android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
                    ).forEach { (label, value) ->
                        ChoicePill(label, selected = screenOrientation == value, onClick = { onScreenOrientationChange(value) })
                    }
                }
            }
            // 手势默认收起：内容长（7 个开关 + 一个选择器），常开会把设置页拉成一屏滚动，
            // 而它属于「偶尔才调」的一组。折叠语言与控制面板一致（标题行整行可点 + 箭头）。
            var gesturesExpanded by remember { mutableStateOf(false) }
            // 折叠标题**兼任分组标题**：不再另起一行 SettingsSection("手势")，否则「手势」两行重复
            GestureFoldHeader(gesturesExpanded) { gesturesExpanded = !gesturesExpanded }
            Column(
                Modifier.fillMaxWidth().animateContentSize(
                    animationSpec = tween(220),
                ),
            ) {
            if (gesturesExpanded) {
            Column(Modifier.fillMaxWidth()) {
                SettingsSwitchRow(
                    "音量手势",
                    "右半屏上下滑动调该路音量",
                    gestureSettings.volumeEnabled,
                ) { onGestureSettingsChange(gestureSettings.copy(volumeEnabled = it)) }
                SettingsSwitchRow(
                    "亮度手势",
                    "左半屏上下滑动调屏幕亮度",
                    gestureSettings.brightnessEnabled,
                ) { onGestureSettingsChange(gestureSettings.copy(brightnessEnabled = it)) }
                SettingsSwitchRow(
                    "记住亮度级别",
                    "下次启动沿用亮度（默认不记，亮度是运行时工具）",
                    gestureSettings.rememberBrightness,
                ) { onGestureSettingsChange(gestureSettings.copy(rememberBrightness = it)) }
                SettingsSwitchRow(
                    "滑动可进退",
                    "左右滑动控制进度",
                    gestureSettings.seekEnabled,
                ) { onGestureSettingsChange(gestureSettings.copy(seekEnabled = it)) }
                SettingsSwitchRow(
                    "双指缩放",
                    "两根手指放大/缩小画面",
                    gestureSettings.pinchZoomEnabled,
                ) { onGestureSettingsChange(gestureSettings.copy(pinchZoomEnabled = it)) }
                SettingsSwitchRow(
                    "轻按两下可进退",
                    "双击屏幕左右边缘快退/快进",
                    gestureSettings.doubleTapSeekEnabled,
                ) { onGestureSettingsChange(gestureSettings.copy(doubleTapSeekEnabled = it)) }
                SettingLabel("轻按两下的时间延迟", Modifier.padding(top = 10.dp, bottom = 4.dp))
                ChoicePillGroup(Modifier.fillMaxWidth()) {
                    com.example.videocompare.playback.GestureSettings.doubleTapSeekOptionsSec.forEach { sec ->
                        ChoicePill(
                            "$sec 秒",
                            selected = gestureSettings.doubleTapSeekMs == sec * 1000L,
                            onClick = { onGestureSettingsChange(gestureSettings.copy(doubleTapSeekMs = sec * 1000L)) },
                        )
                    }
                }
                SettingsSwitchRow(
                    "轻按两下可播放 / 暂停",
                    "双击屏幕中央切换播放状态",
                    gestureSettings.doubleTapPlayEnabled,
                ) { onGestureSettingsChange(gestureSettings.copy(doubleTapPlayEnabled = it)) }
            }
            }
            }
            SettingsSection("诊断") {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("崩溃报告", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    // 无记录时按钮置灰而不说明原因会被当成坏了（用户报过「导不出去」），
                    // 所以状态直接写在按钮左边
                    Text(
                        if (crashReportAvailable) "" else "无记录",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onExportCrashReport, enabled = crashReportAvailable) { Text("导出") }
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("运行日志", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(
                        if (recording) "记录中" else "未开启",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // 状态文字与开关之间要有间距：出图实测两者贴在一起，开关像文字的一部分
                    Switch(
                        checked = recording,
                        onCheckedChange = { recording = it },
                        modifier = Modifier.padding(start = 8.dp),
                    )
                    TextButton(
                        onClick = onExportRuntimeLog,
                        enabled = recording,
                    ) { Text("导出") }
                }
            }
            SettingsSection("关于") {
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("版本", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(
                        buildVariantLabel(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("开源许可", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onOpenLicenses) { Text("查看") }
                }
            }
            }
            // 导出反馈原先弹一层 AlertDialog：导出个日志要点两次「确定」，而且 AGENTS 已记
            // 「Popup 层级低于 Dialog」——设置页里的反馈必须留在同一个 Dialog 窗口内。
            // 改内联在「完成」上方：只向下增长、不把上面的行顶走，且不挡任何控件。
            exportFeedback?.let { message ->
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .padding(horizontal = 18.dp),
                )
            }
            // 「完成」固定底部（footer），内容超高时不再被滚动吞掉
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 18.dp).padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(onClick = onDismiss) { Text("完成") }
            }
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(top = 14.dp, bottom = 6.dp)) {
        Text(
            title,
            // 分组标题降为次要色小字：主色小标题与页面里所有主色元素抢焦点，
            // 分组本身不是可操作项（控制面板同一条口径已经走过一遍）
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        content()
    }
}

/** 设置页可折叠分组的标题行（整行可点，右侧箭头随展开旋转，与控制面板同语言）。 */
@Composable
private fun GestureFoldHeader(expanded: Boolean, onToggle: () -> Unit) {
    Row(
        // 与 SettingsSection 同分段间距（上 14 / 下 6），使折叠标题读起来就是一个分组标题
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 6.dp)
            .heightIn(min = 48.dp)
            .clickable(onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "手势",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            if (expanded) "收起" else "展开",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Icon(
            androidx.compose.material.icons.Icons.Default.ExpandMore,
            contentDescription = if (expanded) "收起手势" else "展开手势",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(20.dp)
                .rotate(if (expanded) 180f else 0f),
        )
    }
}

/** 设置页的「标题 + 说明 + 开关」行（与面板同形）。 */
@Composable
private fun SettingsSwitchRow(
    title: String,
    hint: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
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
