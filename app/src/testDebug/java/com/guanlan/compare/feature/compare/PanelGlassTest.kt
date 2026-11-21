package com.guanlan.compare.feature.compare

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.guanlan.compare.ui.theme.VideoCompareTheme
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.guanlan.compare.ui.glass.PanelGlassMode

/**
 * 控制面板玻璃的离线门。**必须能区分「玻璃生效」与「回落成不透明外壳」两态**。
 *
 * ## 为什么跑在 `sdk = 30`
 * 同 `LiquidGlassToolbarTest`：Robolectric 的 AGSL 编译器编译不了本库的折射着色器
 * （`cannot swizzle value of type 'shader'`），离线环境验不了真折射。`sdk = 30` 恰好是
 * 本项目 `minSdk 29` 的降级分支（`lens`/`blur`/`vibrancy` 全部直接 return），
 * 值得被门守住：**降级不崩 + 玻璃依然透出下层**。
 *
 * ## 两张门，各自的装置
 * 1. [`glassPanelDiffersFromOpaqueShell`]：下层**纯色**，左不透明 / 右玻璃并排 ⇒
 *    两侧像素必须不同。玻璃分支被写成 `Surface`（退化成实色壳体）时这条会红。
 * 2. [`glassPanelSamplesItsOwnRegion`]：下层**左红右绿**，**两侧都是玻璃** ⇒
 *    左玻璃必须更红、右玻璃必须更绿。
 * 这条为什么必须单独测：「玻璃比实色亮/透」这类判据在**采样错位**时照样绿——
 *    面板还是半透明、只是采到了别处的画面。真机上症状是「透出来的内容是旁边那块」，
 *    与「玻璃没生效」长得完全不同却一样难归因。两块玻璃并排才能把「各自采到自己下方」
 *    与「都采到同一处」区分开（只有一块玻璃时两种情形无从分辨）。
 *
 * 装置坑（同工具栏门）：① 两侧内容必须逐字相同，否则仅凭内容差异就能成立；
 * ② 被测件必须 `fillMaxSize` 占满各自半屏，否则量到的是下层背景而非表面色；
 * ③ 取像素必须进程内 `decorView.draw()`，不能落盘再读（Recording 关掉时是空操作）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w390dp-h844dp-xhdpi")
class PanelGlassTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var capturedBackdrop: LayerBackdrop? = null

    /** 面板行在场景里的纵向位置（dp）。 */
    private val panelTopDp = 300
    private val panelHeightDp = 240

    /**
     * 场景骨架：下层是 [leftUnder] / [rightUnder] 两色的视频区替身，下方一行两块面板。
     *
     * 下层经 `toolbarGlassLayer(toolbarEnabled = false, panelEnabled = true, …)` 登记为采样源，
     * 正是「工具栏默认档 + 面板单开玻璃」这一支路——录制层挂载门的真机形态。
     */
    @Composable
    private fun scene(
        leftUnder: Color,
        rightUnder: Color,
        leftIsGlass: Boolean,
        rightIsGlass: Boolean,
    ) {
        val backdrop = rememberLayerBackdrop()
        SideEffect { capturedBackdrop = backdrop }
        Box(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxSize()
                    .toolbarGlassLayer(false, true, false, backdrop),
            ) {
                Box(Modifier.weight(1f).fillMaxHeight().background(leftUnder))
                Box(Modifier.weight(1f).fillMaxHeight().background(rightUnder))
            }
            Row(Modifier.fillMaxWidth().padding(top = panelTopDp.dp).height(panelHeightDp.dp)) {
                Box(Modifier.weight(1f).fillMaxSize()) {
                    PanelShell(glass = leftIsGlass, backdrop = backdrop) {}
                }
                Box(Modifier.weight(1f).fillMaxSize()) {
                    PanelShell(glass = rightIsGlass, backdrop = backdrop) {}
                }
            }
        }
    }

    /**
     * 面板外壳的两种分支：几何与内容完全一致，只差外壳实现——与 `CompareScreen` 同构的简化。
     * 用 `RectangleShape` 而非面板真实圆角：取像素点全在中段，圆角只会缩小有效采样区。
     */
    @Composable
    private fun PanelShell(glass: Boolean, backdrop: LayerBackdrop, content: @Composable () -> Unit) {
        if (!glass) {
            androidx.compose.material3.Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RectangleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
            ) { content() }
        } else {
            Box(
                Modifier.fillMaxSize().panelGlass(
                    mode = PanelGlassMode.LIQUID,
                    backdrop = backdrop,
                    shape = RectangleShape,
                    surfaceColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                ),
            ) { content() }
        }
    }

    private fun renderRoot(): Bitmap {
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    /** 红度：R 相对 G/B 的超出量。下层红透上来会把它抬高。 */
    private fun redness(pixel: Int): Int {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        return r * 2 - g - b
    }

    /** 绿度：G 相对 R/B 的超出量。 */
    private fun greenness(pixel: Int): Int {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        return g * 2 - r - b
    }

    private fun mean(image: Bitmap, xs: IntRange, ys: IntRange, f: (Int) -> Int): Double {
        var sum = 0L
        var n = 0
        for (y in ys) {
            if (y < 0 || y >= image.height) continue
            for (x in xs) {
                if (x < 0 || x >= image.width) continue
                sum += f(image.getPixel(x, y))
                n++
            }
        }
        return if (n == 0) 0.0 else sum.toDouble() / n
    }

    /** 面板中段的屏幕纵向区间（避开顶/底边缘 25%，同时避开圆角与边缘高光）。 */
    private fun panelBand(image: Bitmap): IntRange {
        val density = composeRule.activity.resources.displayMetrics.density
        val top = ((panelTopDp + panelHeightDp * 0.25f) * density).toInt()
        val bottom = ((panelTopDp + panelHeightDp * 0.75f) * density).toInt()
        return top.coerceAtLeast(0)..(bottom.coerceAtMost(image.height - 1))
    }

    /** 左面板中段横向区间（避开中心与边缘）。 */
    private fun leftPanelXs(image: Bitmap): IntRange = (image.width / 8)..(image.width * 3 / 8 - 1)

    /** 右面板中段横向区间。 */
    private fun rightPanelXs(image: Bitmap): IntRange = (image.width * 5 / 8)..(image.width * 7 / 8 - 1)

    @Test
    fun glassPanelDiffersFromOpaqueShell() {
        // 下层纯绿：两侧下层同色 ⇒ 任何像素差异只可能来自外壳分支
        composeRule.setContent {
            VideoCompareTheme {
                scene(
                    leftUnder = Color(0xFF2E7D32),
                    rightUnder = Color(0xFF2E7D32),
                    leftIsGlass = false,
                    rightIsGlass = true,
                )
            }
        }
        val image = renderRoot()
        val band = panelBand(image)

        val opaque = mean(image, leftPanelXs(image), band, ::greenness)
        val glass = mean(image, rightPanelXs(image), band, ::greenness)

        assertTrue(
            "玻璃态与不透明态像素一致（实测 $opaque vs $glass）⇒ 玻璃分支没生效（退化成实色外壳）",
            kotlin.math.abs(opaque - glass) > 5.0,
        )
        assertTrue(
            "玻璃态必须比不透明态更「透」（下层绿透上来）：不透明 $opaque vs 玻璃 $glass",
            glass > opaque,
        )
    }

    @Test
    fun glassPanelSamplesItsOwnRegion() {
        // 下层左红右绿；**两侧都是玻璃**，规格完全相同 ⇒ 差异只能来自各自下方的下层色
        composeRule.setContent {
            VideoCompareTheme {
                scene(
                    leftUnder = Color(0xFFFF0000),
                    rightUnder = Color(0xFF00FF00),
                    leftIsGlass = true,
                    rightIsGlass = true,
                )
            }
        }
        assertTrue("组合期应捕获到 backdrop 实例", capturedBackdrop != null)
        val image = renderRoot()
        val band = panelBand(image)

        val leftRed = mean(image, leftPanelXs(image), band, ::redness)
        val leftGreen = mean(image, leftPanelXs(image), band, ::greenness)
        val rightRed = mean(image, rightPanelXs(image), band, ::redness)
        val rightGreen = mean(image, rightPanelXs(image), band, ::greenness)

        assertTrue(
            "左玻璃面板没有透出下方的红（左红 $leftRed vs 左绿 $leftGreen）⇒ 采样没接上或没生效",
            leftRed > 20.0,
        )
        assertTrue(
            "右玻璃面板没有透出下方的绿（右绿 $rightGreen vs 右红 $rightRed）⇒ 采样没接上或没生效",
            rightGreen > 20.0,
        )
        // 采样错位的形态就是「两块读到的都是同一处」，于是两块各自的**对方色相**也跟着为正。
        // 故必须同时断言反向色相为负：只有「左红且左不绿」+「右绿且右不红」才证明各采各的。
        assertTrue(
            "左玻璃面板同时偏绿（左绿 $leftGreen）⇒ 左右两块采到了同一处（采样错位）", 
            leftGreen < -20.0,
        )
        assertTrue(
            "右玻璃面板同时偏红（右红 $rightRed）⇒ 左右两块采到了同一处（采样错位）",
            rightRed < -20.0,
        )
    }
}
