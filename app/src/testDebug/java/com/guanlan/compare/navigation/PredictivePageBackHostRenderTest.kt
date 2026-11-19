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

    private val entering = mutableStateOf(false)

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
            state = state,
            backdrop = {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth(0.2f).fillMaxHeight().background(backdropRed))
                    Box(Modifier.weight(1f).fillMaxHeight().background(backdropBlue))
                }
            },
            content = { Box(Modifier.fillMaxSize().background(foregroundGreen)) },
        )
        LaunchedEffect(progress.value, entering.value) {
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
}
