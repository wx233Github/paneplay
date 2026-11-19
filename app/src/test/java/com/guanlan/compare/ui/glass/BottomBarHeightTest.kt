package com.guanlan.compare.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * `BottomBarHeight` 必须**等于** M3 `NavigationBar` 的真实高度。
 *
 * 为什么要有这一条：这个常量被所有"要跟底栏一样高"的地方引用（底栏让位时的占位板、选择栏、
 * 玻璃胶囊、页面底部预留、提示抬高量）。它曾经是 **64dp**，而 M3 真底栏是 **80dp** ✗ ——
 * 同一个错账引发四处 16dp 跳动（切设置页内容跳、设置页最后一行被压、换底栏档跳、进选择态跳）。
 *
 * 量**真实组件**比钉死一个数字更强：M3 哪天改规范，这里会红。
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
class BottomBarHeightTest {

    @get:Rule
    val composeRule = createComposeRule()

    /**
     * 悬浮胶囊的视觉带必须与停靠档同重：胶囊 64dp + 上下各 8dp 外间距 = 80dp。
     *
     * 挡的是两态：①把 [CapsuleBarHeight] 改回 [BottomBarHeight]（80dp）—— 胶囊又胖又占地方，
     * 正是用户 2026-11-11 报的「上下间距太大、观感偏肥大」；②只降胶囊、不降外间距（或反之）——
     * 视觉带变成 72/96dp，与 MD3 档切换时整块内容上下跳。
     */
    @Test
    fun theCapsuleDockMatchesTheDockedBarAsAVisualBand() {
        val margin = 8f
        assertEquals("胶囊自身高度", 64f, CapsuleBarHeight.value, 0.5f)
        assertEquals(
            "胶囊 + 上下外间距 = 停靠档高度（否则换档时内容会跳 ${BottomBarHeight.value - CapsuleBarHeight.value - margin * 2}dp）",
            BottomBarHeight.value,
            CapsuleBarHeight.value + margin * 2,
            0.5f,
        )
    }

    @Test
    fun bottomBarHeightMatchesTheMd3NavigationBar() {
        var measuredPx = 0
        composeRule.setContent {
            Box(Modifier.onSizeChanged { measuredPx = it.height }) {
                // 归零窗口 inset：这里量的是 M3 **容器本身**的高度（inset 由宿主各自处理，
                // 应用里底栏与占位板都带同一个 navigationBarsPadding，故两边一致）
                NavigationBar(windowInsets = WindowInsets(0)) {
                    NavigationBarItem(
                        selected = true,
                        onClick = {},
                        icon = { Text("图") },
                        label = { Text("标签") },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val measuredDp = measuredPx / composeRule.density.density
        assertEquals(
            "BottomBarHeight 必须等于 M3 NavigationBar 的真实高度（实测 ${measuredDp}dp，" +
                "常量 ${BottomBarHeight.value}dp）—— 不等就会在「底栏让位 / 换底栏档 / 进选择态」时跳高度",
            BottomBarHeight.value,
            measuredDp,
            0.5f,
        )
    }
}
