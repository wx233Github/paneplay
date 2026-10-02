package com.guanlan.compare.feature.compare

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 排列方向门：AUTO 跟随屏幕形状、显式选择优先，帧盒高度倍数与排列一致。
 *
 * 双向验证：AUTO 必须在竖屏与横屏两个方向都断言——只测一侧时「AUTO 恒返回 true」也变绿。
 */
class PairOrientationTest {
    @Test
    fun autoFollowsScreenShape() {
        // 同画幅（两帧都 16:9）：方向跟屏幕形状走
        val landscape = 16f / 9f
        assertTrue(
            "竖屏 AUTO 应上下排列",
            resolvePairStacked(PairOrientation.AUTO, portrait = true, landscape, landscape),
        )
        assertFalse(
            "横屏 AUTO 应左右排列",
            resolvePairStacked(PairOrientation.AUTO, portrait = false, landscape, landscape),
        )
        // 帧未就绪（画幅未知）也按屏幕形状：没有可靠信息时不得凭空空转方向
        assertTrue("帧未就绪时竖屏仍上下", resolvePairStacked(PairOrientation.AUTO, portrait = true, null, null))
    }

    /**
     * 门：**画幅混搭**（一帧横幅、一帧竖幅）时 AUTO 必须左右排列——用户 2026-10-02 拍板
     * 「9:16 和 16:9 对比时默认左右排列」。上下堆这种组合时两行高度差 3 倍，必然一大一小。
     *
     * 双向：混搭两个方向都断言（16:9 参考配 9:16 目标、反过来），并配同画幅的对照——
     * 只测混搭时「AUTO 恒返回 false」也会绿。
     */
    @Test
    fun autoUsesSideBySideWhenAspectsAreMixed() {
        val landscape = 16f / 9f
        val portraitAspect = 9f / 16f
        assertFalse(
            "竖屏 + 参考横幅/目标竖幅：应左右",
            resolvePairStacked(PairOrientation.AUTO, portrait = true, landscape, portraitAspect),
        )
        assertFalse(
            "反向混搭同样应左右",
            resolvePairStacked(PairOrientation.AUTO, portrait = true, portraitAspect, landscape),
        )
        assertFalse("横屏混搭也应左右", resolvePairStacked(PairOrientation.AUTO, portrait = false, landscape, portraitAspect))
        // 对照：同为竖幅时仍按屏幕形状（两路竖屏素材在竖屏上是上下，各占满内容宽）
        assertTrue(
            "同为竖幅时竖屏仍应上下（混搭判据不得把同画幅也吃掉）",
            resolvePairStacked(PairOrientation.AUTO, portrait = true, portraitAspect, portraitAspect),
        )
        assertTrue("isMixedAspect：同画幅不算混搭", !isMixedAspect(landscape, landscape))
        assertTrue("isMixedAspect：非法画幅不算混搭", !isMixedAspect(0f, landscape) && !isMixedAspect(null, landscape))
    }

    @Test
    fun explicitChoiceBeatsScreenShape() {
        val landscape = 16f / 9f
        val portraitAspect = 9f / 16f
        assertTrue(
            "显式上下在横屏也应上下",
            resolvePairStacked(PairOrientation.STACKED, portrait = false, landscape, portraitAspect),
        )
        assertTrue(
            "显式上下在混搭画幅下也必须照做（用户显式选择优先于混搭默认）",
            resolvePairStacked(PairOrientation.STACKED, portrait = true, landscape, portraitAspect),
        )
        assertFalse(
            "显式左右在竖屏也应左右",
            resolvePairStacked(PairOrientation.SIDE_BY_SIDE, portrait = true, landscape, landscape),
        )
    }

    /**
     * 对比层高度门：高度必须按各帧**内容**画幅算，而不是共同画布。
     *
     * 双向：同比例（无留边）与留边两种形态都断言，并配上「非并排按共同画布算」的对照——
     * 只测同比例时「恒按共同画布算」也会绿。
     */
    @Test
    fun pairHeightFollowsContentAspects() {
        val width = 320.dp
        val canvas = 9f / 16f

        // 两帧同比例（无留边）：上下 = 两行 + 间隙；左右 = 较高的一列（两列同高）
        assertEquals(
            width / canvas + PairStackGap + width / canvas,
            pairLayerHeight(width, InspectionMode.SPLIT, stacked = true, canvas, canvas, canvas),
        )
        assertEquals(
            width / (2f * canvas),
            pairLayerHeight(width, InspectionMode.SPLIT, stacked = false, canvas, canvas, canvas),
        )

        // 参考帧 16:9 被留边进 9:16 共同画布：并排高度必须按内容画幅 16:9 算——
        // 按共同画布算会多出一整条黑边的高度（2026-10-02 用户报障的浪费）
        val reference = 16f / 9f
        val stacked = pairLayerHeight(width, InspectionMode.SPLIT, stacked = true, reference, canvas, canvas)
        assertEquals(width / reference + PairStackGap + width / canvas, stacked)
        assertTrue(
            "按共同画布算会凭空多出黑边的高度（实际 $stacked，黑边形态 ${width / canvas * 2f + PairStackGap}）",
            stacked < width / canvas * 2f + PairStackGap,
        )

        // 非并排（闪烁/叠加/差异图/热力图）：两帧叠在同一张共同画布上，按画布算，不看内容画幅
        assertEquals(
            width / canvas,
            pairLayerHeight(width, InspectionMode.BLINK, stacked = true, reference, canvas, canvas),
        )
        assertEquals(
            width / canvas,
            pairLayerHeight(width, InspectionMode.OVERLAY, stacked = false, reference, canvas, canvas),
        )
    }

    /**
     * 夹住时的缩放门（上下与左右排列共用）：装得下恒 1f；装不下按「可用 ÷ 需要」等比缩小。
     * 双向：装得下与装不下各断言，另锁住「可用高度为 0 时不得算出 0 或负缩放」（画面会凭空消失）。
     */
    @Test
    fun clampedStackedPairShrinksByAvailableOverNeeded() {
        assertEquals("装得下不缩放", 1f, pairLayerFitScale(neededHeight = 500.dp, availableHeight = 800.dp), 0.0001f)
        assertEquals("正好装下也不缩放", 1f, pairLayerFitScale(neededHeight = 800.dp, availableHeight = 800.dp), 0.0001f)
        assertEquals("装不下按需要等比缩小", 0.5f, pairLayerFitScale(neededHeight = 800.dp, availableHeight = 400.dp), 0.0001f)
        assertEquals(
            "可用高度为 0（无信息）时不得算出 0 或负缩放",
            1f,
            pairLayerFitScale(neededHeight = 800.dp, availableHeight = 0.dp),
            0.0001f,
        )
    }

    @Test
    fun unknownStoredNameFallsBackToAuto() {
        assertEquals(PairOrientation.AUTO, PairOrientation.fromName(null))
        // 已移除的旧模式名等未知值都必须回落 AUTO，不能凭空造一个新方向
        assertEquals(PairOrientation.AUTO, PairOrientation.fromName("WIPE"))
        assertEquals(PairOrientation.STACKED, PairOrientation.fromName("STACKED"))
    }
}
