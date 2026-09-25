package com.guanlan.compare.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * `ScrollFadeBox` 的**像素级**门：左右两侧的边缘真的被擦掉了。
 *
 * 危害：`ScrollFadeWiringTest` 只能证明「接线在」——它读源码，证不了像素。
 * 若机理由 `DstOut` 退回「叠一层底色」，源码里那几个标识符还在、接线门照样绿，
 * 而真机上观感是「内容被竖向截断」而不是渐渐淡出。
 *
 * 装置（与 `LiquidGlassToolbarTest.scrollFadeErasesToUnderlay` 同一思路）：
 * **绿色下层 + 白色内容**，内容两端各有一条渐隐带。
 * - 内容本色是白（绿度低）；
 * - 真擦除 ⇒ 渐隐带末端露出绿色下层（绿度高）；
 * - 叠底色 ⇒ 末端只是「白了又叠一层」，绿度不会抬起来。
 *
 * ⚠ 下层必须与内容**异色**：白内容 + 白掩码时注入缺陷照样绿（弱装置，项目踩过）。
 * ⚠ 取像素必须**进程内** `decorView.draw()`，不能落盘再读（Recording 关掉时是空操作，
 *    门会拿旧 png 断言、永远不红）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w390dp-h844dp-xhdpi")
class ScrollFadeRenderTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val topDp = 200
    private val heightDp = 60
    private val leftDp = 40
    private val rightDp = 340
    /** 两侧渐隐带宽度（dp）。 */
    private val bandDp = 60
    /** 内容超出容器的宽度（dp），保证两个方向都能滚。 */
    private val overflowDp = 400
    /** 初始滚动位置（dp）：取一半，让 `canScrollBackward` 与 `canScrollForward` 同时为真。 */
    private val middleScrollDp = 200

    /**
     * 场景：绿色下层上放一块**内容宽度超出容器**的可滚动区，容器自身带左右渐隐。
     *
     * ⚠ 滚动位置必须**从中间开始**（`initial`）：初始位置为 0 时 `canScrollBackward = false`，
     * 左缘本来就不该有渐隐——那时测左缘会误判成「缺陷」（实测踩过）。滚到中间两侧才都在。
     *
     * 内容用白色并铺满可滚动区，这样在容器左右两端（渐隐带处）能明确分辨
     * 「擦除露出绿色」与「仍是白色」。
     */
    @Composable
    private fun scene() {
        val density = LocalDensity.current
        val scrollState = rememberScrollState(initial = with(density) { middleScrollDp.dp.roundToPx() })
        Box(Modifier.fillMaxSize().background(Color(0xFF2E7D32))) {
            Box(
                Modifier
                    .padding(top = topDp.dp, start = leftDp.dp)
                    .width((rightDp - leftDp).dp)
                    .height(heightDp.dp),
            ) {
                ScrollFadeBox(
                    scrollState = scrollState,
                    fadeWidth = bandDp.dp,
                    fadeHeight = heightDp.dp,
                ) { rowModifier ->
                    Box(rowModifier.height(heightDp.dp)) {
                        Box(
                            Modifier
                                .width((rightDp - leftDp + overflowDp).dp)
                                .height(heightDp.dp)
                                .background(Color.White),
                        )
                    }
                }
                // 居中放个标记，确认容器确实画出来了（不参与像素判据）
                Text("", Modifier.align(Alignment.Center))
            }
        }
    }

    private fun renderRoot(): Bitmap {
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    /** 绿色程度：G 相对 R/B 的超出量。下层绿色透上来会把它抬高。 */
    private fun greenness(pixel: Int): Int {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        return g * 2 - r - b
    }

    /**
     * 装置自检：绿色下层必须真的存在，否则后续判据全无意义
     * （若下层没画出来，「末端绿度高」就只能来自别处）。
     */
    @Test
    fun underlayIsPresent() {
        composeRule.setContent { scene() }
        val image = renderRoot()
        val density = composeRule.density.density
        val y = ((topDp + heightDp / 2f) * density).toInt()
        // 容器左侧外 10dp 处应是纯下层绿
        val underlayX = ((leftDp - 10) * density).toInt()
        val underlay = greenness(image.getPixel(underlayX, y))
        assertTrue("装置坏了：下层应为显著绿色（实测绿度 $underlay）", underlay > 150)
    }

    /**
     * **左缘**渐隐必须真的擦除：带内靠末端处应露出绿色下层。
     *
     * 反向实验：去掉 `ScrollFadeBox` 里的 `canScrollBackward` 分支 → 本门变红
     * （该处仍是白内容本色）。
     */
    @Test
    fun leftFadeErasesToUnderlay() {
        composeRule.setContent { scene() }
        val image = renderRoot()
        val density = composeRule.density.density
        val y = ((topDp + heightDp / 2f) * density).toInt()

        val bandLeftPx = (leftDp * density).toInt()
        val bandRightPx = ((leftDp + bandDp) * density).toInt()
        // 左缘末端（最靠左 1/4 处）：应已被擦掉大半
        val probeX = bandRightPx - (bandRightPx - bandLeftPx) * 3 / 4
        // 参照 1：带右侧的内容本色（纯白，绿度低）
        val solidX = ((leftDp + bandDp + 10) * density).toInt()
        val solid = greenness(image.getPixel(solidX, y))
        // 参照 2：容器外
        val underlayX = ((leftDp - 10) * density).toInt()
        val underlay = greenness(image.getPixel(underlayX, y))
        val probe = greenness(image.getPixel(probeX, y))

        assertTrue(
            "装置坏了：内容本色应接近白（绿度低），下层应显著绿（solid=$solid underlay=$underlay）",
            underlay > solid + 60,
        )
        assertTrue(
            "左缘渐隐末端没露出下层（probe=$probe solid=$solid underlay=$underlay）：" +
                "左缘没有做擦除（真机缺陷：第一个选项被硬切一半）",
            probe > (solid + underlay) / 2,
        )
    }

    /**
     * **右缘**渐隐同样必须真的擦除。
     *
     * 反向实验：去掉 `canScrollForward` 分支 → 本门变红。
     */
    @Test
    fun rightFadeErasesToUnderlay() {
        composeRule.setContent { scene() }
        val image = renderRoot()
        val density = composeRule.density.density
        val y = ((topDp + heightDp / 2f) * density).toInt()

        val bandRightPx = (rightDp * density).toInt()
        val bandLeftPx = ((rightDp - bandDp) * density).toInt()
        // 右缘末端（靠右 3/4 处）
        val probeX = bandLeftPx + (bandRightPx - bandLeftPx) * 3 / 4
        val solidX = ((rightDp - bandDp - 10) * density).toInt()
        val solid = greenness(image.getPixel(solidX, y))
        val underlayX = ((rightDp + 10) * density).toInt()
        val underlay = greenness(image.getPixel(underlayX, y))
        val probe = greenness(image.getPixel(probeX, y))

        assertTrue(
            "装置坏了：内容本色应接近白（绿度低），下层应显著绿（solid=$solid underlay=$underlay）",
            underlay > solid + 60,
        )
        assertTrue(
            "右缘渐隐末端没露出下层（probe=$probe solid=$solid underlay=$underlay）：" +
                "右缘没有做擦除（真机缺陷：内容被竖向截断而不是淡出）",
            probe > (solid + underlay) / 2,
        )
    }
}
