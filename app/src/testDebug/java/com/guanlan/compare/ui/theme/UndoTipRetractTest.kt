package com.guanlan.compare.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.guanlan.compare.feature.compare.PanelFeedbackSlot
import com.guanlan.compare.feature.compare.UndoPlaceholderSlot
import com.guanlan.compare.feature.compare.UndoRowLiftOffset
import com.guanlan.compare.feature.compare.undoPlaceholderProgress
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 撤销类提示**退场行为**门：退场期间宿主还在、退场跑完必须拆干净、退场期一律不可点。
 *
 * 为什么不能只靠源码门（`UndoTipMotionWiringTest`）：源码扫描只证明「参数传了」，
 * 证不了「数据置空后那一帧宿主真的还活着」——改前的写法（数据为空即 `return`）编译完全合法。
 *
 * 判据都带能从旧实现里变红的中间态（反向实验记录的三个坑）：
 *  ① 冻结时钟（`autoAdvance = false`）在**退场途中**采样：节点必须还在；
 *     改前的实现当帧就没了，这里必红。
 *  ② 退场跑完必须查不到节点（只留窗口不拆 = 残影/吞触摸）。
 *  ③ 退场期动作按钮必须禁用且点了不回调：面板反馈行的撤销暂存在反馈行消失的同一次已作废，
 *     还能点的话会凭空冒出一条「已恢复」（`MainActivity.undoPanelAction`）。
 *  ④ 减动效（`ANIMATOR_DURATION_SCALE = 0`）必须**当帧**拆掉：残留说明没接减动效分支，
 *     Compose 的动画不会自己跟随系统动画缩放。
 *
 * ⚠ 采样前必须先 `waitForIdle()` 让入场跑完再冻结时钟：入场未完成时冻结，
 * `advanceTimeBy` 推的是入场、采样点会落在错误的相位上（同类坑见 `ControlPanelLayoutTest`）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class UndoTipRetractTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var snackbarState: SnackbarHostState
    private val results = mutableListOf<SnackbarResult>()

    /** 装一个顶层 Snackbar 宿主并挂一条带「撤销」的提示（时长取 Short，与生产调用一致）。 */
    private fun showUndoSnackbar() {
        composeRule.setContent {
            VideoCompareTheme {
                snackbarState = remember { SnackbarHostState() }
                TopLevelSnackbarHost(snackbarState)
                LaunchedEffect(Unit) {
                    results += snackbarState.showSnackbar(
                        "已删除标记 1",
                        actionLabel = "撤销",
                        duration = SnackbarDuration.Short,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("已删除标记 1").assertExists()
    }

    /** 断言节点已不存在并带上判据说明（`assertDoesNotExist` 没有 message 参数）。 */
    private fun assertGone(text: String, why: String) {
        assertEquals(why, 0, composeRule.onAllNodesWithText(text).fetchSemanticsNodes().size)
    }

    /**
     * 冻结时钟下强制同步一次组合。
     *
     * ⚠ 实测（探针 4）：`autoAdvance = false` 时，**只有语义树查询**才会让待生效的重组落地
     * ——单靠 `advanceTimeBy` 推进多少毫秒都不会重组。项目在 `ControlPanelLayoutTest` 记过同一坑
     * （「`fetchSemanticsNode` 会强制同步一次组合」）。
     */
    private fun syncComposition() {
        composeRule.onAllNodesWithText("同步用哨兵文案").fetchSemanticsNodes()
    }

    /** 退场期「撤销」是否已禁用（直接读语义属性：`assertIsNotEnabled` 在退场帧会读到旧树）。 */
    private fun undoDisabled(): Boolean {
        val nodes = composeRule.onAllNodesWithText("撤销").fetchSemanticsNodes()
        assertEquals("装置前提：退场帧里「撤销」必须还在，否则测不到禁用态", 1, nodes.size)
        return nodes.single().config.getOrNull(SemanticsProperties.Disabled) != null
    }

    @Test
    fun snackbarHostStaysThroughRetractThenTearsDown() {
        showUndoSnackbar()
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithText("撤销").performClick()
        composeRule.mainClock.advanceTimeBy(48)
        composeRule.onNodeWithText("已删除标记 1").assertExists(
            "退场途中提示必须还在：数据置空当帧就拆窗口的话，M3 出场的淡出+缩放永远不播，" +
                "观感是「柔和出现、硬切消失」",
        )
        composeRule.mainClock.advanceTimeBy(1_500)
        assertGone(
            "已删除标记 1",
            "退场跑完必须拆干净：只留窗口不拆会变成吞触摸的死区（真机踩过：提示在屏时工具条点不动）",
        )
        assertEquals(
            "退场帧是过期数据，其 continuation 已完成 → 退场期再点不该产生第二次结果",
            listOf(SnackbarResult.ActionPerformed),
            results,
        )
    }

    @Test
    fun undoSnackbarDismissesItselfWithoutInteraction() {
        showUndoSnackbar()
        composeRule.mainClock.autoAdvance = false
        // 谁都不点、只推时间：Short（≈4s）必须自己走掉。
        // ⚠ 判据不能写成「3.4 秒时仍在」——`waitForIdle` 会吃掉一部分倒计时（实测同一条门
        //   在两次运行里一次绿一次红）。只留「无人操作时会在有界时长内消失」：
        //   Indefinite（没显式传 Short）会一直留着 → 必红。
        composeRule.mainClock.advanceTimeBy(6_000)
        assertGone(
            "已删除标记 1",
            "带「撤销」的提示必须在无人操作时自己消失：M3 在 actionLabel 非空时默认走 Indefinite，" +
                "不显式传 Short 就等于永不自动消失",
        )
        assertEquals(
            "超时消失的结果必须是 Dismissed（不能被当成点了撤销）",
            listOf(SnackbarResult.Dismissed),
            results,
        )
    }

    @Test
    fun panelFeedbackRowIsInertWhileRetracting() {
        val message = mutableStateOf<String?>("已删除循环 1")
        val undoCount = AtomicInteger()
        composeRule.setContent {
            VideoCompareTheme {
                val state = rememberUndoTipVisible(message.value != null)
                Box(Modifier.fillMaxSize()) {
                    if (state.needsUndoTipHost()) {
                        PanelFeedbackSlot(
                            state = state,
                            message = message.value,
                            actionLabel = "撤销",
                            interactable = message.value != null,
                            // 与生产同链路：点一次撤销就把反馈收掉（暂存同时作废）
                            onAction = {
                                undoCount.incrementAndGet()
                                message.value = null
                            },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        // 点击前先采一次样：让点击前的语义树是同步过的（否则退场帧读到的会是点击前的旧树）
        composeRule.onNodeWithText("撤销").assertExists()
        composeRule.onNodeWithText("撤销").performClick()
        assertEquals("装置前提：可点态下点一次必须回调一次", 1, undoCount.get())
        // 冻结时钟下要「推进一帧 + 同步一次组合」交替：同步只把变更落地（退场注册），
        // 内容按 interactable=false 重组发生在下一帧（实测单次同步读到的仍是旧树）。
        composeRule.mainClock.advanceTimeBy(24)
        syncComposition()
        composeRule.mainClock.advanceTimeBy(24)
        syncComposition()
        composeRule.onNodeWithText("已删除循环 1").assertExists(
            "退场途中反馈行必须还在：改前是 if/let 硬切，这一帧就已经查不到节点",
        )
        assertTrue("退场期动作按钮必须是禁用态（不可点 + 语义正确）", undoDisabled())
        composeRule.onNodeWithText("撤销").performClick()
        assertEquals(
            "退场期不可点：撤销暂存已在反馈行消失的同一次作废，再点会凭空冒出一条「已恢复」",
            1,
            undoCount.get(),
        )
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.mainClock.autoAdvance = true
        assertGone("已删除循环 1", "折叠跑完必须离开组合，不留空行")
    }

    @Test
    fun reducedMotionTearsDownWithoutRetractFrame() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
        val message = mutableStateOf<String?>("已删除循环 1")
        var reducedMotion: Boolean? = null
        composeRule.setContent {
            VideoCompareTheme {
                reducedMotion = rememberReducedMotion()
                val state = rememberUndoTipVisible(message.value != null)
                Box(Modifier.fillMaxSize()) {
                    if (state.needsUndoTipHost()) {
                        PanelFeedbackSlot(
                            state = state,
                            message = message.value,
                            actionLabel = "撤销",
                            interactable = message.value != null,
                            onAction = { message.value = null },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(
            "装置前提：ANIMATOR_DURATION_SCALE=0 必须被 rememberReducedMotion 读到（否则本门测的不是减动效）",
            true,
            reducedMotion,
        )
        composeRule.onNodeWithText("已删除循环 1").assertExists()
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithText("撤销").assertExists()
        composeRule.onNodeWithText("撤销").performClick()
        // 减动效走 snap()：给 5 帧预算（≈80ms）应当拆掉——走 120ms 折叠的实现在这里必红；
        // 用 ExitTransition.None 的实现更会连宿主都拆不掉（过渡不结束 → needsUndoTipHost 恒 true）。
        val gone = (0 until 5).any {
            composeRule.mainClock.advanceTimeByFrame()
            syncComposition()
            composeRule.onAllNodesWithText("已删除循环 1").fetchSemanticsNodes().isEmpty()
        }
        assertTrue(
            "减动效下退场必须在 5 帧内拆掉（snap()）：Compose 动画不会自动跟随系统动画缩放，" +
                "残留说明没接减动效分支，或用了零动画的 None（那样过渡永不结束、宿主永远拆不掉）",
            gone,
        )
    }

    /**
     * 行内占位条：占位期**只有「撤销」可点**，行内其它动作全部禁用且点了不回调，
     * 「撤销」的命中还要 ≥44dp。
     */
    @Test
    fun placeholderRowOnlyExposesUndoAsClickable() {
        val rowClicks = AtomicInteger()
        val undoClicks = AtomicInteger()
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    UndoPlaceholderSlot(
                        deleted = true,
                        placeholderText = "已删除标记",
                        onUndo = { undoClicks.incrementAndGet() },
                        reducedMotion = false,
                    ) { interactable ->
                        Box(Modifier.fillMaxWidth().height(48.dp)) {
                            TextButton(
                                onClick = { rowClicks.incrementAndGet() },
                                enabled = interactable,
                            ) { Text("行内动作") }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val rowNode = composeRule.onNodeWithText("行内动作").fetchSemanticsNode()
        assertTrue(
            "占位期行内动作必须是禁用态（enabled = false → 语义 Disabled）：还能点就会改到正在" +
                "等待提交的数据，而用户以为自己只是删了它",
            rowNode.config.getOrNull(SemanticsProperties.Disabled) != null,
        )
        composeRule.onNodeWithText("行内动作").performClick()
        assertEquals("占位期行内动作点了不得回调", 0, rowClicks.get())

        assertEquals(
            "装置前提：矮条里必须正好一枚可点的「撤销」",
            1,
            composeRule.onAllNodesWithText("撤销").fetchSemanticsNodes().size,
        )
        val undoBounds = composeRule.onNodeWithText("撤销").getUnclippedBoundsInRoot()
        assertTrue(
            "「撤销」的命中必须 ≥44dp（M3 TextButton 默认 48dp 触控下限，不允许再被压到 32dp 条体内）：" +
                "实测 $undoBounds",
            undoBounds.bottom - undoBounds.top >= 44.dp,
        )
        composeRule.onNodeWithText("撤销").performClick()
        assertEquals("占位期只有「撤销」可点", 1, undoClicks.get())
    }

    /**
     * **未激活的矮条不得参与命中**：没进入占位时，矮条既不该留可点节点，也不该挡住原行的点击。
     *
     * 这是 HTML 版踩过的坑（`opacity: 0` 的元素仍参与命中测试）；Compose 里 `clickable(enabled = false)`
     * 同样仍在命中路径上，所以判据含两段：①未激活时树里不得有「撤销」节点；②原行自己的点击照常生效。
     * 反向实验：把 `if (barVisible)` 去掉、或把 `if (enabled)` 分流删成永远 TextButton，本条必红。
     */
    @Test
    fun inactivePlaceholderDoesNotStealRowHits() {
        val deleted = mutableStateOf(false)
        val rowClicks = AtomicInteger()
        val undoClicks = AtomicInteger()
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    UndoPlaceholderSlot(
                        deleted = deleted.value,
                        placeholderText = "已删除标记",
                        onUndo = { undoClicks.incrementAndGet() },
                        reducedMotion = false,
                    ) { interactable ->
                        Box(Modifier.fillMaxWidth().height(48.dp)) {
                            TextButton(
                                onClick = { rowClicks.incrementAndGet() },
                                enabled = interactable,
                            ) { Text("行内动作") }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        assertEquals(
            "未激活的矮条不得留在树里（哪怕 alpha=0）：透明矮条仍是命中路径上的节点，" +
                "会挡掉原行 ✕/✎ 的点击",
            0,
            composeRule.onAllNodesWithText("撤销").fetchSemanticsNodes().size,
        )
        composeRule.onNodeWithText("行内动作").performClick()
        assertEquals("未激活时原行动作必须照常可点", 1, rowClicks.get())
        assertEquals("未激活时不得回调「撤销」", 0, undoClicks.get())
    }

    /** 减动效下进度线不显示（3.5 秒窗口仍在，静默）：纯函数判据。 */
    @Test
    fun countdownTrackIsHiddenUnderReducedMotion() {
        assertTrue(
            "占位中：进度线目标必须是 1f（线性走满 3.5 秒）",
            undoPlaceholderProgress(deleted = true, reducedMotion = false) == 1f,
        )
        assertNull(
            "减动效：不显示进度线（窗口仍在、静默取消，不显示任何读数）",
            undoPlaceholderProgress(deleted = true, reducedMotion = true),
        )
        assertNull(
            "未占位：没有进度线",
            undoPlaceholderProgress(deleted = false, reducedMotion = false),
        )
    }

    /**
     * 减动效时占位条**当帧到位**：两帧预算内原行必须已经平移满 8dp（走 `snap()`）。
     *
     * 对照组见 [animatedPlaceholderHasNotLandedInTwoFrames]：同一装置、同一预算下走弹簧的实现
     * 远到不了位——两门一起才说明本门量的是「减动效分支」而不是「装置本来就到不了位」。
     */
    @Test
    fun reducedMotionPlaceholderLandsOnFirstFrame() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
        val deleted = mutableStateOf(false)
        var contentTop = 0f
        var density: Density = Density(1f)
        var reducedMotion: Boolean? = null
        composeRule.setContent {
            VideoCompareTheme {
                density = LocalDensity.current
                reducedMotion = rememberReducedMotion()
                Box(Modifier.fillMaxSize()) {
                    UndoPlaceholderSlot(
                        deleted = deleted.value,
                        placeholderText = "已删除标记",
                        onUndo = {},
                    ) { _ ->
                        Box(
                            Modifier.fillMaxWidth().height(48.dp)
                                .onGloballyPositioned { contentTop = it.positionInRoot().y },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(
            "装置前提：ANIMATOR_DURATION_SCALE=0 必须被 rememberReducedMotion 读到（默认入参即减动效）",
            true,
            reducedMotion,
        )
        val base = contentTop
        val liftPx = with(density) { UndoRowLiftOffset.roundToPx() }.toFloat()
        assertTrue("装置前提：原行上移幅度不能为 0", liftPx != 0f)

        composeRule.mainClock.autoAdvance = false
        deleted.value = true
        repeat(5) {
            composeRule.mainClock.advanceTimeByFrame()
            syncComposition()
        }
        assertTrue(
            "减动效下必须在 5 帧预算内到位（snap()）：位移走弹簧的实现同一预算内只走一点点，这里必红。" +
                "期望 ${base + liftPx}，实测 $contentTop",
            kotlin.math.abs(contentTop - (base + liftPx)) <= 1f,
        )
    }

    /** 上一条的对照组：正常动效下同样两帧预算内**不该**到位（证明装置能区分两态）。 */
    @Test
    fun animatedPlaceholderHasNotLandedInTwoFrames() {
        val deleted = mutableStateOf(false)
        var contentTop = 0f
        var density: Density = Density(1f)
        var reducedMotion: Boolean? = null
        composeRule.setContent {
            VideoCompareTheme {
                density = LocalDensity.current
                reducedMotion = rememberReducedMotion()
                Box(Modifier.fillMaxSize()) {
                    UndoPlaceholderSlot(
                        deleted = deleted.value,
                        placeholderText = "已删除标记",
                        onUndo = {},
                    ) { _ ->
                        Box(
                            Modifier.fillMaxWidth().height(48.dp)
                                .onGloballyPositioned { contentTop = it.positionInRoot().y },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals("对照组前提：本组必须处于正常动效（否则与减动效组无法区分）", false, reducedMotion)
        val base = contentTop
        val liftPx = with(density) { UndoRowLiftOffset.roundToPx() }.toFloat()

        composeRule.mainClock.autoAdvance = false
        deleted.value = true
        repeat(5) {
            composeRule.mainClock.advanceTimeByFrame()
            syncComposition()
        }
        assertTrue(
            "对照组：走 FastSpatial 弹簧时 5 帧预算内不允许已经到位（实测位移 ${contentTop - base}px，" +
                "满幅 $liftPx px）——否则减动效组那门量不出分支差异",
            contentTop > base + liftPx + 1f,
        )
    }
}
