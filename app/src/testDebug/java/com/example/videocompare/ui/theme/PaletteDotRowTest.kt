package com.example.videocompare.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 配色色点行的**几何门**：5 个 44dp 色点必须在 320dp 窄屏内放得下、且选中勾真的被画出来。
 *
 * 为什么必须量真实像素而不是只看「有没有渲染」：
 * - 色点尺寸是 30dp → 44dp 改过来的（参考图方向），44dp × 7 = 308dp 在 320dp 上会顶爆
 *   （实拍见 `ui-preview/settings-redesign/dot-style-44dp-320.png`），所以才砍到 5 个配色。
 *   这条门守的是「谁以后把配色加回 6、7 个」和「谁把色点又放大一档」。
 * - 勾是画在色点**内部**的 `Canvas`，`if (isSelected)` 写错或色点被标签行裁掉时，
 *   图上看起来只是「少了个勾」，没有断言就会一路蒙混过去。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PaletteDotRowTest {
    @get:Rule
    // 用 Android 版规则：需要拿到 decorView 自己 draw 取像素（见 render 注释）；
    // 宿主 Activity 由 debug 变体的 ui-test-manifest 提供
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun density() = composeRule.density.density

    /**
     * 在**进程内**取像素，不落盘、不走 roborazzi。
     *
     * 为什么不能用 `captureRoboImage(path)` 再读那个文件：Recording 关掉时它是空操作
     * （CI 跑 `testDebugUnitTest` 不带 `-Proborazzi.test.record=true`），测试会拿着上一次
     * 留下的旧 png 做断言——**门永远不会红**。实测踩过：把选中勾改成「每个色点都画」，
     * 门依旧全绿；把门的断言接到 `captureRoboImage` 的产物上就是这种后果。
     *
     * 也不用 `SemanticsNodeInteraction.captureToImage()`：Robolectric 下它在
     * `waitUntil` 里等窗口绘制超时（`ComposeTimeoutException`），本环境的可用路径是
     * 直接对 decorView `draw()` 到 Bitmap——这也正是 roborazzi 落盘时的做法。
     */
    private fun render(): Bitmap {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.width(320.dp).fillMaxSize().padding(horizontal = 18.dp)) {
                    PaletteDotRow(selected = AppPalette.PURPLE, isDark = false, onSelect = {})
                }
            }
        }
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    /** 5 个色点 + 标签必须全部落在 320dp 内：最右一列不得被裁（判据是右侧还有背景留白）。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun fiveDotsFitNarrowWidth() {
        val image = render()
        val background = image.getPixel(2, 2)
        // 沿色点圆心所在行扫一遍：统计「非背景像素的连续段」= 色点个数
        val probeY = (24 * density()).toInt()
        val runs = mutableListOf<IntRange>()
        var start = -1
        for (x in 0 until image.width) {
            val filled = image.getPixel(x, probeY) != background
            if (filled && start < 0) start = x
            if (!filled && start >= 0) {
                runs += start until x
                start = -1
            }
        }
        assertEquals("320dp 上应恰好 5 个色点（右列被裁时这里会变 4）", 5, runs.size)
        val lastRight = runs.last().last
        val slackDp = (image.width - 1 - lastRight) / density()
        assertTrue(
            "第 5 个色点右边缘距屏右边仅 ${"%.1f".format(slackDp)}dp（应 ≥6dp，否则窄屏会顶爆）",
            slackDp >= 6f,
        )
        // 相邻色点之间必须有可见空隙（44dp × 5 = 220dp，320dp 上每档余 ~12dp）
        val gaps = runs.zipWithNext { a, b -> (b.first - a.last - 1) / density() }
        assertTrue("色点之间应至少有 6dp 空隙，实际 $gaps dp", gaps.min() >= 6f)
    }

    /** 选中态必须真的画出「白勾」（白笔 + 深色描边）：圆内两种像素同时出现，未选中项没有。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun selectedDotDrawsWhiteCheck() {
        val image = render()
        val probeY = (24 * density()).toInt()
        val backgroundColor = image.getPixel(2, 2)
        // 用与 fiveDotsFitNarrowWidth 相同的「横向连续段」法定位每个色点，不靠算圆心——
        // 算圆心会随 Arrangement.SpaceBetween 的实际分配（含标签宽度差异）偏移。
        val runs = mutableListOf<IntRange>()
        var start = -1
        for (x in 0 until image.width) {
            val filled = image.getPixel(x, probeY) != backgroundColor
            if (filled && start < 0) start = x
            if (!filled && start >= 0) {
                runs += start until x
                start = -1
            }
        }
        assertEquals("应定位到 5 个色点，实际 ${runs.size} 个", 5, runs.size)
        // 采样窗口取「该色点自己的横向连续段 + 圆内」：圆心由段中点定（SpaceBetween 的实际
        // 分配受标签宽度影响，算不出来），半径向内收 2dp 以免擦到圆外的白背景。
        fun countIn(index: Int, predicate: (Int, Int, Int) -> Boolean): Int {
            val run = runs[index]
            val cx = (run.first + run.last) / 2
            val radius = ((run.last - run.first) / 2 - 2 * density()).toInt()
            var count = 0
            for (dx in -radius..radius) for (dy in -radius..radius) {
                if (dx * dx + dy * dy > radius * radius) continue
                val x = cx + dx
                val y = probeY + dy
                if (x !in 0 until image.width || y !in 0 until image.height) continue
                val c = image.getPixel(x, y)
                if (predicate((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)) count++
            }
            return count
        }
        val isWhite = { r: Int, g: Int, b: Int -> r > 230 && g > 230 && b > 230 }
        // 深色描边色是 onSurface（#1C1B1F 一带，三分量都 < 60）；
        // 5 个主色里没有任何一个满足它（最深的绿 #146C2E 的 G=108）
        val isDark = { r: Int, g: Int, b: Int -> r < 60 && g < 60 && b < 60 }
        assertTrue("选中的第 1 个色点内应出现白勾，实际 ${countIn(0, isWhite)} 像素", countIn(0, isWhite) > 40)
        assertTrue("选中的第 1 个色点内应出现深色描边，实际 ${countIn(0, isDark)} 像素", countIn(0, isDark) > 10)
        assertEquals("未选中的第 2 个色点内不该有白勾", 0, countIn(1, isWhite))
        assertEquals("未选中的第 2 个色点内不该有深色描边", 0, countIn(1, isDark))
    }
}
