package com.example.videocompare.feature.compare

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.videocompare.session.LoopRange
import com.example.videocompare.ui.theme.VideoCompareTheme
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 反馈行呈现方案 A/B 对照图（临时原型，非回归门）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PanelFeedbackVariantTest {
    private val longMessage = "已添加循环 00:11 → 00:41，到终点自动回跳"

    @Composable
    private fun fakePanel(variant: String) {
        VideoCompareTheme {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("控制面板", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    }
                    if (variant == "A") {
                        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(longMessage, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                            TextButton(onClick = {}) { Text("撤销", style = MaterialTheme.typography.labelMedium) }
                        }
                    }
                    FoldSectionStub("同步", expanded = true, overlay = if (variant == "B") longMessage else null) {
                        // 循环行的模拟形态（与真实面板同构）
                        FakeRows()
                    }
                    FoldSectionStub("播放与显示") { }
                    FoldSectionStub("视频标识") { }
                }
            }
        }
    }

    @Composable
    private fun FoldSectionStub(
        title: String,
        expanded: Boolean = false,
        overlay: String? = null,
        content: @Composable () -> Unit,
    ) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Sync, null, modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.size(8.dp))
                    Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                }
                if (expanded) content()
            }
            // 覆盖式反馈：贴卡片底部、不占布局高度（出现时下面的卡不动、卡片自身也不长高）
            if (overlay != null) {
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(min = 32.dp)
                        .background(MaterialTheme.colorScheme.inverseSurface)
                        .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(overlay, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.inverseOnSurface, modifier = Modifier.weight(1f))
                    TextButton(onClick = {}) { Text("撤销", style = MaterialTheme.typography.labelMedium) }
                }
            }
        }
    }

    @Composable
    private fun FakeRows() {
        listOf("视频 2", "视频 3", "视频 4").forEach { label ->
            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text("+0ms", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    @get:org.junit.Rule
    val composeRule = androidx.compose.ui.test.junit4.createComposeRule()

    @Test
    fun variantA() {
        composeRule.setContent { fakePanel("A") }
        composeRule.onRoot().captureRoboImage("build/roborazzi/feedback-A.png")
    }

    @Test
    fun variantB() {
        composeRule.setContent { fakePanel("B") }
        composeRule.onRoot().captureRoboImage("build/roborazzi/feedback-B.png")
    }
}
