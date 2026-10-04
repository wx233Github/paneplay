package com.guanlan.compare.feature.compare

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.guanlan.compare.media.VideoMetadata
import com.guanlan.compare.playback.SourceRole
import com.guanlan.compare.playback.StepMode
import com.guanlan.compare.ui.theme.VideoCompareTheme
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 「视频列表」行接入行内撤销占位条的**行为门**：装真 `ControlDrawerPanel`，按 id 把某一路标记为
 * 待删（`pendingVideoDeletes` = 宿主暂存态的原样），量用户能看到/能点的东西。
 *
 * 为什么不能只靠源码门（`UndoTipMotionWiringTest.videoRowStagesThenCommitInsteadOfDeletingInline`）：
 * 源码扫描只证明「`interactable` 传给了那几个 `enabled`」，证不了**装到面板里之后**：
 *  ① 矮条真出现在那一行、文案是「已删除视频」；
 *  ② 那一行的眼睛/垃圾桶/改名真的点不动（点了不回调），而其它行照常；
 *  ③ 列表行数不变（占位期不减行、行不移位）；
 *  ⑤ 「撤销」后该行**恢复原样**（矮条消失、行内控件重新可点）——宿主此时只是把它从暂存里摘掉，
 *     面板收到的就是空集（见 `undoRestoresTheRowInPlace`）；
 *  ④ **长按拖动**这一路真的被挡住——它不是按钮、不吃 `interactable`，是容器手势里单独判的，
 *     源码里 `it.id !in pendingVideoDeletesState` 写对了也可能判错对象。
 *
 * ④ 带**对照组**：同一次注入先拖占位行（必须不产生换位），再拖非占位行（必须产生换位）。
 * 只有两条一起过，才说明「拖不动」是分支判对了，而不是装置根本没把手势送进去
 * （`GestureBrightnessE2ETest` 记过同一条纪律）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
