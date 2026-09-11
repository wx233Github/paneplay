package com.example.videocompare.feature.compare

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
 * 「整排软底片 + 独立胶囊」选择器形态对照（贴参考图，2026-09-11）。
 *
 * 与现有 `SingleChoiceSegmentedButtonRow` 的差别：
 * - 每个选项是**独立胶囊**，彼此有间距，不是缝在一起的分段条
 * - 整排铺一层软底（surfaceContainerHighest），选项未选中时透出这层底
 * - 选中项不靠竖线或边框区分，靠**填色片**
 *
 * 出两版形状：全圆角（50%）与 16dp（`shapes.large`，与工具栏胶囊同族）。两版都出
 * 浅色与深色两张，因为本项目有独立深色方案（不是自动反色）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
class ChoicePillSketchTest {
    @get:Rule
    val composeRule = createComposeRule()

    /** 选项胶囊：选中=primaryContainer 填色；未选中=透明（透出整排软底）。 */
    @Composable
    private fun ChoicePill(
        label: String,
        selected: Boolean,
        shape: Shape,
        modifier: Modifier = Modifier,
    ) {
        Box(
            modifier
                .height(40.dp)
                .clip(shape)
                .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                .clickable {},
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
    }

    /** 整排：外层软底槽 + 内 4dp 内边距 + 选项间距 4dp（参考图的「一整排软片」）。 */
    @Composable
    private fun ChoicePillRow(
        options: List<String>,
        selectedIndex: Int,
        shape: Shape,
        modifier: Modifier = Modifier,
    ) {
        Row(
            modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEachIndexed { index, label ->
                ChoicePill(label, index == selectedIndex, shape, Modifier.weight(1f))
            }
        }
    }

    /** 无槽版：选项直接排在面板底上（无外层软底，只有选中片）。 */
    @Composable
    private fun BarePillRow(options: List<String>, selectedIndex: Int, shape: Shape) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { index, label ->
                ChoicePill(label, index == selectedIndex, shape, Modifier.weight(1f))
            }
        }
    }

    /**
     * 完整形态对照页：同一组选项重复四次，
     * 分别是「全圆角+软底槽」「16dp+软底槽」「全圆角+裸排」「16dp+裸排」。
     */
    @Composable
    private fun Sketch(containerColor: Color) {
        var h = 0
        val opts4 = listOf("分屏", "紧凑同屏", "同画布", "同画布整帧")
        val opts2 = listOf("时间", "逐帧")
        Column(
            Modifier.fillMaxWidth()
                .background(containerColor)
                .onGloballyPositioned { h = it.size.height }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Label("① 全圆角（50%）+ 软底槽")
            ChoicePillRow(opts4, 0, CircleShape)
            Label("② 16dp 圆角 + 软底槽")
            ChoicePillRow(opts4, 0, MaterialTheme.shapes.large)
            Label("③ 全圆角 + 裸排（无槽）")
            BarePillRow(opts4, 0, CircleShape)
            Label("④ 16dp 圆角 + 裸排（无槽）")
            BarePillRow(opts4, 0, MaterialTheme.shapes.large)
            Label("两选项时的观感（全圆角 + 软底槽）")
            ChoicePillRow(opts2, 0, CircleShape)
        }
        println("PILL_SKETCH height=${h / 2}dp")
    }

    @Composable
    private fun Label(text: String) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 2.dp),
        )
    }

    @Test
    fun pillsLight() {
        composeRule.setContent {
            VideoCompareTheme { Sketch(MaterialTheme.colorScheme.surfaceContainerLowest) }
        }
        composeRule.onRoot().captureRoboImage("build/roborazzi/pill-light.png")
    }

    @Test
    fun pillsDark() {
        composeRule.setContent {
            VideoCompareTheme(themeMode = com.example.videocompare.ui.theme.ThemeMode.DARK) {
                Sketch(MaterialTheme.colorScheme.surfaceContainerLowest)
            }
        }
        composeRule.onRoot().captureRoboImage("build/roborazzi/pill-dark.png")
    }
}
