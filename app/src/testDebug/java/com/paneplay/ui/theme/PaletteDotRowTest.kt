package com.paneplay.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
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
 * 色调网格的**几何门**：8 个 44dp 色点必须在窄屏里排成 **2 行 × 4 列**、且选中勾真的被画出来。
 *
 * 为什么必须量真实像素而不是只看「有没有渲染」：
 * - 色点尺寸是 30dp → 44dp 改过来的；一行 8 个在 320dp（分段内容宽 284dp）下每格仅约 35dp，
 *   只能靠横向滑动看全——这条门守的就是「谁以后把列数改回 5 个以上 / 把色点又放大一档」。
 * - 勾是画在色点**内部**的 `Canvas`，`if (isSelected)` 写错或色点被标签行裁掉时，
 *   图上看起来只是「少了个勾」，没有断言会一路蒙混过去。
 *
 * 行列判定必须用**纵向中心距**，不能用「纵向范围是否相交」：44dp 圆 + 标签只有 3dp 间距，
 * 相邻两行圆心的纵坐标差必须大于圆直径，用「范围相交」会把同一行判定成两行。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PaletteDotRowTest {
    // 用 Android 版规则：需要拿 decorView 自己 draw 取像素（见 render 注释）；
    // 宿主 Activity 由 debug 变体的 ui-test-manifest 提供
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun density() = composeRule.density.density

    /**
     * 在**进程内**取像素，不落盘、不走 roborazzi。
     *
     * 为什么不能用 `captureRoboImage(path)` 再读那个文件：Recording 关掉时它是空操作
     * （常规轮跑 `testDebugUnitTest` 不带 `-Proborazzi.test.record=true`），测试会拿着上一次
     * 留下的旧 png 做断言——**门永远不会红**。实测踩过：把选中勾改成「每个色点都画」，
     * 门依旧全绿。
     *
     * 也不用 `SemanticsNodeInteraction.captureToImage()`：Robolectric 下它在 `waitUntil` 里
     * 等窗口绘制超时（`ComposeTimeoutException`）；可用路径是直接对 decorView `draw()` 到
     * Bitmap——这也正是 roborazzi 落盘时的做法。
     *
     * 每个测试只能调一次 [androidx.compose.ui.test.junit4.ComposeContentTestRule.setContent]。
     */
    private fun render(selected: ToneSeed = ToneSeed.PURPLE, fontScale: Float = 1f): Bitmap {
        composeRule.setContent {
            // 字阶靠 LocalDensity 注入（Robolectric 的 qualifiers 里没有 fontScale）；
            // Compose 里只有 sp 会跟着变，dp 不变——这正是要验的：色点尺寸不该随字阶走。
            val base = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(base.density, fontScale),
            ) {
                PanePlayTheme(toneSeed = selected) {
                    Box(Modifier.width(320.dp).fillMaxSize().padding(horizontal = 18.dp)) {
                        ToneDotGrid(selected = selected, isDark = false, onSelect = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    /** 扫描一行像素，返回「非背景像素的连续段」——每段即一个色点在该行的横切。 */
    private fun runsAt(image: Bitmap, y: Int, background: Int): List<IntRange> {
        val runs = mutableListOf<IntRange>()
        var start = -1
        for (x in 0 until image.width) {
            val filled = image.getPixel(x, y) != background
            if (filled && start < 0) start = x
            if (!filled && start >= 0) {
                runs += start until x
                start = -1
            }
        }
        if (start >= 0) runs += start until image.width
        return runs
    }

    /**
     * 找出全部色点圆心的纵坐标（每行一个）。
     *
     * 判据是「**赤道行**」：只有圆最宽处（≈直径宽）的那几行才同时满足「4 段」且「每段都接近 44dp」。
     * 取这些连续行的中点即圆心。
     *
     * 不要用「行高 ≥ 圆直径」过滤：圆的上下缘宽度从 0 渐变到直径，宽度达标的那段只有 60px
     * 左右（实测 88px 直径的圆只有中段 60px 满足），按 88px 卡会**把每一行都丢掉**（实测踩过，
     * 表现为「8 个色点被判定成 1 行」）。
     */
    private fun dotRowCenters(image: Bitmap, background: Int): List<Int> {
        val fullWidthPx = ToneDotSize.value * density()
        val equatorMinRunPx = (fullWidthPx * 0.95f).toInt()
        val centers = mutableListOf<Int>()
        var bandStart = -1
        for (y in 0 until image.height) {
            val runs = runsAt(image, y, background)
            val isEquator = runs.size == ToneDotColumns &&
                runs.all { (it.last - it.first + 1) >= equatorMinRunPx }
            if (isEquator && bandStart < 0) bandStart = y
            if (!isEquator && bandStart >= 0) {
                centers += (bandStart + y - 1) / 2
                bandStart = -1
            }
        }
        if (bandStart >= 0) centers += (bandStart + image.height - 1) / 2
        return centers
    }

    /**
     * 320dp 上必须是 **2 行 × 4 列**，且最右一列不得被裁（判据是右侧还有背景留白）。
     *
     * 行列判定用**纵向中心距**：同一行内两个色点圆心纵坐标相同；改回一行 8 个时这里会变 1 行，
     * 改回一行 5 个时是 2 行但列数 5/3（不整齐），两种回归都能抓到。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun dotsFormTwoRowsOfFourOnNarrowWidth() {
        val image = render()
        val background = image.getPixel(2, 2)
        val centers = dotRowCenters(image, background)
        assertEquals("320dp 上 8 个色调应排成 2 行，实际 ${centers.size} 行", 2, centers.size)
        // 每行各 4 个（首行圆心所在横切线上的连续段数）
        centers.forEachIndexed { i, cy ->
            val runs = runsAt(image, cy, background)
            assertEquals("第 ${i + 1} 行应有 4 个色点，实际 ${runs.size} 个", ToneDotColumns, runs.size)
            val lastRight = runs.last().last
            val slackDp = (image.width - 1 - lastRight) / density()
            assertTrue(
                "第 ${i + 1} 行最右色点距屏右边仅 ${"%.1f".format(slackDp)}dp（应 ≥6dp，否则窄屏会顶爆）",
                slackDp >= 6f,
            )
        }
        // 行间距必须真的分得开：两行圆心距 ≥ 圆直径（否则视觉上会读成一行）
        val rowGapPx = centers.last() - centers.first()
        assertTrue(
            "两行色点圆心距 ${rowGapPx / density()}dp 小于圆直径 ${ToneDotSize.value}dp，两行会粘在一起",
            rowGapPx >= ToneDotSize.value * density(),
        )
    }

    /**
     * 选中态必须真的画出勾，未选中的一个都没有。
     *
     * 判据是「勾色」而不是固定的白：勾色按**色点自身亮度**选（浅色主题紫 `#6750A4` 亮度低 → 白勾；
     * 深色主题浅紫 `#D0BCFF` 亮度高 → 深勾）。所以这里对选中项断言「白或深色像素成片出现」，
     * 对未选中项断言「两者都没有」——把「每个点都画勾」和「勾根本没画」两种回归都能抓到。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun selectedDotDrawsCheck() {
        val image = render(selected = ToneSeed.PURPLE)
        val background = image.getPixel(2, 2)
        val centers = dotRowCenters(image, background)
        assertTrue("未定位到色点行", centers.isNotEmpty())
        val cy = centers.first()
        val runs = runsAt(image, cy, background)
        assertEquals("首行应有 4 个色点", ToneDotColumns, runs.size)

        // 圆心由该段中点定（SpaceEvenly 的实际分配受标签宽度影响，算不出来），半径向内收 2dp
        fun countIn(index: Int, predicate: (Int, Int, Int) -> Boolean): Int {
            val run = runs[index]
            val cx = (run.first + run.last) / 2
            val radius = ((run.last - run.first) / 2 - 2 * density()).toInt()
            var count = 0
            for (dx in -radius..radius) {
                for (dy in -radius..radius) {
                    if (dx * dx + dy * dy > radius * radius) continue
                    val x = cx + dx
                    val y = cy + dy
                    if (x !in 0 until image.width || y !in 0 until image.height) continue
                    val c = image.getPixel(x, y)
                    if (predicate((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)) count++
                }
            }
            return count
        }
        val isWhite = { r: Int, g: Int, b: Int -> r > 230 && g > 230 && b > 230 }
        val isInk = { r: Int, g: Int, b: Int -> r < 60 && g < 60 && b < 60 }
        val selectedPixels = countIn(0, isWhite) + countIn(0, isInk)
        assertTrue("选中的第 1 个色点内应出现勾（白或深色），实际 $selectedPixels 像素", selectedPixels > 60)
        assertEquals("未选中的第 2 个色点内不该有任何勾", 0, countIn(1, isWhite) + countIn(1, isInk))
    }

    /**
     * 200% 字阶下仍须是 2 行 × 4 列。
     *
     * 这条会被`weight`类布局打脸：色点用的是固定 44dp + `SpaceEvenly`，字号放大只让标签变宽，
     * 列数不该变。若有人把色点改成 `weight(1f)` 均分，200% 下会因为标签撑宽而掉到 3 列。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun dotsStayFourColumnsAtLargeFontScale() {
        val image = render(fontScale = 2f)
        val background = image.getPixel(2, 2)
        val centers = dotRowCenters(image, background)
        assertEquals("大字阶下仍应是 2 行", 2, centers.size)
        centers.forEach { cy ->
            assertEquals("大字阶下每行仍应是 4 个", ToneDotColumns, runsAt(image, cy, background).size)
        }
    }
}
