package com.guanlan.compare.feature.compare

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.guanlan.compare.ui.theme.VideoCompareTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 像素门：**条底 2dp 进度线不得戳出条体的圆角**（真机报障「进度线超出了圆角范围」）。
 *
 * ## 为什么必须是像素门
 *
 * 缺陷形态是「圆角被直角方块填掉」——源码扫不出：`clip(shape)` 与 `background(color)` 都在，
 * 只是**顺序**错了（先涂底再 clip 等于没 clip），或 clip 被删掉。判据只有量像素能区分两态。
 *
 * ## 采样点为什么在那里（几何推导，@2x）
 *
 * 条体 32dp（64px）高、`shapes.small`（8dp / 16px）圆角，进度线贴在最后 2dp（4px）。
 * 圆角弧在**底带**处最靠内：条体左边界在 y=30dp 处 x≈3.0dp、在 y=31.75dp 处 x≈6.0dp（px 翻倍）。
 * 所以在底带里距左边缘 2dp 的位置：裁剪生效时它在弧外（读到下层容器色），
 * 裁剪失效时它被进度线的直角块覆盖（读到进度线色）——**同一点、两态两种颜色**。
 *
 * 🚫 不取**最角落那一像素**：那里正好落在弧外的两层抗锯齿之间，两态都可能读到混合色（假绿/假红）。
 * 🚫 不走 `captureRoboImage` 落盘再读：常规轮 Recording 关闭时它是空操作，门会拿旧 png 断言、
 *    永远不红（`VideoBadgeLayoutTest`/`PaletteDotRowTest` 记过这个坑）。这里一律
 *    `decorView.draw(Canvas(bitmap))` 在**进程内**取像素。
 *
 * ## 反向实验（必红）
 *
 * 把 `UndoPlaceholderBar` 的 `.clip(MaterialTheme.shapes.small)` 删掉（保留 `.background(...)`）
 * → 底带两侧角部读到 `primary`（左半）/轨道混色（右半）→ 角部两条断言红；
 * 对照组仍绿（证明装置本身没坏，红的确实是圆角这一条）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class UndoPlaceholderClipTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var barBounds: Rect? = null
    private var containerArgb = 0
    private var progressArgb = 0

    /**
     * 渲染一枚已知尺寸的条体：背景**刻意取容器色** `primaryContainer`。
     *
     * 这样「角部像素 = 容器色」可以被直接读成判据（判据即用户看到的那句话）：裁剪生效时角部
     * 露出的是下层容器色；裁剪失效时角部被进度线/轨道覆盖。背景取别的颜色就只能表达成
     * 「角部不是进度线色」，弱一档（`primaryContainer` 恰好与进度线色差极大，两态都分得开）。
     *
     * 进度取 0.5（左半是进度块、右半是轨道底色）：两侧角部各对应一种「戳出」的形态。
     */
    private fun renderBar() {
        composeRule.setContent {
            VideoCompareTheme {
                val container = MaterialTheme.colorScheme.primaryContainer
                containerArgb = container.toArgb()
                progressArgb = MaterialTheme.colorScheme.primary.toArgb()
                Box(Modifier.fillMaxSize().background(container)) {
                    UndoPlaceholderBar(
                        progress = 0.5f,
                        modifier = Modifier
                            .width(BarWidthDp)
                            .offset(x = BarLeftDp, y = BarTopDp)
                            .onGloballyPositioned { barBounds = it.boundsInWindow() },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        // 进度块是 3.5 秒线性 tween：推到窗口之后才读到「走到一半」的稳定值（0.5 = 左半）
        composeRule.mainClock.advanceTimeBy(UndoPlaceholderWindowMs + 500L)
        composeRule.waitForIdle()
    }

    private fun renderRoot(): Bitmap {
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun pixel(bitmap: Bitmap, x: Int, y: Int): Int {
        assertTrue(
            "采样点必须落在画布内（装置尺寸变了要同步改本门）：($x, $y) / ${bitmap.width}x${bitmap.height}",
            x in 0 until bitmap.width && y in 0 until bitmap.height,
        )
        return bitmap.getPixel(x, y)
    }

    /** 轨道底色 = `primary` 25% alpha 叠在 `primaryContainer` 上（等价原型 `rgba(103,80,164,.25)`）。 */
    private fun blendOver(fg: Int, bg: Int, alpha: Float): Int {
        fun channel(shift: Int): Int {
            val f = (fg shr shift) and 0xFF
            val b = (bg shr shift) and 0xFF
            return (f * alpha + b * (1f - alpha)).roundToInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    private fun channelDistance(a: Int, b: Int): Int {
        fun diff(shift: Int): Int = abs(((a shr shift) and 0xFF) - ((b shr shift) and 0xFF))
        return maxOf(diff(16), diff(8), diff(0))
    }

    private fun hex(color: Int): String = "#%08X".format(color)

    @Test
    fun countdownTrackDoesNotSpillOutOfRoundedCorners() {
        renderBar()
        val bound = requireNotNull(barBounds) { "装置前提：必须量到条体边界（onGloballyPositioned 没回填）" }
        val density = composeRule.activity.resources.displayMetrics.density
        val left = bound.left.roundToInt()
        val top = bound.top.roundToInt()
        val width = bound.width.roundToInt()
        val height = bound.height.roundToInt()
        assertTrue(
            "装置前提：条体必须放在窗口内（实测 left=$left top=$top ${width}x$height）",
            width > 0 && height > 0 && left >= 0 && top >= 0,
        )
        assertTrue(
            "装置前提：条体宽度应≈${BarWidthDp.value}dp（实测 ${width}px / density=$density）",
            abs(width - (BarWidthDp.value * density).roundToInt()) <= 2,
        )
        val bitmap = renderRoot()

        // 底带 = 条体最后 2dp（进度线所在那一带）；取其中线，避开最底一行的抗锯齿
        val trackPx = (UndoPlaceholderTrackHeight.value * density).roundToInt()
        val bandY = (top + height - trackPx / 2).coerceIn(top, top + height - 1)
        // 距左右边缘 2dp：在圆角弧**之外**（见类注释的几何推导），但仍在进度线/轨道的横向范围内
        val inset = (2f * density).roundToInt()

        // ── 对照组（先跑）：装置必须真的画出了进度线 ──
        val progressMid = pixel(bitmap, left + (width * 0.25f).roundToInt(), bandY)
        assertEquals(
            "对照：底带左 1/4 处必须是进度线色（primary）—— 不是就说明装置根本没画出进度线，" +
                "角部那两条断言会变成假绿。实测 ${hex(progressMid)}，期望 ${hex(progressArgb)}",
            progressArgb,
            progressMid,
        )
        val expectedTrack = blendOver(progressArgb, containerArgb, 0.25f)
        val trackMid = pixel(bitmap, left + (width * 0.75f).roundToInt(), bandY)
        assertTrue(
            "对照：底带右 1/4 处必须是轨道底色（primary 25% 叠 primaryContainer，等价 " +
                "`rgba(103,80,164,.25)`）—— 实测 ${hex(trackMid)}，期望≈${hex(expectedTrack)}；" +
                "若这里读到容器色，说明轨道整条没画出来",
            channelDistance(trackMid, expectedTrack) <= 6,
        )

        // ── 判据：底带两侧的角部像素都必须是容器色 ──
        // 两条角**一起**断言：一次反向注入就能同时看到两侧的实测值。分两条断言时左角先抛，
        // 右角的实测值永远看不到，「右下也红」就成了没有证据的话。
        val cornerLeft = pixel(bitmap, left + inset, bandY)
        val cornerRight = pixel(bitmap, left + width - inset - 1, bandY)
        assertEquals(
            "条体左下/右下角（圆角内）必须露出容器色 primaryContainer：左下 ${hex(cornerLeft)}、" +
                "右下 ${hex(cornerRight)}，期望两处都是 ${hex(containerArgb)}" +
                "（该处进度线色 ${hex(progressArgb)}、轨道底色 ${hex(expectedTrack)}）。" +
                "进度线/轨道的直角块戳出圆角时，左下读到进度线色 primary、右下读到轨道混色" +
                "（真机报障「进度线超出了圆角范围」）",
            listOf(containerArgb, containerArgb),
            listOf(cornerLeft, cornerRight),
        )
    }

    private companion object {
        /** 条体宽度：给足横向采样空间，且远大于圆角半径。 */
        val BarWidthDp = 200.dp

        /** 起点：远离屏幕边缘，避免窗口 inset/系统栏影响采样。 */
        val BarLeftDp = 40.dp
        val BarTopDp = 100.dp
    }
}
