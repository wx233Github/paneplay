package com.example.videocompare.feature.compare

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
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
 * 步进键长按反馈的离线渲染核对（本机无设备）。
 *
 * 为什么必须有：进度环是 Canvas 手绘（`drawArc` 的 `topLeft`/`size` 要按线宽内缩），
 * 画错的表现是「环不可见 / 被裁一半 / 只在某一侧」——纯逻辑测试测不出，只能出图看。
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
     * 深色视频底 + 浅色视频底各出一张：白环在两种底上都要读得出。
     *
     * [advanceMs] 用受控时钟推进动画：只捕到 idle 的话环形永远是满格，
     * 看不到「环在走」这个关键形态（画错成半圈/偏心也看不出来）。
     */
    private fun render(fileName: String, backdrop: Color, forcePressing: Boolean, advanceMs: Long = 0L) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            VideoCompareTheme {
                Box(
                    Modifier.fillMaxSize().background(backdrop),
                    contentAlignment = Alignment.Center,
                ) {
                    RepeatStepButton(
                        icon = Icons.Default.FastForward,
                        contentDescription = "前进",
                        onStep = {},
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

    /** 走到一半：环应是一段从正上方顺时针起画的弧，不是整圈 */
    @Test
    fun pressingOnDarkVideo() = render("step-hold-pressing-dark", Color(0xFF141414), forcePressing = true, advanceMs = 175L)

    @Test
    fun pressingOnLightVideo() = render("step-hold-pressing-light", Color(0xFFE8E8E8), forcePressing = true, advanceMs = 175L)

    /** 走满：进入长按态后的收尾形态 */
    @Test
    fun holdTriggeredOnDarkVideo() = render("step-hold-full-dark", Color(0xFF141414), forcePressing = true, advanceMs = 400L)
}
