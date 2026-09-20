package com.guanlan.compare.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 自定义色板「× 删除」的**行为门**。
 *
 * 为什么必须有它：这里曾有一条真功能缺陷——`PaletteChip` 的 × 角标**没有 clickable**，
 * 点击直接穿透到外层 44dp 色块的 onClick（=**选中该色**），而形参 `onRemove` 在
 * `ToneSection.kt` 的函数体里 **0 次调用**；读屏却播报「从色板删除 #XXXXXX」
 * ——**播报的动作与实际行为相反**。
 *
 * 源码扫描只能证明「onRemove 被引用了」，证不了「点下去真的删」，所以走真实组件 + 真点。
 * 两个用例互为对照：正题测删除，对照组测「点色块本身是选中、不是删除」——
 * 用来区分「装置坏了」与「分支坏了」。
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

    /** `onCustomSeedChange` 收到的每一次选中变化。 */
    private val seedChanges = mutableListOf<Int?>()

    private fun render(palette: List<Int>) {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize().padding(8.dp)) {
                    ToneSection(
                        toneSeed = ToneSeed.PURPLE,
                        onToneSeedChange = {},
                        customSeed = null,
                        onCustomSeedChange = { seedChanges += it },
                        tonePalette = palette,
                        onTonePaletteChange = { paletteChanges += it },
                        isDark = false,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        // 色板在「自定义色调」展开后才渲染
        composeRule.onNodeWithContentDescription("自定义色调").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun clickingTheDeleteBadgeRemovesThatColorAndDoesNotSelectIt() {
        render(listOf(colorA, colorB))

        composeRule.onNodeWithContentDescription("从色板删除 $nameA").performClick()
        composeRule.waitForIdle()

        check(paletteChanges == listOf(listOf(colorB))) {
            "点 × 应把该色从色板移除，实际收到的新色板：$paletteChanges"
        }
        check(seedChanges.isEmpty()) {
            "点 × 不得顺带选中该色（修复前正是穿透到色块 = 选中），实际：$seedChanges"
        }
    }

    @Test
    fun clickingTheSwatchSelectsItAndDoesNotRemoveIt() {
        render(listOf(colorA, colorB))

        composeRule.onNodeWithContentDescription("我的色板 $nameA").performClick()
        composeRule.waitForIdle()

        check(seedChanges == listOf(colorA)) {
            "点色块本身应是选中该自定义色，实际：$seedChanges"
        }
        check(paletteChanges.isEmpty()) {
            "点色块本身不得触发删除，实际：$paletteChanges"
        }
    }
}
