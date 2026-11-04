package com.guanlan.compare.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * 新增行高亮的**像素门**：`newRowFlash` 真的在底色上刷出一层淡色，且强度落在窗口里。
 *
 * 为什么必须量真实像素：这条反馈的全部作用就是「肉眼看到那几行变了颜色」。
 * 源码扫描只能证明 `drawBehind { drawRect(...) }` 写在那儿 —— 颜色写成全透明、alpha 乘错、
 * 或者高亮被**行自己的背景**盖掉（修饰符顺序错），源码上一模一样，屏幕上什么都没有。
 *
 * 两态并排一次画出来：左边进度 1（= 刚刷进来那一瞬），右边进度 0（= 不是新增的行）。
 * 判据取「右边必须是纯白」+「左边按 `NewRowFlashMaxAlpha` 变暗、且只变暗一点点」：
 * 把强度改成 0（不画）或 0.5（太脏，与选中态抢眼）都会红。
 *
 * 每个测试只能调一次 `setContent`；取像素只能走 decorView `draw()`（见 `PaletteDotRowTest`
 * 里那段为什么不能用 `captureToImage()` / roborazzi 落盘）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NewRowFlashRenderTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun midFlashTintsTheSurfaceWhileIdleRowsStayUntouched() {
        composeRule.setContent {
            Box(Modifier.fillMaxSize().background(Color.White)) {
                Row(Modifier.size(width = 160.dp, height = 80.dp)) {
                    // 左：刚刷进来的那一行（时钟取 0.3 = 停住段，形状函数在这一段返回满强度）
                    Box(
                        Modifier
                            .size(80.dp)
                            .newRowFlash(Color.Black) { 0.3f },
                    )
                    // 右：对照组（时钟 0 = 不是新增）
                    Box(
                        Modifier
                            .size(80.dp)
                            .newRowFlash(Color.Black) { 0f },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val bitmap = Bitmap.createBitmap(
            composeRule.activity.window.decorView.width,
            composeRule.activity.window.decorView.height,
            Bitmap.Config.ARGB_8888,
        )
        composeRule.activity.window.decorView.draw(Canvas(bitmap))

        val density = composeRule.density.density
        val y = (40f * density).toInt()
        val flash = bitmap.getPixel((40f * density).toInt(), y)
        val plain = bitmap.getPixel((120f * density).toInt(), y)

        val plainR = android.graphics.Color.red(plain)
        val plainG = android.graphics.Color.green(plain)
        val plainB = android.graphics.Color.blue(plain)
        assertTrue(
            "对照组（时钟 0）必须保持底色不变白（实测 rgb=$plainR/$plainG/$plainB）",
            plainR >= 250 && plainG >= 250 && plainB >= 250,
        )

        val flashR = android.graphics.Color.red(flash)
        assertTrue(
            "高亮必须真的刷在底色上（实测 $flashR，与原底色 $plainR 差 ${plainR - flashR}）",
            plainR - flashR >= 25,
        )
        assertTrue(
            "高亮只能淡压一层，不能盖住底下内容（实测 $flashR）：14% 峰值约压 36 级，再多就和选中态混起来",
            plainR - flashR <= 45,
        )
    }
}
