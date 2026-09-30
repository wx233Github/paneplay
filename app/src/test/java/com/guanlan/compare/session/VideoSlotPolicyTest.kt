package com.guanlan.compare.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 门：**视频列表的删除 / 隐藏 / 增补必须只动槽位，不压缩数组**。
 *
 * 为什么这是本项目最贵的一条约束：身份键 `"video-N"` 由 `selectedUris` 下标派生，
 * 全仓约 27 处反解回下标、约 90 处引用 `selectedUris`。一旦压缩数组，后面所有下标前移，
 * 9 类按位置存的状态（角色/参考路/分析目标/偏移/标记/循环目标/音量/静音/速度/位置/独立态）
 * 都要同步置换，漏一处即静默错位（表现为「调第 3 路音量实际调到第 4 路」且不报错）。
 *
 * 反向实验（已验证会变红）：
 *  - 把 [VideoSlotPolicy.visibleIdentities] 改成「removeAt 后压缩」语义
 *    （即过滤后重新编号 0..N-1）→ [deletingMiddleSlotKeepsLaterIdentities] 必红；
 *  - 把 [VideoSlotPolicy.canDelete] 的下限判定去掉 → [cannotDeleteBelowMinActive] 必红。
 */
class VideoSlotPolicyTest {

    // ---------------------------------------------------------------- ① 槽位语义（身份不错位）

    @Test
    fun deletingMiddleSlotKeepsLaterIdentities() {
        // 4 路删掉中间那路（身份 1）：剩下的身份必须仍是 0、2、3，**不得被压缩成 0、1、2**
        val visible = VideoSlotPolicy.visibleIdentities(removed = setOf(1), hidden = emptySet(), count = 4)
        assertEquals(
            "删除中间槽后，剩余路的身份键不得前移（压缩数组会让设置整体错位）",
            listOf(0, 2, 3),
            visible,
        )
    }

    @Test
    fun hidingAnySlotKeepsVisibleIdentitiesOrder() {
        val visible = VideoSlotPolicy.visibleIdentities(removed = emptySet(), hidden = setOf(2), count = 4)
        assertEquals("隐藏第 3 路后画面应为 0、1、3（保持槽位升序）", listOf(0, 1, 3), visible)
    }

    @Test
    fun hiddenSlotStillOccupiesListRow() {
        // 隐藏不改变列表行数（仍占一行）；删除才减一行
        val withHidden = VideoSlotPolicy.listedIdentities(removed = emptySet(), count = 4)
        val withRemoved = VideoSlotPolicy.listedIdentities(removed = setOf(1), count = 4)
        assertEquals("隐藏不减少列表行", listOf(0, 1, 2, 3), withHidden)
        assertEquals("删除减少一行", listOf(0, 2, 3), withRemoved)
    }

    @Test
    fun activeCountCountsOnlyVisibleSlots() {
        assertEquals(4, VideoSlotPolicy.activeCount(emptySet(), emptySet(), 4))
        assertEquals(3, VideoSlotPolicy.activeCount(emptySet(), setOf(0), 4))
        assertEquals(3, VideoSlotPolicy.activeCount(setOf(3), emptySet(), 4))
        assertEquals(2, VideoSlotPolicy.activeCount(setOf(1), setOf(3), 4))
    }

    // ---------------------------------------------------------------- ② 编号连续（跟显示位置）

    @Test
    fun numberingStaysContinuousAfterHideAndDelete() {
        // 编号 = 画面路在 visibleIdentities 里的下标 + 1（装配方据此写 displayNumber）
        val visible = VideoSlotPolicy.visibleIdentities(removed = setOf(1), hidden = setOf(3), count = 4)
        assertEquals(listOf(0, 2), visible)
        val numbers = visible.mapIndexed { slot, _ -> slot + 1 }
        assertEquals("编号必须连续成 1..N，无跳号", listOf(1, 2), numbers)
    }

    // ---------------------------------------------------------------- ③ 路数边界

    @Test
    fun cannotHideOrDeleteBelowMinActive() {
        // 活跃只剩 2 路（其中一路已隐藏）→ 可见路不能再隐藏、也不能再删除
        val removed = emptySet<Int>()
        val hidden = setOf(2, 3)
        assertEquals(2, VideoSlotPolicy.activeCount(removed, hidden, 4))
        assertFalse(
            "活跃数已到下限 2，不能再隐藏",
            VideoSlotPolicy.canHide(removed, hidden, 4, identity = 0),
        )
        assertFalse(
            "活跃数已到下限 2，不能再删除可见路",
            VideoSlotPolicy.canDelete(removed, hidden, 4, identity = 0),
        )
    }

    @Test
    fun canHideAndDeleteWhenAboveMinActive() {
        val removed = emptySet<Int>()
        val hidden = setOf(3)
        assertEquals(3, VideoSlotPolicy.activeCount(removed, hidden, 4))
        assertTrue("活跃 3 路时可再隐藏", VideoSlotPolicy.canHide(removed, hidden, 4, identity = 0))
        assertTrue("活跃 3 路时可删除", VideoSlotPolicy.canDelete(removed, hidden, 4, identity = 0))
    }

