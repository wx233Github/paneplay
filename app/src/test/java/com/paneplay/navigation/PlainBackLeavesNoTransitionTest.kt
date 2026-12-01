package com.paneplay.navigation

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 关掉「返回预测」手势后，设置二级页返回首页**不能**闪一下首页。
 *
 * 真机报障（2026-12-01）：预测返回开着时正常，关掉后从设置子页退回设置首页，
 * 首页会先整个闪一下再滑走。
 *
 * 根因：普通返回那一路以前直接 `onDismiss()`，此时 `progress` 还在 0，宿主把 `active` 变假
 * 当成「被外部置空」→ 播 300ms 的页面过渡（滑 1/14 + 淡出）；而这 300ms 里调用方已经把前景
 * 换成下一层（设置首页）的内容 —— 于是观众先看到首页、再看着它滑走、再出现。
 *
 * 判据直接钉状态：返回落地后 `progress` 必须已经在出屏位（1），且**没有**进入 `exiting` 过渡段。
 * 旧实现在这里实测 `progress = 0.0`、`exiting = true`（红）。
 */
@RunWith(RobolectricTestRunner::class)
class PlainBackLeavesNoTransitionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun plainBackParksProgressOffscreenSoNoPageTransitionPlays() {
        val state = PredictivePageBackHostState()
        var active by mutableStateOf(true)
        lateinit var dispatcher: OnBackPressedDispatcher

        composeRule.setContent {
            dispatcher = checkNotNull(LocalOnBackPressedDispatcherOwner.current) {
                "测试宿主必须提供 OnBackPressedDispatcher"
            }.onBackPressedDispatcher
            PredictivePageBackHost(
                active = active,
                predictiveEnabled = false,
                onDismiss = { active = false },
                name = "settings-subpage",
                animateEntry = false,
                state = state,
                backdrop = { Text("设置首页") },
                content = { Text("二级页") },
            )
        }
        composeRule.waitForIdle()

        // 不等 idle：关键就是「落地这一拍进度已经在出屏位」。旧实现在这里还是 0，
        // 于是宿主把 active 变假当成「被外部置空」，去播 300ms 的页面过渡。
        composeRule.runOnIdle { dispatcher.onBackPressed() }

        assertEquals("普通返回必须直接把进度摆到出屏位（否则会播 300ms 过渡）", 1f, state.progress.floatValue, 0.001f)

        composeRule.waitForIdle()
        assertFalse("普通返回不该进入「页面过渡」段", state.exiting)
        assertFalse("前景应当已经收掉", state.shown)
    }
}
