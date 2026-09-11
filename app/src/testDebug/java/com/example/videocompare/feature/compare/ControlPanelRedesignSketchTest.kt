package com.example.videocompare.feature.compare

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.videocompare.ui.theme.VideoCompareTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 控制面板重新设计草图（离线渲染，不改产品代码）。
 *
 * 三个方案内容完全一致（同步/播放与显示/画面覆盖的全部条目），只有**结构**不同；
 * 每个方案在渲染时量出内容高度并打印，用来和现有面板的 568dp 对比。
 * 跑法：`./gradlew testDebugUnitTest --tests "*ControlPanelRedesignSketchTest*" -Proborazzi.test.record=true`
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
class ControlPanelRedesignSketchTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun capture(name: String, content: @Composable (onHeight: (Int) -> Unit) -> Unit) {
        var heightPx = 0
        composeRule.setContent {
            VideoCompareTheme {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .onGloballyPositioned { heightPx = it.size.height },
                ) {
                    content { heightPx = it }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/roborazzi/redesign-$name.png")
        val dp = with(composeRule.density) { heightPx.toDp().value }
        println("REDESIGN_HEIGHT $name = ${dp}dp")
    }

    // ---------------------------------------------------------------- 共用积木

    /** 一行：标签左、控件右（紧凑形态）。 */
    @Composable
    private fun InlineRow(label: String, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(84.dp))
            content()
        }
    }

    @Composable
    private fun Seg(options: List<String>, selected: Int, modifier: Modifier = Modifier) {
        SingleChoiceSegmentedButtonRow(modifier) {
            options.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = index == selected,
                    onClick = {},
                    icon = {},
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                ) { Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 1) }
            }
        }
    }

    @Composable
    private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(
                    "%.1fx".format(value),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(value = value, onValueChange = {}, valueRange = range, steps = steps)
        }
    }

    @Composable
    private fun SwitchRow(label: String, hint: String = "", checked: Boolean) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyMedium)
                if (hint.isNotEmpty()) {
                    Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Switch(checked = checked, onCheckedChange = {})
        }
    }

    @Composable
    private fun SmallIcon(icon: ImageVector, tint: androidx.compose.ui.graphics.Color, size: Int = 16) {
        Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).clickable {}, contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(size.dp))
        }
    }

    @Composable
    private fun OffsetRow(index: Int, offsetMs: Long) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("视频 ${index + 1}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(60.dp))
            Text(
                "%+dms".format(offsetMs),
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            SmallIcon(Icons.Default.ChevronLeft, MaterialTheme.colorScheme.onSurfaceVariant)
            SmallIcon(Icons.Default.ChevronRight, MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    @Composable
    private fun LoopBlock(compact: Boolean) {
        if (compact) {
            InlineRow("区间循环") {
                Text(
                    "00:12 → 00:20",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                SmallIcon(Icons.Default.Flag, MaterialTheme.colorScheme.onSurfaceVariant)
                SmallIcon(Icons.Default.Waves, MaterialTheme.colorScheme.onSurfaceVariant)
                SmallIcon(Icons.Default.Add, MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("区间循环", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(
                    "00:12 → 00:20",
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
                SmallIcon(Icons.Default.Flag, MaterialTheme.colorScheme.primary)
                SmallIcon(Icons.Default.Waves, MaterialTheme.colorScheme.primary)
                SmallIcon(Icons.Default.Add, MaterialTheme.colorScheme.primary)
            }
        }
    }

    // ---------------------------------------------------------------- 方案 A：紧凑行内

    @Composable
    private fun OptionA(onHeight: (Int) -> Unit) {
        var h = 0
        Column(
            Modifier.fillMaxWidth()
                .onGloballyPositioned { h = it.size.height; onHeight(h) }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text("控制面板", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 6.dp))

            SectionLabel("同步")
            InlineRow("参考路") {
                Text(
                    "视频 1 · REF",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
            }
            OffsetRow(1, 100L)
            OffsetRow(2, -40L)
            OffsetRow(3, 0L)
            LoopBlock(compact = true)
            Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("同步恢复", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = {}, contentPadding = PaddingValues(horizontal = 14.dp)) { Text("恢复对齐") }
            }

            Spacer(Modifier.height(10.dp))
            SectionLabel("播放与显示")
            InlineRow("布局") { Seg(listOf("分屏", "紧凑同屏", "同画布", "整帧"), 0, Modifier.weight(1f)) }
            InlineRow("步进") {
                Seg(listOf("时间", "逐帧"), 0, Modifier.width(140.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) { Seg(listOf("5s", "10s", "30s", "60s"), 0, Modifier.fillMaxWidth()) }
            }
            SliderRow("速度", 1f, 0.5f..2f, 2)
            SliderRow("长按快进", 2f, 2f..8f, 5)

            Spacer(Modifier.height(10.dp))
            SectionLabel("画面覆盖")
            SwitchRow("视频标识与参数", "角色、分辨率、编码", true)
            SwitchRow("性能覆盖", "fps 与漂移", false)
            SwitchRow("缓冲统计", "重缓冲次数与时长", false)
            InlineRow("重置统计") {
                TextButton(onClick = {}, modifier = Modifier.weight(1f, fill = false)) { Text("重置") }
            }
        }
    }

    @Composable
    private fun SectionLabel(text: String) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 2.dp, top = 6.dp, bottom = 2.dp),
        )
    }

    // ---------------------------------------------------------------- 方案 B：按频率分区

    @Composable
    private fun OptionB(onHeight: (Int) -> Unit) {
        var h = 0
        Column(
            Modifier.fillMaxWidth()
                .onGloballyPositioned { h = it.size.height; onHeight(h) }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text("控制面板", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 6.dp))

            // 常用区：无分组标题，直接最高优先级三项
            InlineRow("布局") { Seg(listOf("分屏", "紧凑同屏", "同画布", "整帧"), 0, Modifier.weight(1f)) }
            SliderRow("速度", 1f, 0.5f..2f, 2)
            Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("全部路对齐", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = {}, contentPadding = PaddingValues(horizontal = 14.dp)) { Text("恢复对齐") }
            }

            GroupHead("逐路", Icons.Default.Sync)
            InlineRow("参考路") {
                Text(
                    "视频 1 · REF",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
            }
            OffsetRow(1, 100L)
            OffsetRow(2, -40L)
            OffsetRow(3, 0L)
            LoopBlock(compact = true)

            GroupHead("播放细节", Icons.Default.Tune)
            InlineRow("步进") {
                Seg(listOf("时间", "逐帧"), 0, Modifier.width(140.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) { Seg(listOf("5s", "10s", "30s", "60s"), 0, Modifier.fillMaxWidth()) }
            }
            SliderRow("长按快进", 2f, 2f..8f, 5)

            GroupHead("覆盖与统计", Icons.Default.Visibility)
            SwitchRow("视频标识与参数", "角色、分辨率、编码", true)
            SwitchRow("性能覆盖", "fps 与漂移", false)
            SwitchRow("缓冲统计", "重缓冲次数与时长", false)
            InlineRow("重置统计") { TextButton(onClick = {}) { Text("重置") } }
        }
    }

    @Composable
    private fun GroupHead(text: String, icon: ImageVector) {
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }

    // ---------------------------------------------------------------- 方案 C：折叠分组卡

    @Composable
    private fun OptionC(onHeight: (Int) -> Unit) {
        var h = 0
        var open by remember { mutableStateOf(0) }
        Column(
            Modifier.fillMaxWidth()
                .onGloballyPositioned { h = it.size.height; onHeight(h) }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "控制面板",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
            )
            FoldCard("同步", Icons.Default.Sync, open == 0, onToggle = { open = 0 }) {
                InlineRow("参考路") {
                    Text(
                        "视频 1 · REF",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    )
                }
                OffsetRow(1, 100L)
                OffsetRow(2, -40L)
                OffsetRow(3, 0L)
                LoopBlock(compact = true)
                Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("同步恢复", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = {}, contentPadding = PaddingValues(horizontal = 14.dp)) { Text("恢复对齐") }
                }
            }
            FoldCard("播放与显示", Icons.Default.Tune, open == 1, onToggle = { open = 1 }) {
                InlineRow("布局") { Seg(listOf("分屏", "紧凑同屏", "同画布", "整帧"), 0, Modifier.weight(1f)) }
                InlineRow("步进") {
                    Seg(listOf("时间", "逐帧"), 0, Modifier.width(140.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) { Seg(listOf("5s", "10s", "30s", "60s"), 0, Modifier.fillMaxWidth()) }
                }
                SliderRow("速度", 1f, 0.5f..2f, 2)
                SliderRow("长按快进", 2f, 2f..8f, 5)
            }
            FoldCard("画面覆盖", Icons.Default.Visibility, open == 2, onToggle = { open = 2 }) {
                SwitchRow("视频标识与参数", "角色、分辨率、编码", true)
                SwitchRow("性能覆盖", "fps 与漂移", false)
                SwitchRow("缓冲统计", "重缓冲次数与时长", false)
                InlineRow("重置统计") { TextButton(onClick = {}) { Text("重置") } }
            }
        }
    }

    @Composable
    private fun FoldCard(title: String, icon: ImageVector, expanded: Boolean, onToggle: () -> Unit, content: @Composable () -> Unit) {
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Row(
                Modifier.fillMaxWidth().height(48.dp).clickable { onToggle() }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(start = 8.dp))
                Icon(
                    Icons.Default.ExpandMore,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) { content() }
            }
        }
    }

    // ---------------------------------------------------------------- 出图

    @Test
    fun optionInline() = capture("a-inline") { OptionA(it) }

    @Test
    fun optionByFrequency() = capture("b-byfreq") { OptionB(it) }

    @Test
    fun optionFolding() = capture("c-folding") { OptionC(it) }
}
