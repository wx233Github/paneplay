package com.example.videocompare.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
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
    crashReportAvailable: Boolean,
    onExportCrashReport: () -> Unit,
    onExportRuntimeLog: () -> Unit,
    onMarkLog: () -> Unit,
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
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    DecoderMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = mode == decoderMode,
                            onClick = { onDecoderModeChange(mode) },
                            // 选中态不显示默认勾图标（用户拍板：全应用选中态去勾）
                            icon = { },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = DecoderMode.entries.size),
                        ) { Text(mode.label) }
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
            HorizontalDivider()
            SettingsSection("外观") {
                SettingLabel("明暗模式")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    ThemeMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = mode == themeMode,
                            onClick = { onThemeModeChange(mode) },
                            // 选中态不显示默认勾图标（用户拍板：全应用选中态去勾）
                            icon = { },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = ThemeMode.entries.size),
                        ) { Text(mode.label) }
                    }
                }
                SettingLabel("配色方案", Modifier.padding(top = 4.dp, bottom = 4.dp))
                PaletteSwatchGrid(palette) { onPaletteChange(it) }
                SettingLabel("屏幕方向", Modifier.padding(top = 4.dp, bottom = 4.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    listOf(
                        "跟随设备" to android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                        "竖屏" to android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
                        "横屏" to android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
                    ).forEachIndexed { index, (label, value) ->
                        SegmentedButton(
                            selected = screenOrientation == value,
                            onClick = { onScreenOrientationChange(value) },
                            icon = { },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = 3),
                        ) { Text(label) }
                    }
                }
            }
            HorizontalDivider()
            SettingsSection("诊断") {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("崩溃报告", style = MaterialTheme.typography.bodyLarge)
                        // 基准恒显「最近 1 条」副文本，无报告时也显示
                        Text("最近 1 条", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onExportCrashReport, enabled = crashReportAvailable) { Text("导出") }
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("运行日志", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (recording) "记录中 · 最近 ${RuntimeLog.CAP} 条" else "手动开启记录 · 最近 ${RuntimeLog.CAP} 条",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = recording, onCheckedChange = { recording = it })
                    TextButton(
                        onClick = onExportRuntimeLog,
                        enabled = recording,
                    ) { Text("导出") }
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("打点", style = MaterialTheme.typography.bodyLarge)
                        Text("取证时标记关键动作，方便日志回看定位", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onMarkLog, enabled = recording) { Text("打点") }
                }
            }
            HorizontalDivider()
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
            exportFeedback?.let { message ->
                AlertDialog(
                    onDismissRequest = onDismissExportFeedback,
                    title = { Text("诊断导出") },
                    text = { Text(message) },
                    confirmButton = {
                        TextButton(onClick = onDismissExportFeedback) { Text("确定") }
                    },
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
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge.copy(
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            ),
            modifier = Modifier.padding(bottom = 6.dp),
        )
        content()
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
