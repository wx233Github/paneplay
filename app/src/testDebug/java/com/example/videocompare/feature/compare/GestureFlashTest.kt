package com.example.videocompare.feature.compare

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.example.videocompare.ui.theme.VideoCompareTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 手势反馈与长按徽章的离线渲染核对。
 *
 * 两类反馈都铺在视频画面上，底色深浅不定：深色胶囊在浅色画面（雪景/白墙）上是否够对比、
 * 长按徽章与手势提示是否会撞在一起，纯逻辑测不出，只有出图能看。
 *
 * 跑法：`./gradlew testDebugUnitTest --tests "*GestureFlashTest*" -Proborazzi.test.record=true`
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class GestureFlashTest {
    @get:Rule
    val composeRule = createComposeRule()

    /** 手势瞬时提示（音量/亮度/进退秒数）+ 长按徽章同屏：两者都不能互相压住。 */
    private fun render(fileName: String, backdrop: Color, flash: String, badge: Boolean) {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize().background(backdrop)) {
                    if (badge) {
                        Box(Modifier.align(Alignment.TopCenter).padding(top = 12.dp)) {
                            HoldSpeedBadge(speed = 4f, showSpeed = true)
                        }
                    }
                    Surface(
                        modifier = Modifier.align(Alignment.Center),
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.62f),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(flash, color = Color.White, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/roborazzi/$fileName.png")
    }

    @Test
    fun flashVolumeOnDark() = render("gesture-flash-volume", Color(0xFF141414), "音量 62%", badge = false)

    @Test
    fun flashSeekOnLightVideo() = render("gesture-flash-seek-light", Color(0xFFE8E8E8), "+12s", badge = false)

    /** 长按徽章 + 手势提示同屏：徽章在顶、提示在中央，互不遮挡 */
    @Test
    fun badgeAndFlashTogether() = render("gesture-flash-with-badge", Color(0xFF1E1E1E), "亮度 45%", badge = true)
}
