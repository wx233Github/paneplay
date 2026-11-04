package com.guanlan.compare.navigation

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 「最上面那一页先收到返回」门。
 *
 * 真机报障（2026-10-29）：停在「显示范围/管理文件夹」上滑返回，**第一次没反应**，
 * 第二次才把这一页收掉、而且播的是「回到设置首页」的动效。
 *
 * 机制（已从 activity-compose 1.10.0 字节码核实）：`PredictiveBackHandler` 与 `BackHandler`
 * 都在 `DisposableEffect(dispatcher, lifecycleOwner)` 里 `addCallback`，**只注册一次**；
 * `enabled` 变化只翻 `isEnabled`、不重排队列。而 `OnBackPressedDispatcher` 的优先级
 * 就是**注册时刻的先后**（后注册的优先）。
 *
 * 于是决定优先级的是「这个宿主是哪一刻第一次组合的」，不是它在层栈里的位置：
 * 设置页整页在 `AnimatedVisibility(visible = settingsOpen)` 里，**打开设置时才组合**，
 * 它内部那一层二级页宿主注册得比常驻的显示范围页更晚 → 永久压在最上面，
 * 手势落在被整页盖住的媒体库二级页上（原地播完离场 = 用户眼里「没反应」）。
 *
 * 两条门分工：
 * - [topMostPageWinsTheBackGesture]：同一拍组合时的树内顺序（宿主自己的两个处理器必须写在层栈之后）；
 * - [pageThatBecameActiveLastWinsTheBackGesture]：真实时间线（后变成页面的那一层登顶）——真机案就死在这里。
 */
@RunWith(RobolectricTestRunner::class)
class BackPriorityTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun topMostPageWinsTheBackGesture() {
        val calls = mutableListOf<String>()
        lateinit var dispatcher: OnBackPressedDispatcher

        composeRule.setContent {
            dispatcher = checkNotNull(LocalOnBackPressedDispatcherOwner.current) {
                "测试宿主必须提供 OnBackPressedDispatcher"
            }.onBackPressedDispatcher

            // 上层 = 显示范围（前景），它的底页 = 设置二级页（自己也是一个宿主）
            PredictivePageBackHost(
                active = true,
                predictiveEnabled = false,
                onDismiss = { calls += "scope" },
                name = "folder-scope",
                animateEntry = false,
                backdrop = {
                    PredictivePageBackHost(
                        active = true,
                        predictiveEnabled = false,
                        onDismiss = { calls += "settings-subpage" },
                        name = "settings-subpage",
                        animateEntry = false,
                        backdrop = { Text("设置首页") },
                        content = { Text("媒体库") },
                    )
                },
                content = { Text("显示范围") },
            )
        }

        composeRule.runOnIdle { dispatcher.onBackPressed() }
        composeRule.waitForIdle()

        assertEquals(
            "返回必须先落到屏幕最上面那一页（显示范围），不能打在看不见的底页上",
            listOf("scope"),
            calls,
        )
    }

    /**
     * 真机案的时间线：显示范围页宿主常驻（启动即注册、当时不 active）→ 打开设置、再进二级页
     * （设置页整页此刻才组合，二级页宿主此刻才注册）→ 再打开显示范围（它只是把 isEnabled 翻真）。
     * 手势必须落到显示范围页；落到二级页就是真机上「第一次没反应」。
     */
    @Test
    fun pageThatBecameActiveLastWinsTheBackGesture() {
        val calls = mutableListOf<String>()
        lateinit var dispatcher: OnBackPressedDispatcher

        var settingsOpen by mutableStateOf(false)
        var groupOpen by mutableStateOf(false)
        var scopeOpen by mutableStateOf(false)

        composeRule.setContent {
            dispatcher = checkNotNull(LocalOnBackPressedDispatcherOwner.current) {
                "测试宿主必须提供 OnBackPressedDispatcher"
            }.onBackPressedDispatcher

            PredictivePageBackHost(
                active = scopeOpen,
                predictiveEnabled = false,
                onDismiss = { calls += "scope" },
                name = "folder-scope",
                animateEntry = false,
                backdrop = {
                    // 设置页整页：真实实现里它在 `AnimatedVisibility(visible = settingsOpen)` 里，
                    // 打开设置那一下才进入组合 —— 注册时刻就是这么被拖到晚于显示范围页的。
                    if (settingsOpen) {
                        PredictivePageBackHost(
                            active = groupOpen,
                            predictiveEnabled = false,
                            onDismiss = { calls += "settings-subpage" },
                            name = "settings-subpage",
                            animateEntry = false,
                            backdrop = { Text("设置首页") },
                            content = { Text("媒体库") },
                        )
                    }
                },
                content = { Text("显示范围") },
            )
        }
        composeRule.waitForIdle() // t0：显示范围页宿主已注册（不 active）

        composeRule.runOnIdle { settingsOpen = true }
        composeRule.waitForIdle() // t1：设置页整页才组合
        composeRule.runOnIdle { groupOpen = true }
        composeRule.waitForIdle() // t2：二级页 active
        composeRule.runOnIdle { scopeOpen = true }
        composeRule.waitForIdle() // t3：显示范围页 active（只是翻 isEnabled）

        composeRule.runOnIdle { dispatcher.onBackPressed() }
        composeRule.waitForIdle()

        assertEquals(
            "后变成页面的那一层必须登顶：手势要落在显示范围页，不能落在被它整页盖住的二级页上",
            listOf("scope"),
            calls,
        )
    }
}
