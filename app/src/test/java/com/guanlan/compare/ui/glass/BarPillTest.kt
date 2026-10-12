package com.guanlan.compare.ui.glass

import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createComposeRule
import com.guanlan.compare.ui.theme.settleBarPill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 底栏**共享药丸**的两条机器判据。
 *
 * 为什么必须有：用户报「药丸是闪过去的、没有动画」——那是**观感**问题，源码扫描判不出来。
 * 拆成两件能判的事：①几何（含"中段落在两项之间"，吸边就红）；②落位是否逐帧（`snapTo` 会立刻到终点，判得出来）。
 */
@RunWith(RobolectricTestRunner::class)
class BarPillTest {

    @get:Rule
    val composeRule = createComposeRule()

    /** 几何：整宽 400、内容左右各 8dp → 内容区 384、4 项每项 96。 */
    @Test
    fun pillGeometryAccountsForContentPadding() {
        val w = 400f
        val pad = 8f
        val quarter = 1f / 4f
        assertEquals(
            "第 0 项中心应正好贴内容区左沿（没扣 contentPadding 就会差 8dp）",
            8f,
            barPillLeftPx(w, pad, pad, 0.125f, quarter),
            0.01f,
        )
        assertEquals(
            "第 1 项中心应前进一项宽",
            104f,
            barPillLeftPx(w, pad, pad, 0.375f, quarter),
            0.01f,
        )
        val mid = barPillLeftPx(w, pad, pad, 0.25f, quarter)
        assertTrue(
            "两项之间的中段必须真的落在中间（吸到某一端就是「闪」的几何版，实测 $mid）",
            mid > 8f && mid < 104f,
        )
        assertEquals(
            "最后一项中心不能被夹到别处",
            296f,
            barPillLeftPx(w, pad, pad, 0.875f, quarter),
            0.01f,
        )
    }

    /** 落位：受控时钟下取中段，必须落在两端之间（`snapTo` 会立刻到终点）。 */
    @Test
    fun barPillAnimatesInsteadOfSnapping() {
        composeRule.mainClock.autoAdvance = false
        lateinit var pill: Animatable<Float, AnimationVector1D>
        composeRule.setContent {
            val p = remember { Animatable(0f) }
            pill = p
            LaunchedEffect(Unit) { settleBarPill(p, 3f, reducedMotion = false) }
        }
        composeRule.mainClock.advanceTimeBy(80L)
        val mid = pill.value
        assertTrue(
            "药丸必须**逐帧移动**：80ms 时应落在 0 与 3 之间（实测 $mid；瞬移会正好是 3）",
            mid > 0.01f && mid < 2.99f,
        )
        composeRule.mainClock.advanceTimeBy(3_000L)
        assertEquals("最终必须精确落位", 3f, pill.value, 0.01f)
    }

    /** 减动效时**必须**瞬移（项目纪律：减动效一律 snap）。 */
    @Test
    fun reducedMotionSnapsThePill() {
        composeRule.mainClock.autoAdvance = false
        lateinit var pill: Animatable<Float, AnimationVector1D>
        composeRule.setContent {
            val p = remember { Animatable(0f) }
            pill = p
            LaunchedEffect(Unit) { settleBarPill(p, 2f, reducedMotion = true) }
        }
        composeRule.mainClock.advanceTimeByFrame()
        assertEquals("减动效时必须直接到位", 2f, pill.value, 0.01f)
    }
}
