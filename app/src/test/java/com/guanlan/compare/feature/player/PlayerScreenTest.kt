package com.guanlan.compare.feature.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.guanlan.compare.ui.theme.VideoCompareTheme
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 播放页骨架的行为门。
 *
 * 只覆盖**元数据与播放器就绪之前**这一态（「正在准备」），原因有二：
 * ① 真建 `ExoPlayer` 要有真实解码器与表面，Robolectric 下拿不到（工作区那些门同理，画面靠真机）；
 * ② 这一态本身有两处会错：漏了进度圈会留一块全黑（用户以为崩了）、返回键没接上就是**死页**。
 *
 * 视频面的实际渲染（SDR→TextureView / 非 SDR→SurfaceView、按比例自适应转屏、沉浸全屏）
 * 属于必须真机确认的清单。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PlayerScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val backs = AtomicInteger()

    private val longTitle = "一部名字很长很长很长的纪录片_4K60_HDR_最终版.mkv"

    private fun show(title: String = "春日影像_最终版_4K60.mp4", inPictureInPicture: Boolean = false) {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    PlayerScreen(
                        title = title,
                        metadata = null,
                        player = null,
            gestures = com.guanlan.compare.playback.GestureSettings(),
            brightness = 0.5f,
            onBrightnessChange = {},
            holdSpeed = 2f,
                        filterSettings = com.guanlan.compare.feature.player.VideoFilterSettings.DEFAULT,
                        onFilterSettingsChange = {},
                        seekTargets = PlayerSeekTargets(onPreview = {}, onCommit = {}, onCancel = {}),
                        preview = null,
                        inPictureInPicture = inPictureInPicture,
                        onBack = { backs.incrementAndGet() },
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun textCount(text: String): Int =
        composeRule.onAllNodesWithText(text).fetchSemanticsNodes().size

    /**
     * 点一下画面把控件叫出来。
     *
     * ⚠ 单击要等双击窗口过去才回调（`onTap` 与 `onDoubleTap` 同时在时的必然代价），
     * 只 `waitForIdle` 不会推进那段 `withTimeout` —— 实测会看到「点了没反应」的假红。
     */
    private fun revealControls() {
        composeRule.onRoot().performTouchInput { click() }
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
    }

    @Test
    fun backButtonClosesThePage() {
        show()
        revealControls()

        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForIdle()

        assertEquals("返回键必须真的回调宿主（没接上就是死页，只能靠系统返回）", 1, backs.get())
    }

    /**
     * 进入播放页时**一个控件都不显示**（顶栏的返回/片名/PiP 与底栏进度条整层不在）。
     *
     * 与参考实现 marlboro-advance/mpvEx 同形：它的 `_controlsShown` 初值就是 `false`。
     * 判据取片名节点数——片名只画在控件层里，它不在即整层不在。
     */
    @Test
    fun controlsAreHiddenOnEntry() {
        show()

        assertEquals(
            "进入播放页必须直接是沉浸画面：控件（含片名与返回键）默认一个都不显示",
            0,
            textCount("春日影像_最终版_4K60.mp4"),
        )
    }

    @Test
    fun tappingRevealsTheTitleWhilePreparing() {
        show(title = longTitle)
        revealControls()

        assertEquals(
            "点一下必须叫出控件，且准备期显示片名，让用户知道自己点开的是哪一支（长名字靠省略号收，不得撑破顶栏）",
            1,
            textCount(longTitle),
        )
    }

    /**
     * PiP 里必须整层收掉控件 —— **点也不出**。
     *
     * 点击这一步不可省：控件在播放页本来就默认隐藏，不点的话这条断言与「进入即隐藏」两态同值，
     * 装置坏掉（事件根本没进来）也会绿。
     */
    @Test
    fun controlsStayHiddenInPictureInPictureEvenAfterATap() {
        show(inPictureInPicture = true)
        revealControls()

        assertEquals(
            "PiP 里必须把控件整层收掉：窗口只有巴掌大，控件会盖满画面",
            0,
            textCount("春日影像_最终版_4K60.mp4"),
        )
    }

    @Test
    fun tappingTheSurfaceTogglesTheControls() {
        show()

        revealControls()
        assertEquals(
            "点一下必须把控件叫回来（只能收不能放的话，用户就再也退不出去了）",
            1,
            textCount("春日影像_最终版_4K60.mp4"),
        )

        composeRule.onNodeWithText("春日影像_最终版_4K60.mp4").performTouchInput { click() }
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
        assertEquals(
            "再点一次必须收起控件（全屏观看时控件不能常驻挡着画面）",
            0,
            textCount("春日影像_最终版_4K60.mp4"),
        )
    }
}
