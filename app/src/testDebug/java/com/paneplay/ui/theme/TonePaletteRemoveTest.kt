package com.paneplay.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 自定义色板「长按移除」的**行为门**。
 *
 * 为什么必须有它：这里曾有一条真功能缺陷——`PaletteChip` 的 × 角标**没有 clickable**，
 * 点击直接穿透到外层 44dp 色块的 onClick（=**选中该色**），而形参 `onRemove` 在
 * `ToneSection.kt` 的函数体里 **0 次调用**；读屏却播报「从色板删除 #XXXXXX」
 * ——**播报的动作与实际行为相反**。
 *
 * 2026-12-09 改版把独立的 × 角标换成「长按色块移除」（规格 10），缺陷形态因此变成
 * 「长按被当成普通点击」或「长按又顺带选中」——同样是播报与行为不一致，故门照旧走真实组件 + 真操作。
 * 两个用例互为对照：正题测长按删除，对照组测「单击色块是选中、不是删除」。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class TonePaletteRemoveTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val colorA = 0x123456
    private val colorB = 0x654321
    private val nameA get() = customToneAccessibilityName(colorA)

    /** `onTonePaletteChange` 收到的每一个新色板。 */
    private val paletteChanges = mutableListOf<List<Int>>()

    /** `onCustomSeedChange` 收到的每一次落盘变化。 */
    private val seedChanges = mutableListOf<Int?>()

    private fun render(palette: List<Int>) {
        composeRule.setContent {
            PanePlayTheme {
                val fixedTone = ToneSeed.PURPLE.primaryColor(dark = false)
                val state = rememberToneEditorState(
                    entryCustomSeed = null,
                    entryColor = fixedTone,
                    fixedToneColor = fixedTone,
                    onPreview = {},
                    onCommit = { seedChanges += it },
                    onDismiss = {},
                )
                Box(Modifier.fillMaxSize().padding(8.dp)) {
                    ToneEditor(
                        state = state,
                        tonePalette = palette,
                        onTonePaletteChange = { paletteChanges += it },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        // 色板 C 重构后「我的色板」置顶常显，无需展开任何折叠行
    }

    @Test
    fun longPressingTheChipRemovesThatColorAndDoesNotSelectIt() {
        render(listOf(colorA, colorB))

        composeRule.onNodeWithContentDescription("我的色板 $nameA").performTouchInput { longClick() }
        composeRule.waitForIdle()

        check(paletteChanges == listOf(listOf(colorB))) {
            "长按色块应把该色从色板移除，实际收到的新色板：$paletteChanges"
        }
        check(seedChanges.isEmpty()) {
            "长按移除不得顺带选中该色（缺陷形态正是穿透到色块 = 选中），实际：$seedChanges"
        }
    }

    @Test
    fun clickingTheChipSelectsItAndDoesNotRemoveIt() {
        render(listOf(colorA, colorB))

        composeRule.onNodeWithContentDescription("我的色板 $nameA").performClick()
        composeRule.waitForIdle()

        check(seedChanges == listOf(colorA)) {
            "单击色块应是应用该色（并立即落盘），实际：$seedChanges"
        }
        check(paletteChanges.isEmpty()) {
            "单击色块不得触发移除，实际：$paletteChanges"
        }
    }
}
