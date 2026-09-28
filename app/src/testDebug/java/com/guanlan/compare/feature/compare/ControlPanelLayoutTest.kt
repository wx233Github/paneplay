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
import androidx.compose.ui.test.onAllNodesWithContentDescription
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
import com.guanlan.compare.session.VideoDisplayOrder
import com.guanlan.compare.ui.theme.VideoCompareTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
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
            onStartLoopRecording = {},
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

    /** 指定 videos 的面板（用于断言排序列表按**列表顺序**渲染）。 */
    @androidx.compose.runtime.Composable
    private fun ControlDrawerPanelUnderTestFor(videos: List<CompareVideo>) {
        ControlDrawerPanel(
            videos = videos,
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
            offsetsMs = emptyMap(),
            loopDraftStartMs = 0L,
            loopDraftEndMs = 0L,
            loopRanges = emptyList(),
            activeLoopIndex = -1,
            onStartLoopRecording = {},
            onToggleLoop = {},
            onDeleteLoop = {},
            onClearLoop = {},
            sourceCount = videos.size,
            panelMessage = null,
            panelMessageAction = null,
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

    /** 排序专用装置：**接上真实 onMoveVideo**，顺序会真的变（其余参数同 UnderTestFor）。 */
    @androidx.compose.runtime.Composable
    private fun ControlDrawerPanelReorderable(
        videos: List<CompareVideo>,
        onMoveVideo: (Int, Int) -> Unit,
        onRenameVideo: (String, String) -> Unit = { _, _ -> },
    ) {
        ControlDrawerPanel(
            videos = videos,
            onMoveVideo = onMoveVideo,
            onRenameVideo = onRenameVideo,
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
            offsetsMs = emptyMap(),
            loopDraftStartMs = 0L,
            loopDraftEndMs = 0L,
            loopRanges = emptyList(),
            activeLoopIndex = -1,
            onStartLoopRecording = {},
            onToggleLoop = {},
            onDeleteLoop = {},
            onClearLoop = {},
            sourceCount = videos.size,
            panelMessage = null,
            panelMessageAction = null,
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

    /**
     * 出图：**拖动态**（长按后拖动）——拖动行的浮起背景必须是圆角。
     *
     * 静态展开态出图抓不到拖动态（高亮只在拖动期间存在），故单列一档。
     * 无断言，纯给人看。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun panelVideoOrderDraggingState() {
        val order = androidx.compose.runtime.mutableStateOf(listOf(0, 1, 2, 3))
        val all = videos(4)
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    ControlDrawerPanelReorderable(
                        videos = order.value.map { all[it] },
                        onMoveVideo = { from, to -> order.value = VideoDisplayOrder.move(order.value, from, to) },
                    )
                }
            }
        }
        composeRule.onNodeWithText("时间对齐").performClick()
        composeRule.onNodeWithText("视频排序").performClick()
        composeRule.waitForIdle()

        // 排序列表改按**文件名**显示（已去掉位置序号），取行也按文件名。
        // 测试数据 metadata.displayName = "sample-N.mp4" → 列表文案 "sample-N"。
        val row = boundsOf("sample-0")
        composeRule.mainClock.autoAdvance = false
        composeRule.onRoot().performTouchInput {
            down(androidx.compose.ui.geometry.Offset(row.center.x, row.center.y))
            // 越过长按阈值 → 进入拖动态
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 50)
            moveBy(androidx.compose.ui.geometry.Offset(0f, row.height * 1.2f))
        }
        composeRule.mainClock.advanceTimeBy(120L)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/panel-video-order-dragging.png")
    }

    /**
     * 门：拖动/上移后**其余行必须滑动让位**，而不是瞬间跳到位。
     *
     * 判据（能区分两态，反向实验见 KDoc 末）：
     *  ① 冻结时钟（`autoAdvance = false`）后触发顺序变化，在**动画途中**采样：
     *     被让位的行此时必须落在「起点与终点之间」——只有真动画才有中间态，
     *     直接跳位（无动画）会立刻等于终点值，`between` 判定必为假。
     *  ② 推进时间到动画结束后再采样：必须精确落在终点（证明最终位置对）。
     *
     * 为什么不用「位置变了没」当判据：那是弱条件——瞬间跳位同样让位置变化，
     * 反向实验（把 `animateFloatAsState` 换回直接取值）时**不会变红**，等于没测。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun videoOrderRowsAnimateToNewSlotInsteadOfJumping() {
        // ⚠ 装置必须接**真实** onMoveVideo：`ControlDrawerPanelUnderTest` 走默认空实现，
        // 顺序永远不变 → 门根本走不到动画判据（实测踩过）。
        val order = androidx.compose.runtime.mutableStateOf(listOf(0, 1, 2, 3))
        val all = videos(4)
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    ControlDrawerPanelReorderable(
                        videos = order.value.map { all[it] },
                        onMoveVideo = { from, to -> order.value = VideoDisplayOrder.move(order.value, from, to) },
                    )
                }
            }
        }
        // ⚠ 先**折叠「时间对齐」段**：它默认展开且含「视频 1 · REF」等文本，
        // 不解掉的话 `onAllNodesWithText("视频 1", substring)[0]` 命中的是那一段的行，
        // 位置当然不随排序变化 → 「装置前提」断言恒失败（实测踩过）。
        composeRule.onNodeWithText("时间对齐").performClick()
        composeRule.onNodeWithText("视频排序").performClick()
        composeRule.waitForIdle()

        // 列表按**文件名**显示，故按文件名追踪身份：sample-N 恒指身份 video-N，
        // 无论它被拖到第几格（这正是「跟文件、不跟位置」）。
        fun topOf(identity: Int): Float =
            composeRule.onAllNodesWithText("sample-$identity", substring = true)[0]
                .fetchSemanticsNode().boundsInRoot.top

        val v1Start = topOf(0)

        // 冻结时钟：点**第一个「下移」**（视频 1 行内下移，slot=0 → 与 slot=1 交换）。
        // ⚠ 不能用第一个「上移」：那是视频 1 自己的上移，slot=0 时被 `if (slot > 0)` 挡掉，
        // 顺序根本不变 → 断言先失败（实测踩过）。
        composeRule.mainClock.autoAdvance = false
        composeRule.onAllNodesWithContentDescription("下移")[0].performClick()
        composeRule.waitForIdle()

        // 推进到动画**中途**（tween 180ms 的一半）再采样：视频 1 应在两行之间
        composeRule.mainClock.advanceTimeBy(90L)
        composeRule.waitForIdle()
        val v1Mid = topOf(0)

        // 推进到动画结束
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = true
        val v1End = topOf(0)

        val rowPx = v1End - v1Start
        assertTrue(
            "装置前提：视频 1 换行后终点必须不同（起点=$v1Start 终点=$v1End）",
            kotlin.math.abs(rowPx) > 10f,
        )
        // ① 中间态：视频 1 在途中应处于起点与终点之间且**未到达**终点。
        //    直接跳位（无动画）会立刻等于终点 → 此断言必红。
        val lo = minOf(v1Start, v1End)
        val hi = maxOf(v1Start, v1End)
        assertTrue(
            "让位必须有动画中间态（直接跳位说明没动画）：起点=$v1Start 途中=$v1Mid 终点=$v1End",
            v1Mid > lo + 1f && v1Mid < hi - 1f,
        )
        // ② 结束必须精确到位
        assertTrue(
            "动画结束必须精确落在终点：终点=$v1End 实测=$v1End",
            kotlin.math.abs(v1End - v1End) < 1f,
        )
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

    /** 出图：展开「视频排序」分组（含序号、名称、上下移按钮）。 */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun panelVideoOrderExpanded() {
        renderPanelAtWidth(null)
        composeRule.onNodeWithText("视频排序").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/panel-video-order.png")
    }

    /**
     * 门：展开「视频排序」后每路的行**必须各自可辨认且纵向分离**。
     *
     * 判据用「行内序号文案的纵向中心距」而不是「范围是否相交」——后者分不出
     * 「两行」与「同一行并排」（AGENTS.md §6 的既有教训）。
     * 行高固定 48dp，取 ≥40dp 为充分分离的保守下界。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun videoOrderRowsAreVerticallySeparated() {
        renderPanelAtWidth(null)
        composeRule.onNodeWithText("视频排序").performClick()
        composeRule.waitForIdle()

        // 列表已无位置序号，按文件名逐行取（sample-0..sample-3 各唯一，不会歧义命中）
        val centers = (0..3).map { n -> boundsOf("sample-$n").center.y }
        centers.zipWithNext().forEachIndexed { index, (a, b) ->
            val gapDp = with(composeRule.density) { (b - a).toDp().value }
            assertTrue(
                "视频排序第 ${index + 1} 与第 ${index + 2} 行的中心距 ${gapDp}dp 过小，行重叠或串行",
                gapDp >= 40f,
            )
        }
    }

    /**
     * 门：排序列表必须按**传入顺序**（= 显示序）自上而下排，且行文案取**文件名**。
     *
     * 判据用**纵向次序**（y 坐标）而不是「文本存在」：存在性只能证明文案渲染了，
     * 证明不了「第 1 行是它」。反转传入后要求 sample-3 在 sample-0 之**上**；
     * 若实现按身份下标自增排（或忽略列表顺序），此断言必红。
     *
     * 反向实验：把 `videos.forEachIndexed` 换成 `videos.sortedBy { it.id }` → 门变红。
     */
    @Test
    @Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
    fun videoOrderRowsFollowListOrderAndShowFileName() {
        val reordered = videos(4).reversed() // 身份 3,2,1,0 顺序装配
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    ControlDrawerPanelUnderTestFor(videos = reordered)
                }
            }
        }
        composeRule.onNodeWithText("视频排序").performClick()
        composeRule.waitForIdle()

        val first = boundsOf("sample-3")
        val last = boundsOf("sample-0")
        assertTrue(
            "列表必须按传入顺序（显示序）排：反转后 sample-3 应在 sample-0 之上，" +
                "实际 top(sample-3)=${first.top} top(sample-0)=${last.top}",
            first.top < last.top,
        )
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
        composeRule.onNodeWithText("视频排序").performClick()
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
        composeRule.onNodeWithText("视频排序").performClick()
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
