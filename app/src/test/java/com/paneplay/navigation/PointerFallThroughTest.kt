package com.paneplay.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 「前景页空白点击不穿透下层」的行为门（2026-12-10 补）。
 *
 * 原来这条只有源码扫描门（断言 `.blockPointerFallThrough()` 这行代码还在），挡不住两种真回归：
 * 修饰符被删掉 → 空白点击穿到下层；修饰符把 UP 也吃掉 → Compose 1.13 下前景页自己的行点不动。
 * 这枚门同时钉住这两头：空白处点一下下层计数必须仍为 0，同页的行点一下必须 +1。
 */
@RunWith(RobolectricTestRunner::class)
class PointerFallThroughTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun blankTapDoesNotPassThroughAndRowStillClicks() {
        var lowerTaps = 0
        var rowTaps = 0

        composeRule.setContent {
            PredictivePageBackHost(
                active = true,
                predictiveEnabled = false,
                onDismiss = {},
                name = "pointer-fall-through-probe",
                animateEntry = false,
                backdrop = {
                    Box(Modifier.fillMaxSize().clickable { lowerTaps++ })
                },
                content = {
                    Column(Modifier.fillMaxSize()) {
                        // 上半屏是空白（原缺陷现场：点这里会命中下层的行）
                        Box(Modifier.fillMaxWidth().weight(1f))
                        Text("前景的行", Modifier.fillMaxWidth().clickable { rowTaps++ })
                    }
                },
            )
        }
        composeRule.waitForIdle()

        // 点空白中心
        composeRule.onRoot().performTouchInput { click(center) }
        composeRule.waitForIdle()
        assertEquals("空白点击不能穿到下层", 0, lowerTaps)

        // 点前景页自己的行
        composeRule.onNodeWithText("前景的行").performClick()
        composeRule.waitForIdle()
        assertEquals("前景页自己的行必须能点（吃 UP 会让它失效）", 1, rowTaps)
        assertEquals("点行也不能穿到下层", 0, lowerTaps)
    }
}
