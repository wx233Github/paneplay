package com.guanlan.compare.feature.compare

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
        assertTrue("竖屏 AUTO 应上下排列", resolvePairStacked(PairOrientation.AUTO, portrait = true))
        assertFalse("横屏 AUTO 应左右排列", resolvePairStacked(PairOrientation.AUTO, portrait = false))
    }

    @Test
    fun explicitChoiceBeatsScreenShape() {
        assertTrue("显式上下在横屏也应上下", resolvePairStacked(PairOrientation.STACKED, portrait = false))
        assertFalse("显式左右在竖屏也应左右", resolvePairStacked(PairOrientation.SIDE_BY_SIDE, portrait = true))
    }

    @Test
    fun pairRowFactorMatchesArrangement() {
        assertEquals(2f, pairRowFactor(InspectionMode.SPLIT, stacked = true), 0f)
        assertEquals(0.5f, pairRowFactor(InspectionMode.SPLIT, stacked = false), 0f)
        // 非并排是单帧，倍数恒为 1（否则闪烁/叠加会被按两行留高，画面下方空一条）
        assertEquals(1f, pairRowFactor(InspectionMode.BLINK, stacked = true), 0f)
        assertEquals(1f, pairRowFactor(InspectionMode.OVERLAY, stacked = false), 0f)
    }

    @Test
    fun unknownStoredNameFallsBackToAuto() {
        assertEquals(PairOrientation.AUTO, PairOrientation.fromName(null))
        // 已移除的旧模式名等未知值都必须回落 AUTO，不能凭空造一个新方向
        assertEquals(PairOrientation.AUTO, PairOrientation.fromName("WIPE"))
        assertEquals(PairOrientation.STACKED, PairOrientation.fromName("STACKED"))
    }
}
