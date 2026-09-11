package com.example.videocompare.feature.compare

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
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
 * 面板**排布**方案对照（内容与当前已落地版完全一致，只有分组手段不同）。
 *
 * 当前版的「乱」来自：分组标题是次要色小字、无分隔线、上下仅 10dp 留白——
 * 视觉权重与正文行持平，20 行连成一坨。两套方案就是两种「把段落划出来」的做法：
 * - D 分组卡片：三个 tonal 圆角容器，标题在卡内；靠**容器边界**分段
 * - E 分隔与节奏：无容器，分组标题上方加分隔线 + 加大段间距；靠**线与留白**分段
 *
 * 跑法：`./gradlew testDebugUnitTest --tests "*ControlPanelVariantSketchTest*" -Proborazzi.test.record=true`
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
class ControlPanelVariantSketchTest {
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
                ) { content { heightPx = it } }
            }
        }
        composeRule.onRoot().captureRoboImage("build/roborazzi/variant-$name.png")
        val dp = with(composeRule.density) { heightPx.toDp().value }
        println("VARIANT_HEIGHT $name = ${dp}dp")
    }

    // ---------------------------------------------------------------- 共用行（内容与当前版一致）

    @Composable
    private fun RowIcon(icon: ImageVector, onClick: () -> Unit = {}) {
        IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }

    @Composable
    private fun LabeledRow(label: String, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(72.dp))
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
    private fun SliderBlock(label: String, value: String, v: Float, range: ClosedFloatingPointRange<Float>, steps: Int) {
        Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
            Slider(value = v, onValueChange = {}, valueRange = range, steps = steps)
        }
    }

    @Composable
    private fun SwitchBlock(label: String, hint: String, checked: Boolean) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyMedium)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = {})
        }
    }

    @Composable
    private fun SyncSection() {
        LabeledRow("参考路") {
            Text(
                "视频 1 · REF",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )
        }
        listOf("视频 2" to "+100ms", "视频 3" to "-40ms", "视频 4" to "+0ms").forEach { (n, o) ->
            LabeledRow(n) {
                Text(
                    o,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                RowIcon(Icons.Default.ChevronLeft)
                RowIcon(Icons.Default.ChevronRight)
                RowIcon(Icons.Default.Edit)
            }
        }
        LabeledRow("区间循环") {
            Text(
                "00:12 → 00:20",
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            RowIcon(Icons.Default.Flag)
            RowIcon(Icons.Default.SportsScore)
            RowIcon(Icons.Default.Add)
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "全部路重新对齐到逻辑位置",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(onClick = {}, contentPadding = PaddingValues(horizontal = 14.dp)) {
                Text("恢复对齐", style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    @Composable
    private fun PlaySection() {
        LabeledRow("布局") { Seg(listOf("分屏", "紧凑同屏", "同画布", "同画布整帧"), 0, Modifier.weight(1f)) }
        LabeledRow("步进模式") { Seg(listOf("时间", "逐帧"), 0, Modifier.weight(1f)) }
        LabeledRow("步长") {
            Seg(listOf("5s", "10s", "30s", "60s"), 0, Modifier.weight(1f))
            RowIcon(Icons.Default.MoreHoriz)
        }
        SliderBlock("速度", "(1.0x)", 1f, 0.5f..2f, 2)
        SliderBlock("长按快进", "(2.0x)", 2f, 2f..8f, 5)
    }

    @Composable
    private fun OverlaySection() {
        SwitchBlock("视频标识与参数", "角色、分辨率、编码", true)
        SwitchBlock("性能覆盖", "fps 与漂移", false)
        SwitchBlock("缓冲统计", "重缓冲次数与时长", false)
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "性能与缓冲统计",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = {}) {
                Text("重置", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    // ---------------------------------------------------------------- D：分组卡片（靠容器边界分段）

    @Composable
    private fun OptionD(onHeight: (Int) -> Unit) {
        var h = 0
        Column(
            Modifier.fillMaxWidth()
                .onGloballyPositioned { h = it.size.height; onHeight(h) }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "控制面板",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 2.dp, bottom = 2.dp),
            )
            GroupCard("同步") { SyncSection() }
            GroupCard("播放与显示") { PlaySection() }
            GroupCard("画面覆盖") { OverlaySection() }
        }
    }

    @Composable
    private fun GroupCard(title: String, content: @Composable () -> Unit) {
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 2.dp, top = 4.dp, bottom = 2.dp),
            )
            content()
        }
    }

    // ---------------------------------------------------------------- E：分隔线与节奏（靠线+留白分段）

    @Composable
    private fun OptionE(onHeight: (Int) -> Unit) {
        var h = 0
        Column(
            Modifier.fillMaxWidth()
                .onGloballyPositioned { h = it.size.height; onHeight(h) }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                "控制面板",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 2.dp, bottom = 8.dp),
            )
            DividerSection("同步") { SyncSection() }
            DividerSection("播放与显示") { PlaySection() }
            DividerSection("画面覆盖") { OverlaySection() }
        }
    }

    @Composable
    private fun DividerSection(title: String, content: @Composable () -> Unit) {
        Column(Modifier.fillMaxWidth()) {
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 2.dp, top = 10.dp, bottom = 4.dp),
            )
            content()
        }
    }

    // ---------------------------------------------------------------- 出图

    @Test
    fun optionCards() = capture("d-cards") { OptionD(it) }

    @Test
    fun optionDividers() = capture("e-dividers") { OptionE(it) }
}
