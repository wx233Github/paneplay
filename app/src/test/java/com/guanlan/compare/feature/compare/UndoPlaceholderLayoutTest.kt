package com.guanlan.compare.feature.compare

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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
 * 行内撤销占位条的**几何**门（真像素读数，不是源码扫描）。
 *
 * 规格硬约束（`docs/plans/2026-10-04-undo-inline-placeholder-a.md` §一）：
 *  ① 槽位高恒 48dp、条体 32dp 居中；**占位期间上下相邻行逐像素不动**（不许跳位）；
 *  ② 槽位高度不能随占位收缩——这正是「用户口径 b：行高一点都不变」的机器判据。
 *
 * 为什么必须量真像素：`heightIn(min = …)` 是写在实现里的意图，改坏了编译一样过；
 * 只有读 `positionInRoot()` 才能发现「下面那行被顶上去了 8px」。
 *
 * ⚠ 时钟纪律：删除后要等位移弹簧（FastSpatial，240ms 量级）跑完再采样，故 `autoAdvance = false`
 * 后手动推进 2 秒；且**推进时间不会让待生效的重组落地**，必须再查一次语义树强制同步
 * （同坑记录见 `UndoTipRetractTest.syncComposition`）。不这么做会读到「动画刚开始」的中间态。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class UndoPlaceholderLayoutTest {
    @get:Rule
    val composeRule = createComposeRule()

    /** 装置密度（在 setContent 里抓一次，用来把 dp 判据换算成像素读数）。 */
    private var deviceDensity: Density = Density(1f)

    /** `autoAdvance = false` 下强制同步一次组合/布局（哨兵文案查不到 = 没有副作用）。 */
    private fun syncComposition() {
        composeRule.onAllNodesWithText("同步用哨兵文案").fetchSemanticsNodes()
    }

    @Test
    fun neighborRowsStayPixelIdenticalWhilePlaceholderShows() {
        var deleted by mutableStateOf(false)
        val tops = mutableMapOf<String, Float>()
        val heights = mutableMapOf<String, Int>()

        composeRule.setContent {
            VideoCompareTheme {
                deviceDensity = LocalDensity.current
                Column(Modifier.fillMaxWidth()) {
                    Box(
                        Modifier.fillMaxWidth().height(48.dp)
                            .onGloballyPositioned {
                                tops["above"] = it.positionInRoot().y
                                heights["above"] = it.size.height
                            },
                    )
                    UndoPlaceholderSlot(
                        deleted = deleted,
                        placeholderText = "已删除循环",
                        onUndo = {},
                        reducedMotion = false,
                    ) { _ ->
                        // 内容按真实循环行的最小高度（40dp）：槽位自己的 48dp 下限必须赢，
                        // 且删除后内容仍然留在树里（只做位移/透明度）→ 槽位高不允许变。
                        Box(
                            Modifier.fillMaxWidth().height(40.dp)
                                .onGloballyPositioned {
                                    tops["slot"] = it.positionInRoot().y
                                    heights["slot"] = it.size.height
                                },
                        )
                    }
                    Box(
                        Modifier.fillMaxWidth().height(48.dp)
                            .onGloballyPositioned {
                                tops["below"] = it.positionInRoot().y
                                heights["below"] = it.size.height
                            },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val before = tops.toMap()
        assertEquals("装置前提：三处都要有位置读数，实测 $before", 3, before.size)

        composeRule.mainClock.autoAdvance = false
        deleted = true
        composeRule.mainClock.advanceTimeBy(32)
        syncComposition()
        composeRule.mainClock.advanceTimeBy(2_000)
        syncComposition()
        val after = tops.toMap()

        assertEquals(
            "占位期间上方相邻行的 top 必须逐像素不动（槽位高恒 48dp）：删除后高度若跟着条体收缩，" +
                "下面所有行会被整体顶上 8~16px——这就是「跳位」",
            before["above"],
            after["above"],
        )
        assertEquals(
            "占位期间下方相邻行的 top 必须逐像素不动（槽位高恒 48dp），实测 before=$before after=$after",
            before["below"],
            after["below"],
        )
        // ⚠ 符号：UndoRowLiftOffset 本身是负值（向上），位移量要**加上**它
        val expectedSlotTop = before["slot"]!! + with(deviceDensity) { UndoRowLiftOffset.roundToPx() }
        assertTrue(
            "槽位内的内容在占位期间也只能做 -8dp 的位移（不得被祖先高度变化推动）：" +
                "期望 $expectedSlotTop，实测 ${after["slot"]}；before=$before after=$after 高度=$heights",
            kotlin.math.abs(after["slot"]!! - expectedSlotTop) <= 1f,
        )
    }

    @Test
    fun placeholderBarIs32dpInsideASlotOf48dp() {
        var density: Density = Density(1f)
        var slotPx = 0
        var barPx = 0
        composeRule.setContent {
            VideoCompareTheme {
                density = LocalDensity.current
                Column(Modifier.fillMaxWidth()) {
                    Box(
                        Modifier.fillMaxWidth()
                            .onGloballyPositioned { slotPx = it.size.height },
                    ) {
                        UndoPlaceholderSlot(
                            deleted = true,
                            placeholderText = "已删除循环",
                            onUndo = {},
                            reducedMotion = false,
                        ) { _ ->
                            // 内容刻意矮于几何下限（24dp）：这样槽位读数只能由挂载高度决定
                            Box(Modifier.fillMaxWidth().height(24.dp))
                        }
                    }
                    Box(
                        Modifier.fillMaxWidth()
                            .onGloballyPositioned { barPx = it.size.height },
                    ) {
                        UndoPlaceholderBar(progress = null, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        composeRule.waitForIdle()

        assertEquals("几何表：条体高 32dp", 32.dp, UndoPlaceholderBarHeight)
        assertEquals("几何表：槽位高 48dp", 48.dp, UndoPlaceholderSlotHeight)
        assertEquals(
            "槽位高读数必须 = 48dp（占位中也不许收缩，且内容 24dp 撑不起来时下限必须兜住）",
            with(density) { UndoPlaceholderSlotHeight.roundToPx() },
            slotPx,
        )
        assertEquals(
            "条体高读数必须 = 32dp（矮条本体，居中于槽位）",
            with(density) { UndoPlaceholderBarHeight.roundToPx() },
            barPx,
        )
    }

    @Test
    fun geometryConstantsAreNotCopyPastedElsewhere() {
        val src = java.io.File(
            "src/main/java/com/guanlan/compare/feature/compare/UndoPlaceholderBar.kt",
        ).readText()
        assertTrue(
            "槽位 48dp 与条体 32dp 只能来自同名常量（本门与几何门共用一份）：散落 raw 值后，" +
                "改一处不会影响另一处，占位期就又会跳位",
            src.contains("internal val UndoPlaceholderSlotHeight = 48.dp") &&
                src.contains("internal val UndoPlaceholderBarHeight = 32.dp"),
        )
    }
}
