package com.guanlan.compare.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 主题揭示动画的**离线出图**（人类看的，无断言——机器判据在 `ThemeRevealTest` 与
 * `ColorWiringTest`）。这条验证「圆真的从点击处长出来、且旧帧真的被冻结」。
 *
 * ⚠ 必须用**真正的** `themeRevealEffect` 出图，而不是画一份几何副本：副本只能证明
 * 「几何算对了」，证明不了「layer.record 抓帧 + drawLayer 反向圆」这套真机制可用
 * ——后者恰恰最容易到真机才暴露（Robolectric 的离屏录制能力有限，本测试同时也是
 * 「这套 API 在本项目依赖与 NATIVE 图形下可用」的证据）。
 *
 * ⚠ 每个测试只调一次 `setContent`（Compose 限制），多张图靠推进动画时钟实现。
 * 跑法：`./gradlew testDebugUnitTest --tests "*ThemeRevealRenderTest*" -Proborazzi.test.record=true`
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class ThemeRevealRenderTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var reveal by mutableStateOf<ThemeRevealRequest?>(null)
    private var dark by mutableStateOf(false)

    /**
     * 揭示的三个时刻：圆刚长出、扩到一半、铺满。
     *
     * 看什么：圆**内**必须是深色（新主题实况内容），圆**外**必须是浅色（被冻结的旧帧）。
     * 抓帧失效时圆外也会是深色（等于没有揭示）；圆心算错时圆会从屏幕中心长出来。
     */
    @Test
    fun revealExpandsFromClickPointUsingRealModifier() {
        composeRule.setContent {
            VideoCompareTheme(
                themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT,
                toneSeed = ToneSeed.PURPLE,
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .themeRevealEffect(reveal) { reveal = null }
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (dark) "深色（新主题）" else "浅色（旧主题）",
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }
        // ① 先让浅色稳定渲染——抓帧图层里存的正是这一帧（旧主题）。
        composeRule.waitForIdle()

        // ② 切主题 + 触发揭示（真机上由点击胶囊同时发生），随后按毫秒推进动画时钟。
        composeRule.mainClock.autoAdvance = false
        dark = true
        reveal = ThemeRevealRequest(Offset(620f, 300f))
        listOf(180L to "p20", 180L to "p50", 180L to "p95", 180L to "p100", 180L to "p120").forEach { (step, name) ->
            composeRule.mainClock.advanceTimeBy(step)
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage("build/roborazzi/theme-reveal-real-$name.png")
        }
    }
}
