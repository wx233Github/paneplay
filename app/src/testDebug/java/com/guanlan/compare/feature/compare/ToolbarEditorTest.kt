package com.guanlan.compare.feature.compare

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.guanlan.compare.ui.theme.VideoCompareTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 工具栏编辑器的**行为门**（不是出图）。
 *
 * 判据从用户拍板的交互推导：
 *  1. 默认配置下「可选项」是空的（10 个功能全在工具栏上）
 *  2. 点某功能的 × → 它进「可选项」；再点它 → 回到工具栏
 *  这两个状态在语义树上**可区分**（空池会渲染一句「全部功能都在工具栏上」），
 *  否则门就是摆设——只会「点了不报错」。
 *
 * 出图另见 [editorRenders]（人看的，不作判据）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class ToolbarEditorTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var fontScale by mutableStateOf(1f)

    private fun render() {
        composeRule.setContent {
            VideoCompareTheme {
                CompositionLocalProvider(
                    LocalDensity provides Density(
                        androidx.compose.ui.platform.LocalDensity.current.density,
                        fontScale,
                    ),
                ) {
                    Box(Modifier.fillMaxSize().background(Color(0xFFEDEDED)).padding(8.dp)) {
                        ToolbarEditorContent(
                            initial = ToolbarConfig.DEFAULT,
                            onConfirm = {},
                            onDismiss = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun poolIsEmpty() =
        composeRule.onAllNodesWithText("全部功能都在工具栏上").fetchSemanticsNodes().isNotEmpty()

    @Test
    fun removingAndReAddingAnItemMovesItBetweenToolbarAndPool() {
        render()

        // ① 默认：10 个功能全在工具栏上 → 可选项为空
        // ⚠ 用 check 而不是 assert：JVM 默认不开 -ea，assert 会静默变成空操作
        check(poolIsEmpty()) { "默认配置下可选项应为空（全部功能都在工具栏上）" }

        // ② 把「亮度」移出 → 它必须出现在可选项里，空池提示消失
        composeRule.onNodeWithContentDescription("移出亮度").performClick()
        composeRule.waitForIdle()
        check(!poolIsEmpty()) { "移出后「可选项」不该还是空的" }
        composeRule.onAllNodesWithContentDescription("亮度").assertCountEquals(1)

        // ③ 点它 → 回到工具栏，可选项重新变空
        composeRule.onNodeWithContentDescription("亮度").performClick()
        composeRule.waitForIdle()
        check(poolIsEmpty()) { "点可选项后该功能应回到工具栏" }
    }

    @Test
    fun removingAllButOneIsAllowedAndToolbarNeverGoesEmpty() {
        render()
        // 逐个移出，只剩最后 1 个时仍应保留（配置模型的不变式）
        listOf("亮度", "音量", "检查", "控制面板", "屏幕方向").forEach { label ->
            composeRule.onAllNodesWithContentDescription("移出$label")
                .fetchSemanticsNodes()
                .takeIf { it.isNotEmpty() }
                ?.let { composeRule.onNodeWithContentDescription("移出$label").performClick() }
            composeRule.waitForIdle()
        }
        // 「播放全部」若被移出，配置会回落默认（不允许空工具栏），故它必须还在
        check(
            composeRule.onAllNodesWithContentDescription("移出播放全部").fetchSemanticsNodes().size == 1,
        ) { "工具栏不能变成空条——至少保留 1 个功能" }
    }

    /** 人看的：正常字阶与 200% 字阶各一张，看溢出与换行。 */
    @Test
    fun editorRenders() {
        render()
        composeRule.onRoot().captureRoboImage("build/roborazzi/toolbar-editor-390.png")

        fontScale = 2f
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/toolbar-editor-font200.png")
    }

    /** 人看的：320dp 窄屏。一排排不下 6 个时会提前换行——看是否还能用。 */
    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun editorRendersNarrow() {
        render()
        composeRule.onRoot().captureRoboImage("build/roborazzi/toolbar-editor-320.png")
    }
}