    @Test
    fun hiddenRowCanAlwaysBeUnhiddenAndDeleted() {
        // 隐藏路自身已在画面外：恢复不受下限约束；删除它不减少画面数 → 恒允许
        val removed = emptySet<Int>()
        val hidden = setOf(2, 3) // 活跃恰好 2
        assertTrue("隐藏行恒可恢复", VideoSlotPolicy.canUnhide(identity = 2, hidden = hidden))
        assertTrue(
            "删除隐藏行不减少画面数（活跃仍为 2）→ 应允许",
            VideoSlotPolicy.canDelete(removed, hidden, 4, identity = 2),
        )
    }

    @Test
    fun alreadyRemovedSlotIsNotDeletableAgain() {
        assertFalse(
            "已删除的槽不得再次删除（会重复清数据）",
            VideoSlotPolicy.canDelete(setOf(1), emptySet(), 4, identity = 1),
        )
    }

    // ---------------------------------------------------------------- ④ 加号与空槽

    @Test
    fun addIconAppearsOnlyWhenListHasRoom() {
        // 隐藏不改变列表行数 → 行数 4 时无加号（槽位满，随时可恢复）
        assertFalse("隐藏一路后列表仍 4 行，不应出现加号", VideoSlotPolicy.canAdd(emptySet(), 4))
        assertTrue("删一路后列表 3 行，应出现加号", VideoSlotPolicy.canAdd(setOf(1), 4))
        assertTrue("删到 2 路仍应出现加号", VideoSlotPolicy.canAdd(setOf(1, 2), 4))
    }

    @Test
    fun availableSlotsReuseRemovedSlotFirst() {
        // 删了中间那路 → 加号必须复用它（新视频继承该身份键），而不是新造一个槽
        assertEquals(
            "应优先复用已删除的槽位",
            listOf(1),
            VideoSlotPolicy.availableSlots(removed = setOf(1), currentSize = 4),
        )
    }

    @Test
    fun availableSlotsExtendWhenNothingRemoved() {
        // 从 2 路导入（currentSize=2）、没删过 → 空槽是 2、3
        assertEquals(
            "无删除槽时应向后扩展",
            listOf(2, 3),
            VideoSlotPolicy.availableSlots(removed = emptySet(), currentSize = 2),
        )
    }

    @Test
    fun availableSlotsNeverExceedMaxSlots() {
        val slots = VideoSlotPolicy.availableSlots(removed = emptySet(), currentSize = 0)
        assertEquals("空会话可补的槽位上限为 4", listOf(0, 1, 2, 3), slots)
        assertTrue("任何情况下可补槽数不超过上限", slots.size <= VideoSlotPolicy.MAX_SLOTS)
    }

    // ---------------------------------------------------------------- ⑤ 坏数据兜底

    @Test
    fun normalizeDropsOutOfRangeSlots() {
        val (removed, hidden) = VideoSlotPolicy.normalize(
            removed = setOf(1, 9),
            hidden = setOf(0, 7),
            count = 4,
        )
        assertEquals("越界的删除槽应剔除", setOf(1), removed)
        assertEquals("越界的隐藏槽应剔除", setOf(0), hidden)
    }

    @Test
    fun normalizeRestoresWhenRemovedWouldLeaveTooFew() {
        // 存档里的删除集把路删到只剩 1 路 → 整体回到「全不删」（宁可让用户再删一次）
        val (removed, hidden) = VideoSlotPolicy.normalize(
            removed = setOf(0, 1, 2),
            hidden = emptySet(),
            count = 4,
        )
        assertEquals("活跃不足下限时清空删除集", emptySet<Int>(), removed)
        assertEquals(emptySet<Int>(), hidden)
    }

    @Test
    fun normalizeKeepsHiddenWhenOnlyRemovedWasAtFault() {
        // 删除集坏（删太多）、隐藏集正常：只清删除集，隐藏态保留
        val (removed, hidden) = VideoSlotPolicy.normalize(
            removed = setOf(0, 1, 2),
            hidden = setOf(3),
            count = 4,
        )
        assertEquals(emptySet<Int>(), removed)
        assertEquals("隐藏是临时态，删除集被清时不应连带清它", setOf(3), hidden)
    }

    @Test
    fun normalizeClearsBothWhenEvenWithoutRemovedTooFew() {
        // 隐藏集也把路藏到只剩 1 路 → 两者都清
        val (removed, hidden) = VideoSlotPolicy.normalize(
            removed = emptySet(),
            hidden = setOf(1, 2, 3),
            count = 4,
        )
        assertEquals(emptySet<Int>(), removed)
        assertEquals(emptySet<Int>(), hidden)
    }

    @Test
    fun normalizeHandlesEmptyAndNegativeCount() {
        assertEquals(emptySet<Int>() to emptySet<Int>(), VideoSlotPolicy.normalize(emptySet(), emptySet(), 0))
        assertEquals(emptySet<Int>() to emptySet<Int>(), VideoSlotPolicy.normalize(setOf(0), setOf(1), -1))
    }
}
