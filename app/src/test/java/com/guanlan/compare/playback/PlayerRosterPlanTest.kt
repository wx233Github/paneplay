package com.guanlan.compare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [PlayerRosterPlan] 的纯决策测试：覆盖新建/替换/挂载三段的组合，重点盯住
 * 「已释放槽复用后要重新挂媒体」和「已就绪槽不重复 prepare」两条易回归点。
 */
class PlayerRosterPlanTest {

    @Test
    fun growsByAppendingSlotsAndAttachesAllNewOnes() {
        val plan = PlayerRosterPlan.plan(
            currentSize = 2,
            targetSize = 4,
            releasedIndices = emptyList(),
            mediaItemCounts = listOf(1, 1),
        )
        assertEquals(2, plan.createCount)
        assertEquals(emptyList<Int>(), plan.replaceIndices)
        assertEquals(listOf(2, 3), plan.attachIndices)
    }

    @Test
    fun replacesReleasedSlotAndReattachesItEvenThoughOldCountWasNonZero() {
        // 下标 1 已释放：实例被 release() 后 mediaItemCount 仍是旧值 1，不能据它判「已就绪」。
        val plan = PlayerRosterPlan.plan(
            currentSize = 4,
            targetSize = 4,
            releasedIndices = listOf(1, 1, 5, -1),
            mediaItemCounts = listOf(1, 1, 1, 1),
        )
        assertEquals(0, plan.createCount)
        assertEquals(listOf(1), plan.replaceIndices)
        assertEquals(listOf(1), plan.attachIndices)
    }

    @Test
    fun doesNotReattachAlreadyPreparedSlots() {
        val plan = PlayerRosterPlan.plan(
            currentSize = 3,
            targetSize = 3,
            releasedIndices = emptyList(),
            mediaItemCounts = listOf(1, 1, 1),
        )
        assertEquals(0, plan.createCount)
        assertEquals(emptyList<Int>(), plan.replaceIndices)
        assertEquals(emptyList<Int>(), plan.attachIndices)
    }

    @Test
    fun outOfRangeReleasedIndicesAreIgnored() {
        val plan = PlayerRosterPlan.plan(
            currentSize = 2,
            targetSize = 2,
            releasedIndices = listOf(5),
            mediaItemCounts = listOf(1, 1),
        )
        assertEquals(emptyList<Int>(), plan.replaceIndices)
    }
}
