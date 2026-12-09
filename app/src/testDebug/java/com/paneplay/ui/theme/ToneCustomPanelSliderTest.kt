package com.paneplay.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 色调取色器：**选中固定主色调（未选自定义色）时，分量滑杆仍必须拖得动**。
 *
 * 用户报障：「自定义色板在展开时如果选中了主色调，色相就无法调整了」。
 * 三个分量各自持状态（hue/sat/value），但都以 remember(activeColor) 起头——
 * 只要 activeColor 在拖动过程中被判定为"变了"，状态就被重建，滑杆表现为拖不动。
 * 而 activeColor 取决于所选主色调，所以本门**遍历全部主色调**，把出问题的那一个点出来。
 *
 * 三条滑杆都在「滑块取色」页（网格页只有饱和度），故先切页签。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class ToneCustomPanelSliderTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var seed by mutableStateOf(ToneSeed.PURPLE)

    private fun render() {
        composeRule.setContent {
            PanePlayTheme {
                // 选中固定主色调 = customSeed 为 null，正是用户报障的那一态：
                // 编辑起点就是这套主色调下的实际主色（不是 DEFAULT 紫）
                val fixedTone = seed.primaryColor(dark = false)
                val state = rememberToneEditorState(
                    entryCustomSeed = null,
                    entryColor = fixedTone,
                    fixedToneColor = fixedTone,
                    onPreview = {},
                    onCommit = {},
                    onDismiss = {},
                )
                Box(Modifier.fillMaxSize().padding(8.dp)) {
                    ToneEditor(state = state, tonePalette = emptyList(), onTonePaletteChange = {})
                }
            }
        }
        composeRule.waitForIdle()
        // 色板 C 重构后没有折叠行，三条滑杆在第二页签
        composeRule.onNodeWithText("滑块取色").performClick()
        composeRule.waitForIdle()
    }

    /** 读色值输入框里的颜色文本（2026-12-09 起该格是**可编辑**输入框，文本在 EditableText 里）。 */
    private fun previewColor(): String {
        val node = composeRule.onNodeWithContentDescription("预览色").fetchSemanticsNode()
        return node.config.getOrNull(SemanticsProperties.EditableText)?.text
            ?: node.config[SemanticsProperties.Text].joinToString("")
    }

    /** 在每个主色调下拖一次 [label] 滑杆，返回拖不动的那些。 */
    private fun seedsWhereSliderIsStuck(label: String): List<String> {
        val stuck = mutableListOf<String>()
        ToneSeed.entries.forEach { candidate ->
            seed = candidate
            composeRule.waitForIdle()
            // 换主色调＝换编辑起点，面板状态对象会重建（等同于重新打开弹窗），页签回到网格页；
            // 色相滑杆只在「滑块取色」页，故每轮重新选一次页签
            composeRule.onNodeWithText("滑块取色").performClick()
            composeRule.waitForIdle()
            val before = previewColor()
            composeRule.onNodeWithContentDescription(label).performTouchInput { swipeRight() }
            composeRule.waitForIdle()
            val afterRight = previewColor()
            composeRule.onNodeWithContentDescription(label).performTouchInput { swipeLeft() }
            composeRule.waitForIdle()
            val afterLeft = previewColor()
            // 左右都拖不动才算「滑杆死了」；只右不动可能只是已经贴在最右端
            if (before == afterRight && afterRight == afterLeft) {
                stuck += "$candidate（起始 $before，右拖后 $afterRight，左拖后 $afterLeft）"
            }
        }
        return stuck
    }

    @Test
    fun hueSliderRespondsForEveryFixedSeed() {
        render()
        val stuck = seedsWhereSliderIsStuck("色相")
        check(stuck.isEmpty()) { "下列主色调下色相滑杆拖不动：$stuck" }
    }

    @Test
    fun saturationSliderRespondsForEveryFixedSeed() {
        render()
        val stuck = seedsWhereSliderIsStuck("饱和")
        check(stuck.isEmpty()) { "下列主色调下饱和滑杆拖不动：$stuck" }
    }

    /** 判别实验：把非紫色主色调设为**初始**值时，滑杆还能不能拖？ */
    @Test
    fun hueSliderWorksWhenANonPurpleSeedIsTheInitialSeed() {
        seed = ToneSeed.BLUE
        render()
        val before = previewColor()
        composeRule.onNodeWithContentDescription("色相").performTouchInput { swipeRight() }
        composeRule.waitForIdle()
        val after = previewColor()
        check(before != after) { "BLUE 作为**初始**主色调时色相也拖不动：$before → $after" }
    }
}
