package com.example.videocompare.feature.compare

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.example.videocompare.ui.theme.VideoCompareTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 长按反馈的离线渲染核对（本机无设备）。
 *
 * 反馈形态按 B 站改过一次：原先是按钮上的进度环（Canvas 手绘 `drawArc`，`topLeft`/`size`
 * 要按线宽内缩，画错的表现是「环不可见 / 被裁一半」），现在换成按钮上方的
 * 「▸▸ 倍速播放中 4.0x」徽章——环表达的是「还要按多久才生效」（倒计时），而长按语义是
 * 「按住期间一直处于快进态」，两者不是一回事。
 *
 * 出图核对依然必要：徽章是手绘三角 + 深色胶囊，位置/遮挡/字阶都只有出图才看得出。
 * 跑法：`./gradlew testDebugUnitTest --tests "*StepHoldFeedbackTest*" -Proborazzi.test.record=true`
 * 出图：`app/build/roborazzi/step-hold-*.png`
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class StepHoldFeedbackTest {
    @get:Rule
    val composeRule = createComposeRule()

    /**
     * 两种视频底色各出一张：徽章是深色胶囊+白字，浅色底上才看得出是否够对比。
     *
     * [advanceMs] 用受控时钟推进动画：只捕 idle 的话倍率恒为 1.0x，看不到数字
     * 「从 1x 涨到 4x」这个过程（直接跳 4.0x 的写法就混过去了）。
     */
    private fun render(
        fileName: String,
        backdrop: Color,
        forcePressing: Boolean,
        forward: Boolean = true,
        advanceMs: Long = 0L,
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            VideoCompareTheme {
                Box(
                    Modifier.fillMaxSize().background(backdrop),
                    contentAlignment = Alignment.Center,
                ) {
                    RepeatStepButton(
                        icon = if (forward) Icons.Default.FastForward else Icons.Default.FastRewind,
                        contentDescription = if (forward) "前进" else "后退",
                        onStep = {},
                        holdSpeed = 4f,
                        forwardHold = forward,
                        forcePressing = forcePressing,
                    )
                }
            }
        }
        if (advanceMs > 0L) composeRule.mainClock.advanceTimeBy(advanceMs)
        composeRule.onRoot().captureRoboImage("app/build/roborazzi/$fileName.png")
    }

    @Test
    fun idleOnDarkVideo() = render("step-hold-idle-dark", Color(0xFF141414), forcePressing = false)

    /** 动画走完：徽章应显示最终倍率 4.0x */
    @Test
    fun pressingOnDarkVideo() = render("step-hold-pressing-dark", Color(0xFF141414), forcePressing = true, advanceMs = 400L)

    /** 动画中途：倍率应停在 1x~4x 之间，不是直接满值 */
    @Test
    fun pressingMidAnimation() = render("step-hold-pressing-mid", Color(0xFF141414), forcePressing = true, advanceMs = 130L)

    /** 浅色底：胶囊与文字对比不能糊 */
    @Test
    fun pressingOnLightVideo() = render("step-hold-pressing-light", Color(0xFFE8E8E8), forcePressing = true, advanceMs = 400L)

    /** 后退长按：语义是回看，不显示倍率 */
    @Test
    fun pressingBackward() = render("step-hold-pressing-back", Color(0xFF141414), forcePressing = true, forward = false, advanceMs = 400L)
}
