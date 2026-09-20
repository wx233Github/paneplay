package com.guanlan.compare.feature.compare

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.guanlan.compare.diagnostics.RecompositionProbe
import com.guanlan.compare.media.VideoMetadata
import com.guanlan.compare.playback.SourceRole
import com.guanlan.compare.playback.StepMode
import com.guanlan.compare.session.LoopRange
import com.guanlan.compare.ui.theme.VideoCompareTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.lang.reflect.Proxy

/**
 * 控制面板离线渲染（本机无设备时的视觉验证通道）。
 *
 * 用途：面板改结构（滚动容器、字号、间距、控件增删）后在这里出图，用眼睛比对，
 * 不再依赖「装包→滑动→导出日志」。跑法：
 * `./gradlew testDebugUnitTest --tests "*ControlPanelLayoutTest*" -Proborazzi.test.record=true`
 * （debug 变体才有 ui-test-manifest 的 ComponentActivity，quick 变体没有 → 会报
 * 「Unable to resolve activity」，这是踩过的坑）。
 * 出图：`app/build/roborazzi/` 下的 png。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
@UnstableApi
class ControlPanelLayoutTest {
    @get:Rule
    val composeRule = createComposeRule()

    /** 面板只读 id / isReference / role / metadata，不碰 player，用代理挡掉真实播放器 */
    private fun fakePlayer(): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { _, method, _ ->
        when (method.returnType) {
            Boolean::class.javaPrimitiveType -> false
            Int::class.javaPrimitiveType -> 0
            Long::class.javaPrimitiveType -> 0L
            Float::class.javaPrimitiveType -> 0f
            else -> null
        }
    } as Player

    private fun videos(count: Int): List<CompareVideo> = List(count) { index ->
        CompareVideo(
            id = "video-$index",
            uri = Uri.parse("content://fake/video-$index.mp4"),
            player = fakePlayer(),
            isReference = index == 0,
            metadata = VideoMetadata(
                width = 1920,
                height = 1080,
                mimeType = "video/avc",
                codecString = "avc1.640028",
                frameRate = if (index % 2 == 0) 30f else 24f,
                displayName = "sample-$index.mp4",
                bitrateBps = 8_000_000L,
            ),
            role = if (index == 0) SourceRole.REF else SourceRole.UPSCALE,
        )
    }

    private fun renderPanel() = renderAtFontScale(1f)

    /** 反馈行在屏时的同步卡形态：验证它出现后同步卡内后续内容不被推出卡外。 */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun panelWithPanelMessageFull() {
        renderAtFontScale(
            1f,
            "build/roborazzi/panel-message-full.png",
            panelMessage = "已删除循环 1",
            panelMessageAction = "撤销",
        )
    }

    /** 面板本体（参数固定），供各档位复用；横屏档只换外层宽度约束。 */
    @androidx.compose.runtime.Composable
    private fun ControlDrawerPanelUnderTest(
        panelMessage: String? = null,
        panelMessageAction: String? = null,
    ) {
        ControlDrawerPanel(
            videos = videos(4),
            stepMs = 5_000L,
            stepMode = StepMode.TIME,
            stepFrames = 1,
            referenceFrameRate = 30f,
            playbackSpeed = 1f,
            onPlaybackSpeedChange = {},
            holdSpeed = 2f,
            onHoldSpeedChange = {},
            onStepModeChange = {},
            displayMode = ComparisonDisplayMode.SPLIT,
            resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT,
            onResizeModeChange = {},
            onDisplayModeChange = {},
            offsetsMs = mapOf("video-1" to 100L, "video-2" to -40L),
            loopDraftStartMs = 12_000L,
            loopDraftEndMs = 20_000L,
            loopRanges = listOf(LoopRange(1_000L, 9_000L, note = "开场")),
            activeLoopIndex = 0,
            onSetLoopStart = {},
            onSetLoopEnd = {},
            onAddLoop = {},
            onToggleLoop = {},
            onDeleteLoop = {},
            onClearLoop = {},
            sourceCount = 4,
            panelMessage = panelMessage,
            panelMessageAction = panelMessage?.let { "撤销" },
            onPanelMessageAction = {},
            onStepChange = {},
            onStepFramesChange = {},
            onOffsetChange = { _, _ -> },
            isVideoOverlayEnabled = true,
            onVideoOverlayEnabledChange = {},
            performanceOverlayEnabled = false,
            onPerformanceOverlayEnabledChange = {},
            isFrameOperationRunning = false,
            activeOperationMessage = null,
            modifier = Modifier.fillMaxSize(),
            onClose = {},
        )
    }

    /**
     * 渲染面板。[fontScale] 用来模拟 125%/150%/200% 系统字阶：本项目 AGENTS 要求
     * UI 验证必须含字阶，而固定高度行与长文案正是在放大后才露问题的。
     */
    private fun renderAtFontScale(
        fontScale: Float,
        capturePath: String? = null,
        panelMessage: String? = null,
        panelMessageAction: String? = null,
    ) {
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(1f, fontScale),
            ) {
                VideoCompareTheme {
                    Box(Modifier.fillMaxSize()) {
                        ControlDrawerPanelUnderTest(panelMessage, panelMessageAction)
                    }
                }
            }
        }
        capturePath?.let { composeRule.onRoot().captureRoboImage(it) }
    }

    /**
     * 横屏宿主几何：屏 792×360dp（SHORT_LANDSCAPE）时面板宽
     * `(maxWidth − 96).coerceAtMost(480)` = **480dp**（CompareScreen 的约束）。
     * 这道门原先只有竖屏 390/320dp 两档，横屏从未被出图/断言覆盖 —— 选项行的问题
     * 因此一路漏到用户手上。
     */
    private fun renderPanelAtWidth(width: Dp?) {
        composeRule.setContent {
            VideoCompareTheme {
                val inner: @androidx.compose.runtime.Composable () -> Unit = {
                    ControlDrawerPanelUnderTest()
                }
                if (width == null) Box(Modifier.fillMaxSize()) { inner() }
                else Box(Modifier.fillMaxSize()) { Box(Modifier.width(width).fillMaxHeight()) { inner() } }
            }
        }
    }

    /** 取某文案节点的根坐标边界（判定行与行的相对位置，不依赖像素色彩）。 */
    private fun boundsOf(text: String): androidx.compose.ui.geometry.Rect =
        composeRule.onAllNodesWithText(text)[0].fetchSemanticsNode().boundsInRoot

    @Test
    @Config(sdk = [34], qualifiers = "w792dp-h1600dp-xhdpi")
    fun panelLandscape() {
        renderPanelAtWidth(480.dp)
        composeRule.onNodeWithText("播放与显示").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/panel-landscape.png")
    }

    /**
     * 相邻两行的胶囊不得相接 —— 真机报障「横屏面板里播放与显示的选项都粘在一起」。
     *
     * 实测（本文件 dump 出的真实边界）：三行胶囊首尾相接，布局 bottom=548 /
     * 步进模式 top=548、步进模式 bottom=588 / 步长 top=588 → 竖直间隙 **0dp**，
     * 成排读起来就是一整块。只出图不判抓不到这种「看着不对但说不清哪不对」。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w792dp-h1600dp-xhdpi")
    fun pillRowsAreNotTouchingInLandscape() = assertPillRowsSeparated(480.dp)

    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun pillRowsAreNotTouchingInPortrait() = assertPillRowsSeparated(null)

    private fun assertPillRowsSeparated(width: Dp?) {
        renderPanelAtWidth(width)
        composeRule.onNodeWithText("播放与显示").performClick()
        composeRule.waitForIdle()
        // 「布局/步进模式/步长」三行的当前选项 —— 竖直相邻，就是粘在一起的那三行
        val rows = listOf("滚动", "时间", "5s").map { it to boundsOf(it) }
        rows.zipWithNext().forEach { (a, b) ->
            val gap = b.second.top - a.second.bottom
            assertTrue(
                "「${a.first}」底=${a.second.bottom} 与「${b.first}」顶=${b.second.top} " +
                    "间隙只有 ${gap}dp，成排胶囊会粘在一起（应 ≥ 3dp）",
                gap >= 3f,
            )
        }
    }

    @Test
    fun panelTop() {
        renderPanel()
        composeRule.onRoot().captureRoboImage("build/roborazzi/panel-top.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun panelNarrow() {
        renderPanel()
        composeRule.onRoot().captureRoboImage("build/roborazzi/panel-narrow.png")
    }

    /** 320dp 宽 + 够高：整份面板一屏出图，看分段行与长文案是否溢出。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h1600dp-xhdpi")
    fun panelNarrowFull() {
        renderPanel()
        composeRule.onRoot().captureRoboImage("build/roborazzi/panel-narrow-full.png")
    }

    /** 390dp 宽 + 够高 + 200% 字阶：固定高度行裁剪与长文案换行的真验证。 */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun panelLargeFontFull() {
        renderAtFontScale(2f, "build/roborazzi/panel-font200-full.png")
    }

    /** 200% 字阶 + 320dp：最坏组合。 */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h1600dp-xhdpi")
    fun panelNarrowLargeFontFull() {
        renderAtFontScale(2f, "build/roborazzi/panel-narrow-font200-full.png")
    }

    /**
     * 折叠分组的**行为**回归门（不只是出图）：默认只展开「同步」，点标题行可展开。
     *
     * 面板改折叠形态后，「改布局要先展开播放与显示」是主要交互，标题行必须可点、
     * 且展开的段内容真的出现。这两点错了在真机上就是「点了没反应」，离线照一张图看不出来。
     */
    @Test
    fun foldSectionsDefaultCollapsedAndExpandOnTap() {
        renderPanel()
        composeRule.waitForIdle()
        // 默认：同步段（参考路）可见，其余两段内容不可见
        composeRule.onNodeWithText("参考路").assertExists()
        composeRule.onNodeWithText("布局").assertDoesNotExist()
        composeRule.onNodeWithText("性能标识").assertDoesNotExist()
        // 点「播放与显示」标题行 → 该段展开，同步段仍开着（多段可同时展开）
        composeRule.onNodeWithText("播放与显示").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("布局").assertExists()
        composeRule.onNodeWithText("参考路").assertExists()
        // 点「覆盖与统计」标题行 → 第三段展开
        composeRule.onNodeWithText("视频标识").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("性能标识").assertExists()
        // 再点一次可收起
        composeRule.onNodeWithText("视频标识").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("性能标识").assertDoesNotExist()
    }

    /** 200% 字阶 + 三段全展开：折叠头与内容行都必须不裁剪（最坏组合）。 */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun panelLargeFontAllExpanded() {
        renderAtFontScale(2f)
        composeRule.onNodeWithText("播放与显示").performClick()
        composeRule.onNodeWithText("视频标识").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/panel-font200-expanded.png")
    }

    /** 三段全展开的出图（看得见全部内容，用来比对排版而非默认折叠态）。 */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h2600dp-xhdpi")
    fun panelAllExpanded() {
        renderPanel()
        composeRule.onNodeWithText("播放与显示").performClick()
        composeRule.onNodeWithText("视频标识").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/panel-all-expanded.png")
    }

    /**
     * 滚动 5 次，看内容被重新测量多少次。
     *
     * 这是一个**离线回归门**：面板从 LazyColumn（条目进出视口就要重测一整屏）改成
     * Column + verticalScroll 后，滚动应该只平移、不再触发内容测量。数字大了就说明
     * 惰性/重组又回来了，不用装到真机上才有感觉。开关日志时会把结果打进运行日志。
     */
    @Test
    fun scrollMeasuresContentFewTimes() {
        renderPanel()
        composeRule.waitForIdle()
        // 首帧必须量到（证明探针真的在工作，否则下面的 0 次毫无意义）
        val initial = RecompositionProbe.drain()
        assertTrue("首帧未量到面板布局，探针没生效：$initial", initial?.contains("panelLayout") == true)
        val initialCount = Regex("panelLayout n=(\\d+)").find(initial!!)!!.groupValues[1].toInt()
        repeat(5) {
            composeRule.onRoot().performTouchInput { swipeUp() }
            composeRule.waitForIdle()
        }
        // 滑动期间：0 次（Column + verticalScroll 只平移，不再重测内容）
        val afterScroll = RecompositionProbe.drain()
        val scrollCount = afterScroll?.let { Regex("panelLayout n=(\\d+)").find(it)?.groupValues?.get(1)?.toInt() } ?: 0
        println("PANEL_SCROLL_MEASURE initial=$initialCount scroll=$scrollCount raw=$afterScroll")
        assertTrue(
            "滚动 5 次重测内容 $scrollCount 次（应远小于 5 次）: $afterScroll",
            scrollCount <= 1,
        )
    }


}