@UnstableApi
class UndoPlaceholderVideoRowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val undoClicks = AtomicInteger()
    private val deleteClicks = AtomicInteger()
    private val hideClicks = AtomicInteger()
    private val moveCalls = mutableListOf<Pair<Int, Int>>()

    /** 面板收到的暂存态（宿主 `pendingVideoDeletes` 的原样）：撤销就是把它摘掉后重新喂进来。 */
    private var pendingState by mutableStateOf<Set<String>>(emptySet())

    /** 假播放器：只要 `getApplicationLooper()` 回主 Looper（否则 `PlayerView.setPlayer` 抛异常）。 */
    private fun fakePlayer(): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { proxy, method, args ->
        when (method.name) {
            "equals" -> proxy === args?.getOrNull(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "FakePlayer"
        }
        if (method.name == "getApplicationLooper") return@newProxyInstance android.os.Looper.getMainLooper()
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
                width = 1920, height = 1080, mimeType = "video/avc", displayName = "s-$index.mp4",
            ),
            role = if (index == 0) SourceRole.REF else SourceRole.UPSCALE,
        )
    }

    /**
     * 装 3 路视频的面板，把 [pending] 里的 id 标记为「已进入撤销占位、尚未落地」。
     *
     * 暂存态走 [pendingState]：测试可以像宿主那样原地增删（撤销 → 摘掉 id），不必重挂内容
     * （`setContent` 每个测试只能调一次）。
     */
    private fun showPanel(pending: Set<String>) {
        pendingState = pending
        val list = videos(3)
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    ControlDrawerPanel(
                        onRoleChange = { _, _ -> },
                        videos = list,
                        orderListVideos = list,
                        onMoveVideo = { from, to -> moveCalls += from to to },
                        canHideVideo = true,
                        canDeleteVideo = true,
                        onToggleHidden = { hideClicks.incrementAndGet() },
                        onDeleteVideo = { deleteClicks.incrementAndGet() },
                        pendingVideoDeletes = pendingState,
                        onUndoVideoDelete = { undoClicks.incrementAndGet() },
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
                        pendingLoopClearCount = 0,
                        onUndoLoopClear = {},
                        sourceCount = 3,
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
            }
        }
        composeRule.waitForIdle()
        // 收起默认展开的「时间对齐」，再展开「视频列表」（同 VideoOrderDragRenderTest：避免同名文案干扰取行）
        composeRule.onNodeWithText("时间对齐").performClick()
        composeRule.onNodeWithText("视频列表").performClick()
        composeRule.waitForIdle()
    }

    /** 按内容描述统计**语义上被禁用**的节点数（`enabled = false`）。 */
    private fun disabledCount(description: String): Int =
        composeRule.onAllNodesWithContentDescription(description).fetchSemanticsNodes()
            .count { it.config.getOrNull(SemanticsProperties.Disabled) != null }

    private fun countWithDescription(description: String): Int =
        composeRule.onAllNodesWithContentDescription(description).fetchSemanticsNodes().size

    /** 点那一枚被禁用的控件（按语义属性找，不靠下标猜行序）。 */
    private fun clickDisabled(description: String) {
        val nodes = composeRule.onAllNodesWithContentDescription(description).fetchSemanticsNodes()
        val index = nodes.indexOfFirst { it.config.getOrNull(SemanticsProperties.Disabled) != null }
        assertTrue("前提：必须存在一枚被禁用的「$description」", index >= 0)
        composeRule.onAllNodesWithContentDescription(description)[index].performClick()
    }

    private fun rowBounds(index: Int) =
        composeRule.onAllNodesWithContentDescription("长按拖动排序")[index].fetchSemanticsNode().boundsInRoot

    /**
     * 行距（px）：取两枚**非占位**把手（第 0、2 行）的中心距除以 2。
     *
     * ⚠ 两个坑（都实测踩过）：不能用**相邻两行**——占位行的原行内容上移了 8dp，中心距会少 16px
     * （实测 80px 而非 96px）；也不能用**把手自身高度**（18dp / 36px）。行距算小一点，
     * 「指针 y / 行距」就永远落在原行，换位回调一辈子不触发（首版就是这么假绿的）。
     */
    private fun rowPitchPx(): Float = (rowBounds(2).center.y - rowBounds(0).center.y) / 2f

    /** 长按拖动第 [index] 行（注入法同 `VideoOrderDragRenderTest`：一次性注入完整手势）。 */
    private fun longPressDragRow(index: Int) {
        val row = rowBounds(index)
        val pitch = rowPitchPx()
        assertTrue("装置前提：行距必须为正（实测 $pitch px）", pitch > 0f)
        composeRule.mainClock.autoAdvance = false
        composeRule.onRoot().performTouchInput {
            down(Offset(row.center.x, row.center.y))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 50)
            // 分三拍走满 2 行：跨行这件事只看**终点**的指针 y，多拍一是稳（长按判定可能吃掉第一拍），
            // 二是贴近真机的连续拖动。
            repeat(3) {
                moveBy(Offset(0f, pitch * 0.7f))
                advanceEventTime(20)
            }
            up()
        }
        composeRule.mainClock.advanceTimeBy(120L)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
    }

    @Test
    fun pendingRowShowsPlaceholderAndKeepsListAndItsOwnControlsInert() {
        showPanel(pending = setOf("video-1"))

        assertEquals(
            "占位行必须出现行内矮条（文案「已删除视频」）",
            1,
            composeRule.onAllNodesWithText("已删除视频").fetchSemanticsNodes().size,
        )
        assertEquals(
            "占位期列表行数不得变：三行仍在（删除要等 3.5 秒窗口走满才落地，行是撤销入口的承载位）",
            3,
            countWithDescription("长按拖动排序"),
        )
        // 只有 video-1 那一行的三个行内控件被关掉（其它两行照常可点）
        for (description in listOf("隐藏", "删除", "重命名")) {
            assertEquals("前提：三行都有「$description」控件", 3, countWithDescription(description))
            assertEquals(
                "占位期必须**恰好一行**的「$description」被禁用：整表全禁说明 interactable 传错，" +
                    "一个都没禁说明没接到 enabled 上",
                1,
                disabledCount(description),
            )
        }
        // 点禁用控件不得回调（Compose 里禁用节点仍在命中路径上，靠 enabled 拦）。
        // 禁用节点按语义属性定位，不假设「第 2 个就是占位行」。
        clickDisabled("删除")
        clickDisabled("隐藏")
        assertEquals("占位期点垃圾桶不得回调", 0, deleteClicks.get())
        assertEquals("占位期点眼睛不得回调", 0, hideClicks.get())

        assertEquals(
            "占位期恰好一枚可点的「撤销」（行内那枚）",
            1,
            composeRule.onAllNodesWithText("撤销").fetchSemanticsNodes().size,
        )
        composeRule.onNodeWithText("撤销").performClick()
        assertEquals("点行内「撤销」必须回调宿主（宿主据此摘暂存并恢复播放，不落地删除）", 1, undoClicks.get())
    }

    /**
     * 撤销 → 那一行**恢复原样**：矮条消失、行内控件重新可点、相邻行逐像素不动。
     *
     * 宿主在窗口内点「撤销」= `undoVideoDelete` 把该 id 从暂存里摘掉（数据侧从未改动），面板收到的
     * 就是 `pending = emptySet()`——本门直接推进这一态，量用户看到的恢复结果。
     *
     * 行不移位用**相邻行**（第 0、2 行）的 y 读数判：占位行自己的原行内容会上移 8dp
     * （`UndoRowLiftOffset`），只有「它与它下面的行都不动」才能证明槽位高度没变
     * （同 `UndoPlaceholderLayoutTest` 的像素判据）。
     */
    @Test
    fun undoRestoresTheRowInPlace() {
        showPanel(pending = setOf("video-1"))
        val aboveWhilePending = rowBounds(0)
        val belowWhilePending = rowBounds(2)
        assertEquals(
            "前置：必须已进入占位",
            1,
            composeRule.onAllNodesWithText("已删除视频").fetchSemanticsNodes().size,
        )

        // 宿主摘掉暂存（undoVideoDelete）→ 面板收到空集
        pendingState = emptySet()
        composeRule.waitForIdle()
        // 回放动画（FastSpatial 弹簧，240ms 量级）必须跑完：矮条要在 shift 归零后才从树里移除
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()

        assertEquals(
            "撤销后矮条必须消失（原行回位）",
            0,
            composeRule.onAllNodesWithText("已删除视频").fetchSemanticsNodes().size,
        )
        assertEquals("撤销后行数仍是三行", 3, countWithDescription("长按拖动排序"))
        for (description in listOf("隐藏", "删除", "重命名")) {
            assertEquals("撤销后不得再有被禁用的「$description」", 0, disabledCount(description))
        }
        assertEquals("撤销后上方相邻行的位置必须逐像素不动", aboveWhilePending, rowBounds(0))
        assertEquals("撤销后下方相邻行的位置必须逐像素不动", belowWhilePending, rowBounds(2))
        assertTrue(
            "撤销入口只随占位出现，行恢复后不得残留",
            composeRule.onAllNodesWithText("撤销").fetchSemanticsNodes().isEmpty(),
        )
        // 对照组：这一行真的活了（不是「取不到节点所以 0 个被禁用」）
        composeRule.onAllNodesWithContentDescription("删除")[1].performClick()
        assertEquals("撤销后该行的垃圾桶必须真的能点（回调宿主）", 1, deleteClicks.get())
    }

    /** 相邻对照：无人处于占位时，同样的手势必须能换位（证明装置能把手势送进容器）。 */
    @Test
    fun dragWorksWhenNoRowIsPending() {
        showPanel(pending = emptySet())
        longPressDragRow(0)
        val first = moveCalls.firstOrNull()
        assertTrue(
            "对照组：无占位行时，长按拖动第 0 行必须产生换位回调（否则本文件的拖动判据全都在空转）。" +
                "实测 $moveCalls",
            first != null && first.first == 0 && first.second != 0,
        )
    }

    @Test
    fun pendingRowCannotStartDragWhileOtherRowsCan() {
        showPanel(pending = setOf("video-1"))
        longPressDragRow(1)
        assertEquals(
            "占位行不得起拖：它的数据正等着提交，拖动改的是同一份 displayOrder。实测换位回调 $moveCalls",
            emptyList<Pair<Int, Int>>(),
            moveCalls.toList(),
        )
        longPressDragRow(0)
        val first = moveCalls.firstOrNull()
        assertTrue(
            "对照组：同一次注入里拖非占位行必须能换位——否则上一条的「拖不动」是装置坏了，不是分支判对了。" +
                "实测换位回调 $moveCalls",
            first != null && first.first == 0 && first.second != 0,
        )
    }
}
