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
 * 共享设置弹窗内容：首页与播放页唯一的设置实现。
 * 结构对齐 md3-live.html 基准 `.dialog`：surface-container-high 底、extraLarge 圆角、
 * 520dp 宽度上限、88dvh 高度上限内滚、组间分隔线、text 按钮 + filled「完成」。
 */
@Composable
fun SettingsDialogContent(
    decoderMode: DecoderMode,
    onDecoderModeChange: (DecoderMode) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    palette: AppPalette,
    onPaletteChange: (AppPalette) -> Unit,
    screenOrientation: Int,
    onScreenOrientationChange: (Int) -> Unit,
    crashReportAvailable: Boolean,
    onExportCrashReport: () -> Unit,
    onExportRuntimeLog: () -> Unit,
    exportFeedback: String?,
    onOpenLicenses: () -> Unit,
    onDismiss: () -> Unit,
) {
    val maxDialogHeight = (LocalConfiguration.current.screenHeightDp * 0.88f).dp
    // 运行日志手动开关：不持久化，重开对话框回读当前状态
    var recording by remember { mutableStateOf(RuntimeLog.enabled) }
    LaunchedEffect(recording) { RuntimeLog.enabled = recording }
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
            Text(
                "设置",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                // 基准 .dialog h2 吸顶
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp).padding(horizontal = 18.dp),
            )
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp),
            ) {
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
                            if (recording) "记录中 · 最近 400 条" else "手动开启记录 · 最近 400 条",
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
                if (exportFeedback != null) {
                    Text(
                        exportFeedback,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
            }
            HorizontalDivider()
            SettingsSection("关于") {
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("版本", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(
                        BuildConfig.VERSION_NAME,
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
