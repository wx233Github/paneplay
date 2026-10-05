package com.guanlan.compare.feature.compare

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 回收机制**聚焦门**：把 `GestureFlashRecycler` 单独拉出来，配假时钟 + 一个只读
 * `lifetime.text` 的文本节点，验证「到点必须清空并触发重组」。
 *
 * 为什么要它：裁剪/整帧那条端到端门红过两次，无法区分「机制坏了」与「接线坏了」。
 * 本门只测机制；端到端门（CroppedPaneGestureTest.gestureHintFadesOutAfterGestureEnds）
 * 测接线。两者都绿才说明整条链成立。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GestureFlashRecyclerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun textClearsAfterDeadlineDrivenByInjectedClock() {
        val lifetime = GestureFlashLifetime(
            sustainedMs = 1_500L,
            transientMs = 700L,
            clock = { composeRule.mainClock.currentTime },
        )
        val tick = mutableStateOf(0)
        composeRule.setContent {
            var localTick by remember { mutableStateOf(0) }
            localTick = tick.value
            GestureFlashRecycler(lifetime, localTick) { tick.value++ }
            val text = remember(localTick) { lifetime.text }
            Text(text ?: "已清空")
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            lifetime.showDuringGesture("亮度 62%")
            tick.value++
        }
        composeRule.waitForIdle()
        assertTrue("手势中应显示提示", hasText("亮度 62%"))

        composeRule.runOnIdle {
            lifetime.endGesture()
            tick.value++
        }
        composeRule.mainClock.autoAdvance = false
        composeRule.mainClock.advanceTimeBy(3_000L)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertTrue(
            "到点后回收件必须清空文案并触发重组（若仍显示提示，说明 delay 与注入时钟不同源或 tick 没触发重组）",
            hasText("已清空"),
        )
    }

    private fun hasText(t: String): Boolean =
        composeRule.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()
}
