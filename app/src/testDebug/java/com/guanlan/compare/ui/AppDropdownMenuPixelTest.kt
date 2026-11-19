package com.guanlan.compare.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 菜单右边距的**像素门**：把菜单锚在最右侧（M3 会把它贴到窗口右边缘），渲染后量真实像素，
 * 断言右边缘离屏幕边 ≥ 16dp。
 *
 * 为什么必须量像素：定位是 Popup 独立窗口 + M3 四个候选里挑一个，语义坐标分不出两态；
 * 纯函数单测只能保证「公式对」，保证不了「菜单真的挪过去了」（接线断了照样绿）。
 * 判定用**判据色**（`0xFF00FF00` 纯绿）而不是默认底色：青白底与背景近似，直接找白卡会误判。
 *
 * 密度：`w390dp` + `xhdpi` = 2x，故 16dp = 32px。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class AppDropdownMenuPixelTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val marker = Color(0xFF00FF00)

    @Test
    fun menuAtTheRightEdgeKeepsSixteenDpFromScreen() {
        composeRule.setContent {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.align(Alignment.TopEnd)) {
                    Text("anchor")
                    AppDropdownMenu(
                        expanded = true,
                        onDismissRequest = {},
                        containerColor = marker,
                    ) {
                        DropdownMenuItem(text = { Text("独立播放") }, onClick = {})
                        DropdownMenuItem(text = { Text("添加标记") }, onClick = {})
                        DropdownMenuItem(text = { Text("重新加载") }, onClick = {})
                        DropdownMenuItem(text = { Text("全屏播放") }, onClick = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()
        // 留一张图给人看（Recording 关掉时 captureRoboImage 是空操作，不影响判定）。
        composeRule.onRoot().captureRoboImage("build/roborazzi/menu-edge-margin.png")

        // 像素必须**进程内**从渲染结果读：captureRoboImage 在 Recording 关闭时是空操作，
        // 再去 ImageIO.read 那个文件只会拿到旧图或直接抛「Can't read input file」
        // （见 PredictivePageBackHostRenderTest / PaletteDotRowTest 的同款注释）。
        val image = composeRule.onRoot().captureToImage().asAndroidBitmap()
        val w = image.width
        var right = -1
        for (y in 0 until image.height) {
            for (x in w - 1 downTo 0) {
                val rgb = image.getPixel(x, y)
                val r = (rgb shr 16) and 0xFF
                val g = (rgb shr 8) and 0xFF
                val b = rgb and 0xFF
                if (g > 200 && r < 80 && b < 80) {
                    right = maxOf(right, x)
                    break
                }
            }
        }
        assertTrue("没找到菜单（判据色像素为 0）：菜单没渲染出来", right >= 0)
        val marginPx = w - 1 - right
        assertTrue(
            "菜单右边缘离屏幕边必须 ≥16dp（=32px），实测 ${marginPx}px。" +
                "这条门在「位移没接线」或「公式写错」时都会红。",
            marginPx >= 32,
        )
    }
}
