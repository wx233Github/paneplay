package com.example.videocompare.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.example.videocompare.feature.compare.ComparisonDisplayMode
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * `ChoicePillGroup` 的**几何回归门**（离线，不装真机）。
 *
 * 替换 M3 `SegmentedButton` 时最容易出的错不是颜色而是**宽度**：
 * - `weight` 在横向滚动容器里解析为 0（Compose 已知测量陷阱），选项会缩成看不见的细条；
 * - `distribute = true` 时若忘了把 `RowScope` 传进 scope，选项会退化成 wrap 宽度、挤在左侧。
 * 两种错在单张出图上都容易被"看起来还行"糊过去，所以这里量真实边界。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class ChoicePillGeometryTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val options = ComparisonDisplayMode.entries.map { it.label }

    @Test
    fun distribute_makesItemsEqualWidthAndFillsRow() {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxWidth().padding(16.dp)) {
                    ChoicePillGroup(Modifier.fillMaxWidth()) {
                        options.forEach { ChoicePill(it, selected = it == options.first(), onClick = {}) }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val rowWidthPx = composeRule.onNodeWithText(ComparisonDisplayMode.entries.last().label).fetchSemanticsNode().boundsInRoot.let { it.right }
        val widths = options.map { label ->
            composeRule.onNodeWithText(label).fetchSemanticsNode().boundsInRoot.width
        }
        // 四项等宽
        assertEquals("选项宽度不一致：$widths", 1, widths.distinct().size)
        // 且整排铺满（最后一项右缘 ≈ 390 - 16 页边距 = 374dp）
        assertEquals("整排没有铺满宽度：right=${rowWidthPx / 2}dp", 374f, rowWidthPx / 2, 1f)
    }

    @Test
    fun noDistribute_keepsItemsAtMinWidth() {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxWidth().padding(16.dp)) {
                    ChoicePillGroup(Modifier.fillMaxWidth(), distribute = false, itemMinWidth = 76.dp) {
                        options.forEach { ChoicePill(it, selected = false, onClick = {}) }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val widths = options.map { composeRule.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.width / 2 }
        assertTrue("distribute=false 时宽度应 ≈ itemMinWidth：$widths", widths.all { kotlin.math.abs(it - 76f) <= 2f })
    }

    @Test
    fun selectedPillIsVisuallyDistinct() {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxWidth().padding(16.dp)) {
                    ChoicePillGroup(Modifier.fillMaxWidth()) {
                        options.forEach { ChoicePill(it, selected = it == "同画布", onClick = {}) }
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/roborazzi/choice-pill-geometry.png")
    }
}
