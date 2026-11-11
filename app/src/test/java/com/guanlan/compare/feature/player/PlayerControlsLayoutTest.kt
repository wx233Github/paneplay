package com.guanlan.compare.feature.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import com.guanlan.compare.playback.GestureSettings
import com.guanlan.compare.ui.theme.VideoCompareTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 播放页控件层的**几何门**（320dp 最窄档 + 五枚元素）。
 *
 * 挡的是两条「抄参考实现时很容易被默认值悄悄改回去」的形态：
 * ① 四枚顶栏控件必须是 **40dp** 触点 —— 有人按 Material 的最小触控建议改成 48dp 时，
 *    320dp 宽下五枚元素就要吃掉 240dp，片名只剩一个省略号；
 * ② 进度条**独占一行**、与屏边留出固定内缩（轨端 30dp 的落地形态）—— 退回「时间 + 滑杆 + 按钮」
 *    挤一行的话滑杆只剩一百多 dp，拖动精度按秒算都不够。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
class PlayerControlsLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun show() {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    PlayerScreen(
                        title = "一部名字很长很长很长的纪录片_4K60_HDR_最终版.mkv",
                        metadata = null,
                        player = null,
                        gestures = GestureSettings(),
                        brightness = 0.5f,
                        onBrightnessChange = {},
                        holdSpeed = 2f,
                        filterSettings = VideoFilterSettings.DEFAULT,
                        onFilterSettingsChange = {},
                        seekTargets = PlayerSeekTargets(onPreview = {}, onCommit = {}, onCancel = {}),
                        preview = null,
                        skipTargets = PlayerSkipTargets(
                            hasPrevious = false,
                            hasNext = false,
                            onPrevious = {},
                            onNext = {},
                        ),
                        playlist = PlayerPlaylist(items = emptyList(), onSelect = {}, onRemove = {}, onMove = { _, _ -> }),
                        onRotate = {},
                        pipTargets = PlayerPipTargets(onEnterPip = {}, onVideoBoundsChange = {}),
                        onBack = {},
                        // 续播提示由宿主定文案、界面显示一次就清空；本用例不涉及续播
                        resumeNotice = null,
                        onResumeNoticeShown = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        // 控件进入即隐藏（沉浸）；单击要越过双击窗口才回调
        composeRule.onRoot().performTouchInput { click() }
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
    }

    private fun assertSize(label: String, actual: Dp) {
        assertEquals(
            "「$label」的触点必须是 40dp（关掉 M3 的 48dp 最小触区），实测 ${actual.value}dp",
            40f,
            actual.value,
            0.5f,
        )
    }

