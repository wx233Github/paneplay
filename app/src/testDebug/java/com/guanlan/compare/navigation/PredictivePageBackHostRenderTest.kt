package com.guanlan.compare.navigation

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * `PredictivePageBackHost` 的**像素门**：手势中段，底页必须**同时**被压暗与补位。
 *
 * ## 为什么必须量像素
 * 2026-10-28 真机三连（「页面飞走了底页是空底 / 底页有压暗却不动 / 顶页只到"底栏上方"就结束」）
 * 当初都有源码接线门，且全是绿的——因为那些门只证明「某个标识符还在」，证明不了
 * 「压暗层与位移真的作用在这一帧的底页上」。上一版把两件事交给两个不同对象（页面自己的进度
 * 与全局 depth 注册表），源码看齐、画面却只动一半。
 *
 * ## 装置（两态必须可区分）
 * 底页 = **左 20% 红、其余蓝**，前景 = 绿且整屏：
 * - 压暗：p=0.6 时 `α=0.32×0.4=0.128` ⇒ 红从 229 压到约 200、"蓝"从 229 压到约 200。
 *   去掉压暗层 ⇒ 读数回到原色，判据（<215）立刻红。
 * - 补位：`backgroundShiftPx = 0.25×(0.6W − W) = −0.1W` ⇒ 底页整体左移 10% 屏宽，
 *   红色条带只剩 x∈[0, 0.1W]；不位移时它一直铺到 0.2W。
 *   判据取 x=0.15W：位移 ⇒ 蓝，不位移 ⇒ 红。这两条互不替代。
 *
 * 取像素必须**进程内** `decorView.draw()`：`captureRoboImage` 在 Recording 关掉时是空操作，
 * 门会拿上一次的旧 png 断言、永远不红（本项目踩过）。同理不能用 `captureToImage()`。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w390dp-h844dp-xhdpi")
class PredictivePageBackHostRenderTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val progress = mutableStateOf(0.6f)

    /** 形态与是否处于进场段（Destination 的像素判据要用它们摆位）。 */
    private val kind = mutableStateOf(PredictivePageKind.Stacked)
    private val entering = mutableStateOf(false)

    /** 宿主的激活态：闲置态单独量一次（Destination 的底页横移只在 shown 期间生效）。 */
    private val active = mutableStateOf(true)

    /** 底页：左 1/5 红、其余蓝。 */
    private val backdropRed = Color(0xFFE53935)
    private val backdropBlue = Color(0xFF1E88E5)
    private val foregroundGreen = Color(0xFF43A047)

    private lateinit var host: PredictivePageBackHostState

    @Composable
    private fun scene() {
        val state = rememberPredictivePageBackHostState()
        host = state
        PredictivePageBackHost(
            active = active.value,
            // 普通返回即可：本门只量渲染，不量手势通路
            predictiveEnabled = false,
            // 不走进场补间：进度由测试直接给，避免动画在断言前把值改回去
            animateEntry = false,
            onDismiss = {},
            name = "gate",
            kind = kind.value,
            state = state,
            backdrop = {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth(0.2f).fillMaxHeight().background(backdropRed))
                    Box(Modifier.weight(1f).fillMaxHeight().background(backdropBlue))
                }
            },
            content = { Box(Modifier.fillMaxSize().background(foregroundGreen)) },
        )
        LaunchedEffect(progress.value, entering.value, kind.value) {
            state.progress.floatValue = progress.value
            state.fling.floatValue = 0f
            state.entering = entering.value
            state.exiting = false
        }
    }

    private fun render(): Bitmap {
        composeRule.waitForIdle()
        // 让 setContent 先跑完一帧，LaunchedEffect 写入的进度才进入图形层
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun Bitmap.at(fractionX: Float, fractionY: Float = 0.5f): Color {
        val x = (width * fractionX).toInt().coerceIn(0, width - 1)
        val y = (height * fractionY).toInt().coerceIn(0, height - 1)
        val argb = getPixel(x, y)
        return Color(argb)
    }

    /** 通道值（0..255），便于按"原色 vs 压暗后"给容差。 */
    private fun Color.channel(f: (Color) -> Float): Int = (f(this) * 255f).toInt()

    @Test
    fun backdropIsDimmedAndShiftedAtMidGesture() {
        composeRule.setContent { scene() }
        val bitmap = render()

        // 压暗系数：p=0.6 → α = 0.32×(1−0.6) = 0.128
        val dim = 1f - 0.32f * (1f - 0.6f)

        // ① 压暗：起点底页红（0xE5,0x39,0x35）必须被压到 ~200/50/46。
        // 判据看**红通道**：去掉压暗层它会回到 229（差 30，容差 ±15 能分开两态）。
        val red = bitmap.at(0.05f)
        val redR = red.channel { it.red }
        assertTrue("x=5% 处应是底页红条带，实测 r=$redR g=${red.channel { it.green }}", redR > 150)
        assertTrue(
            "手势中段底页必须被压暗：x=5% 处红通道应 ≈${(0xE5 * dim).toInt()}（不压暗是 229），实测 $redR",
            redR < 215,
        )

        // ② 补位：底页左移 0.1W 后红条带只剩 x∈[0,0.1W]；x=15% 处应为压暗后的蓝（0x1E,0x88,0xE5）。
        //    不位移时这里仍是红（r≈200、b≈46），两态在 b 通道上完全分开。
        val pastBand = bitmap.at(0.15f)
        val blueB = pastBand.channel { it.blue }
        assertTrue(
            "底页必须补位（0.25×(p−1) 屏宽）：x=15% 处应为蓝，实测 r=${pastBand.channel { it.red }} " +
                "b=$blueB",
            pastBand.channel { it.red } < 60 && blueB > 160,
        )
        assertTrue(
            "x=15% 处的底页也必须被压暗（不压暗时 b=229），实测 b=$blueB",
            blueB < 215,
        )

        // ③ 前景在位移后仍整块在场（x=80% 属于前景），且**不压暗**（压暗画在它下面）。
        val front = bitmap.at(0.8f)
        assertEquals(
            "前景不应被压暗（压暗层画在它下面），且必须保持原色 0xA0",
            0xA0,
            front.channel { it.green },
        )
        assertTrue("x=80% 处应是前景（绿），实测 r=${front.channel { it.red }}", front.channel { it.red } < 90)
    }

    /**
     * **底栏目的地**（设置首页 / tab 平级切页）的像素判据：底页与前景**同拍整屏反向横移**，
     * 两层都不淡化、不压暗。
     *
     * 为什么必须落成像素门：`kind` 只是个枚举参数，把它从 `Destination` 改回默认的 `Stacked`
     * 编译照过、界面照开，但设置页会立刻退化成「底页补位 + 压暗 8%」的层级页观感 ——
     * 那正是 2026-11-01 之前 tab 与设置页两套动效的病根形态。只有量像素能把两态分开。
     *
     * 装置同上一门：底页左 20% 红（0xE5 = 229）、其余蓝；前景绿。取 p = 0.6 的**进场段**，
     * 此时前景右移 0.6W（x ≥ 0.4W 被它盖住）、底页左移 0.6W：
     * - Destination（正确）：x=5% 落到**蓝**（红块已被推出屏幕左侧），x=80% 是纯前景绿 0xA0；
     * - Stacked（错）：底页只补位一小段、还被压暗 → x=5% 仍是红且 r < 215；
     * - 底页不动的旧 Destination（错）：x=5% 是红 229（推出没做）。
     */
    @Test
    fun destinationPushesTheBackdropOutWithoutDimmingOrFading() {
        kind.value = PredictivePageKind.Destination
        entering.value = true
        composeRule.setContent { scene() }
        val bitmap = render()

        val pushed = bitmap.at(0.05f)
        val pushedR = pushed.channel { it.red }
        val pushedB = pushed.channel { it.blue }
        assertTrue(
            "底页必须整屏左推（红块应被推出屏幕左侧）：p=0.6 时 x=5% 应为蓝，实测 " +
                "r=$pushedR b=$pushedB；同时**不许压暗** —— 压暗 8% 会把 229 压到约 211，故判 b > 220",
            pushedR < 60 && pushedB > 220,
        )

        val front = bitmap.at(0.8f)
        assertEquals(
            "前景整屏滑入且不淡化（p=0.6 时左边缘在 0.4W，x=80% 已是纯前景绿 0xA0）",
            0xA0,
            front.channel { it.green },
        )
    }

    /**
     * **两层必须始终相邻**的像素判据：底栏目的地的底页在 `(p−1)·宽`，前景在 `+p·宽`，
     * 两者永远正好差一屏 —— 中间不许出现窗口底色。
     *
     * 为什么要单独一枚：上一版写成底页 `−p·宽`（与前景反向），进场时两层同时朝屏幕外飞，
     * 中间露出 `(2p−1)` 屏宽的白底。真机 2026-11-01 录屏在入场首帧量到 **87% 的列是纯白**
     * （`r=g=b=250`），用户原话「tab 切到设置页动画和其他三个界面不一致」——而当时另外三枚像素门
     * 全绿：它们只取 x=5%（靠左，任何写法的底页都在）与 x=80%（前景），**中间那条缝正好绕开**。
     *
     * 判据：p=0.6 时底页铺到 0.6W，故 x=45% 与 x=55% 都必须是底页蓝；
     * 写成 `−p·宽` 时 x=45%/55% 落在缝里 = 窗口白底（250,250,250）。
     */
    @Test
    fun destinationKeepsTheBackdropAdjacentToTheForeground() {
        kind.value = PredictivePageKind.Destination
        entering.value = true
        composeRule.setContent { scene() }
        val bitmap = render()

        listOf(0.45f, 0.55f).forEach { at ->
            val px = bitmap.at(at)
            assertTrue(
                "底页与前景必须相邻、中间不许露窗口底色：p=0.6 时 x=${(at * 100).toInt()}% 应是底页蓝，" +
                    "实测 r=${px.channel { it.red }} g=${px.channel { it.green }} b=${px.channel { it.blue }}" +
                    "（若三层都接近 250 即露出了窗口白底 = 两层朝屏幕外飞）",
                px.channel { it.red } < 60 && px.channel { it.blue } > 200,
            )
        }
    }

    /**
     * **闲置态**的像素判据：宿主没在播任何过渡时，底页必须**停在原地**。
     *
     * 为什么必须落成像素门：`Destination` 的底页按 `-p·宽` 反向横移，而宿主闲置时 `progress`
     * 停在 1（屏外）—— 只要漏掉 `state.shown` 这个前提，底页就被永久推到左边一整个屏宽之外。
     * 2026-11-01 真机报障「除了设置页，其它页面全空白」正是这条：tab 内容（= 设置宿主底页）
     * 整块被推出屏幕，只剩底栏还在。源码门看不出这种"算对了但没画在屏幕上"，
     * 只有量像素能分开两态（漏前提 ⇒ 整屏落到窗口底色，x=80% 不是蓝）。
     */
    @Test
    fun inactiveDestinationLeavesTheBackdropInPlace() {
        kind.value = PredictivePageKind.Destination
        // 闲置：宿主未被激活、进度停在屏外（1f），前景不组合
        active.value = false
        progress.value = 1f
        entering.value = false
        composeRule.setContent { scene() }
        val bitmap = render()

        val band = bitmap.at(0.05f)
        val bandR = band.channel { it.red }
        val bandB = band.channel { it.blue }
        assertTrue(
            "闲置时底页必须原地不动：x=5% 应是红条带（0xE5≈229），实测 r=$bandR b=$bandB",
            bandR > 215 && bandB < 60,
        )

        val rest = bitmap.at(0.8f)
        val restR = rest.channel { it.red }
        val restB = rest.channel { it.blue }
        assertTrue(
            "闲置时底页必须铺满整屏（x=80% 应是蓝）：被推到屏外时这里只剩窗口底色、r 会接近 255，" +
                "实测 r=$restR b=$restB",
            restR < 60 && restB > 200,
        )
    }
}
