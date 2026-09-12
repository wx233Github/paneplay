package com.example.videocompare.feature.compare

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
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
 * 长按反馈徽章的离线渲染核对（本机无设备）。
 *
 * 形态按参考图（B 站）定：**视频区居中顶部**浮出深色胶囊 `▸▸ 倍速播放中 4.0x`。
 * 演化史：① 无反馈 → ② 按钮上的进度环（弃，语义是倒计时而非状态）→ ③ 按钮上方的徽章
 * （弃，徽章比按钮宽会把按钮行撑开）→ ④ 视频居中顶部（现）。
 *
 * 出图核对必要：手绘三角 + 深色胶囊在深浅两种视频底上的对比、位置是否压住徽章行，
 * 纯逻辑测不出。
 * 跑法：`./gradlew testDebugUnitTest --tests "*StepHoldFeedbackTest*" -Proborazzi.test.record=true`
 * 出图：`app/build/roborazzi/step-hold-*.png`
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class StepHoldFeedbackTest {
    @get:Rule
    val composeRule = createComposeRule()

    /** 两种视频底色各出一张：深色胶囊在浅色画面（雪景/白墙）上要依然读得出。 */
    private fun render(fileName: String, backdrop: Color, showSpeed: Boolean) {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize().background(backdrop)) {
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp),
                    ) {
                        HoldSpeedBadge(speed = 4f, showSpeed = showSpeed)
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("app/build/roborazzi/$fileName.png")
    }

    @Test
    fun forwardOnDarkVideo() = render("step-hold-forward-dark", Color(0xFF141414), showSpeed = true)

    /** 浅色底：胶囊与文字对比不能糊 */
    @Test
    fun forwardOnLightVideo() = render("step-hold-forward-light", Color(0xFFE8E8E8), showSpeed = true)

    /** 后退长按：语义是回看，不显示倍率 */
    @Test
    fun backwardOnDarkVideo() = render("step-hold-backward-dark", Color(0xFF141414), showSpeed = false)
}