    /**
     * 方向键的**字形**必须比另两枚小一圈（用户 2026-11-05「旋转图标太大了吧」）。
     *
     * 判的是图标节点不是触点：触点仍然 40dp，只是 `ScreenRotation` 的字形几乎顶满 24dp 画布，
     * 与另两枚并排时看着大一号，所以单独缩到 20dp。合并树里拿到的是按钮，必须走未合并树。
     */
    @Test
    fun theRotateGlyphIsSmallerThanItsNeighbours() {
        show()
        fun glyphSize(label: String): Float {
            val bounds = composeRule
                .onNodeWithContentDescription(label, useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            return bounds.bottom.value - bounds.top.value
        }
        assertEquals("方向键的图标必须缩到 20dp", 20f, glyphSize("旋转"), 0.5f)
        assertEquals("播放列表的图标保持 24dp", 24f, glyphSize("播放列表"), 0.5f)
        assertEquals("倍速的图标保持 24dp", 24f, glyphSize("倍速"), 0.5f)
    }

    @Test
    fun topBarButtonsStayAtFortyDp() {
        show()
        // 顶栏三枚：返回 + 画中画（用户 2026-11-05 指定放右上角）+ 菜单；
        // 滤镜进菜单磁贴，旋转/播放列表/倍速在右下角落组（由 theCornerControlsSitAtTheBottomRight 判）
        listOf("返回", "画中画", "更多").forEach { label ->
            val bounds = composeRule.onNodeWithContentDescription(label).getUnclippedBoundsInRoot()
            assertSize(label, bounds.right - bounds.left)
            assertSize(label, bounds.bottom - bounds.top)
        }
        val play = composeRule.onNodeWithContentDescription("播放").getUnclippedBoundsInRoot()
        assertSize("播放", play.right - play.left)
    }

    /**
     * 角落组的三枚必须在底栏右端、与播放键同一行（参考的 `BOTTOM_RIGHT` 槽位），
     * 次序按用户 2026-11-05 的指定改成「播放列表 → 旋转 → 倍速」，画中画在**顶栏**右上角。
     */
    @Test
    fun theCornerControlsSitAtTheBottomRight() {
        show()
        val slider = composeRule
            .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .getUnclippedBoundsInRoot()
        val play = composeRule.onNodeWithContentDescription("播放").getUnclippedBoundsInRoot()
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()

        var previousLeft = -Float.MAX_VALUE
        listOf("播放列表", "旋转", "倍速").forEach { label ->
            val bounds = composeRule.onNodeWithContentDescription(label).getUnclippedBoundsInRoot()
            assertSize(label, bounds.right - bounds.left)
            assertTrue(
                "「$label」必须在进度条下一行（角落组在底栏右端），实测 top ${bounds.top.value}dp / 进度条 bottom ${slider.bottom.value}dp",
                bounds.top.value >= slider.bottom.value - 0.5f,
            )
            assertTrue(
                "「$label」必须与播放键同一行，实测 ${bounds.top.value}dp vs ${play.top.value}dp",
                kotlin.math.abs(bounds.top.value - play.top.value) <= 0.5f,
            )
            assertTrue(
                "「$label」次序必须是 播放列表 → 旋转 → 倍速（左到右），实测 ${bounds.left.value}dp",
                bounds.left.value > previousLeft,
            )
            previousLeft = bounds.left.value
        }

        val speed = composeRule.onNodeWithContentDescription("倍速").getUnclippedBoundsInRoot()
        assertTrue(
            "角落组贴右端（8dp 容器内边距），实测距屏边 ${root.right.value - speed.right.value}dp",
            root.right.value - speed.right.value <= 12f,
        )

        val pip = composeRule.onNodeWithContentDescription("画中画").getUnclippedBoundsInRoot()
        assertTrue(
            "画中画必须在顶栏（进度条之上一大截），实测 bottom ${pip.bottom.value}dp / 进度条 top ${slider.top.value}dp",
            pip.bottom.value <= slider.top.value,
        )
    }

    @Test
    fun theSeekbarKeepsItsOwnRowAndSideInset() {
        show()
        val slider = composeRule
            .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .getUnclippedBoundsInRoot()
        val playButton = composeRule.onNodeWithContentDescription("播放").getUnclippedBoundsInRoot()

        // 8dp 容器内边距 + 15dp 额外内缩；M3 Slider 自己还会缩进一截（实测节点左缘 13dp），
        // 屏幕上量到的轨端离屏边是 30dp（见 docs/design-log.md）。这里只锁两件机器能判的事：
        // 内缩确实存在（去掉额外内缩后节点左缘会落到负值）且左右对称。
        assertTrue(
            "进度条必须与两侧屏边留出内缩，实测左缘 ${slider.left.value}dp",
            slider.left.value >= 12f,
        )
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        assertEquals(
            "进度条左右内缩必须对称",
            root.right.value - slider.right.value,
            slider.left.value - root.left.value,
            0.5f,
        )
        assertTrue(
            "播放键必须在进度条**下一行**（同一行会把滑杆挤到一百多 dp，拖动精度不够）",
            playButton.top.value >= slider.bottom.value - 0.5f,
        )
    }
}
