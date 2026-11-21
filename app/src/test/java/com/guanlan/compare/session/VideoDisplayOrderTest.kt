package com.guanlan.compare.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 显示顺序（座位表）的机器判据。
 *
 * 这些约束都是「写错时静默取错视频、只有真机看图才发现」的类型：
 * 顺序表是拿去**索引身份**的，一旦不重不漏不成立就会取到别的视频，
 * 表现是「音量/标记/参考标识跟错人」而程序不抛异常。
 */
class VideoDisplayOrderTest {

    @Test
    fun naturalOrderIsIdentityMapping() {
        assertEquals(listOf(0, 1, 2, 3), VideoDisplayOrder.natural(4))
        assertEquals(emptyList<Int>(), VideoDisplayOrder.natural(0))
        assertEquals(emptyList<Int>(), VideoDisplayOrder.natural(-3))
    }

    @Test
    fun validOnlyAcceptsExactPermutation() {
        assertTrue(VideoDisplayOrder.isValid(listOf(0, 1, 2), 3))
        assertTrue(VideoDisplayOrder.isValid(listOf(2, 0, 1), 3))
        // 重复：不重不漏被破坏 → 必须拒绝（否则某路视频永远不会显示）
        assertFalse("重复元素必须非法", VideoDisplayOrder.isValid(listOf(0, 1, 1), 3))
        // 越界：直接索引会取到不存在的身份
        assertFalse("越界元素必须非法", VideoDisplayOrder.isValid(listOf(0, 1, 3), 3))
        assertFalse("负值必须非法", VideoDisplayOrder.isValid(listOf(-1, 1, 2), 3))
        // 个数不符：截断的存档
        assertFalse("个数少于路数必须非法", VideoDisplayOrder.isValid(listOf(0, 1), 3))
        assertFalse("个数多于路数必须非法", VideoDisplayOrder.isValid(listOf(0, 1, 2, 3), 3))
        assertTrue("零路时空表合法", VideoDisplayOrder.isValid(emptyList(), 0))
    }

    /** 坏数据一律回落自然顺序——绝不能把非法表原样拿去用。 */
    @Test
    fun normalizeFallsBackToNaturalOnCorrupt() {
        assertEquals(listOf(0, 1, 2), VideoDisplayOrder.normalize(listOf(0, 1, 1), 3))
        assertEquals(listOf(0, 1, 2), VideoDisplayOrder.normalize(listOf(2, 0), 3))
        assertEquals(listOf(0, 1, 2, 3), VideoDisplayOrder.normalize(emptyList(), 4))
        // 合法表原样保留（不能被「归一化」成自然顺序，那会让排序功能失效）
        assertEquals(listOf(3, 1, 2, 0), VideoDisplayOrder.normalize(listOf(3, 1, 2, 0), 4))
    }

    /** 移动语义是「插入」而非「交换」：拖拽让位动画依赖中间元素相对次序不变。 */
    @Test
    fun moveIsInsertNotSwap() {
        // 0 移到 2：中间元素各前移一格，而不是与 2 互换
        assertEquals(listOf(1, 2, 0), VideoDisplayOrder.move(listOf(0, 1, 2), 0, 2))
        // 2 移到 0
        assertEquals(listOf(2, 0, 1), VideoDisplayOrder.move(listOf(0, 1, 2), 2, 0))
        // 相邻交换在两种语义下一致
        assertEquals(listOf(1, 0, 2), VideoDisplayOrder.move(listOf(0, 1, 2), 0, 1))
        // 原地不动
        assertEquals(listOf(0, 1, 2), VideoDisplayOrder.move(listOf(0, 1, 2), 1, 1))
        // 越界不改变（不能抛异常：拖拽越界是正常手势）
        assertEquals(listOf(0, 1, 2), VideoDisplayOrder.move(listOf(0, 1, 2), 0, 9))
        assertEquals(listOf(0, 1, 2), VideoDisplayOrder.move(listOf(0, 1, 2), -1, 1))
    }

    /** 移动结果必须仍是合法排列（这是「拖完不错位」的根本保证）。 */
    @Test
    fun moveAlwaysProducesPermutation() {
        val base = listOf(0, 1, 2, 3)
        for (from in base.indices) {
            for (to in base.indices) {
                val moved = VideoDisplayOrder.move(base, from, to)
                assertTrue(
                    "move(from=$from,to=$to) 产生了非法顺序 $moved",
                    VideoDisplayOrder.isValid(moved, base.size),
                )
            }
        }
    }

    @Test
    fun positionAndIdentityLookupAreInverse() {
        val order = listOf(3, 1, 2, 0)
        // 身份 3 现在显示在第 0 格
        assertEquals(0, VideoDisplayOrder.positionOf(order, 3))
        assertEquals(3, VideoDisplayOrder.identityAt(order, 0))
        assertEquals(2, VideoDisplayOrder.positionOf(order, 2))
        assertEquals(2, VideoDisplayOrder.identityAt(order, 2))
        // 不在表内的身份回落到给定兜底值
        assertEquals(7, VideoDisplayOrder.positionOf(order, 99, fallback = 7))
        // 越界槽位取不到身份
        assertNull(VideoDisplayOrder.identityAt(order, 4))
        assertNull(VideoDisplayOrder.identityAt(order, -1))
    }

    @Test
    fun serializeRoundTrip() {
        val order = listOf(3, 1, 2, 0)
        val raw = VideoDisplayOrder.serialize(order)
        assertEquals("3,1,2,0", raw)
        assertEquals(order, VideoDisplayOrder.deserialize(raw, 4))
        // 空表 = 自然顺序
        assertEquals("", VideoDisplayOrder.serialize(emptyList()))
        assertEquals(emptyList<Int>(), VideoDisplayOrder.deserialize("", 4))
        assertEquals(emptyList<Int>(), VideoDisplayOrder.deserialize(null, 4))
    }

    /** 残破串整体作废，不「修补」成看似合法却与原意无关的顺序。 */
    @Test
    fun deserializeRejectsCorrupt() {
        // 空段："1,,0" 只有 2 个合法数字但 3 段 → 作废
        assertEquals(emptyList<Int>(), VideoDisplayOrder.deserialize("1,,0", 3))
        // 非数字段
        assertEquals(emptyList<Int>(), VideoDisplayOrder.deserialize("1,x,0", 3))
        // 个数与路数不符
        assertEquals(emptyList<Int>(), VideoDisplayOrder.deserialize("1,0", 4))
        // 重复 → 非法排列
        assertEquals(emptyList<Int>(), VideoDisplayOrder.deserialize("1,1,0", 3))
        // 越界 → 非法排列
        assertEquals(emptyList<Int>(), VideoDisplayOrder.deserialize("0,1,9", 3))
    }

    /**
     * 断言「显示序 → 身份」这条链在换序后**指向的仍是同一个视频**。
     *
     * 这是本功能的语义核心：把第 0 格画的身份挪到第 2 格后，
     * 第 2 格拿到的必须是同一身份（其音量/偏移/参考标识仍然属于它）。
     */
    @Test
    fun movingIdentityKeepsItsOwnState() {
        val count = 3
        val volumes = listOf(70, 40, 90) // 按身份存，永不重排
        val order = VideoDisplayOrder.natural(count)

        // 把身份 0（音量 70）拖到第 2 格
        val after = VideoDisplayOrder.move(order, 0, 2)
        assertEquals(listOf(1, 2, 0), after)

        // 第 2 格现在画身份 0，它的音量仍是 70（不是 90）
        val identityAtSlot2 = VideoDisplayOrder.identityAt(after, 2)!!
        assertEquals(0, identityAtSlot2)
        assertEquals("身份 0 的音量必须仍属于它自己", 70, volumes[identityAtSlot2])

        // 反向：身份 0 的显示位置变成第 2 格
        assertEquals(2, VideoDisplayOrder.positionOf(after, 0))
    }

    /** 列表行 / 画面路的装配口径：按显示序，再剔除删除与隐藏。 */
    @Test
    fun orderedIdentitiesFollowsDisplayOrderAndSlotPolicy() {
        val count = 4
        val order = listOf(3, 1, 0, 2) // 自定义显示序
        val removed = setOf(1)
        val hidden = setOf(0)

        // 列表行：含隐藏(0)、不含删除(1)，且保持显示序 → [3,0,2]
        assertEquals(
            listOf(3, 0, 2),
            VideoDisplayOrder.orderedIdentities(order, removed, hidden, count, includeHidden = true),
        )
        // 画面路：不含隐藏(0)也不含删除(1) → [3,2]
        assertEquals(
            listOf(3, 2),
            VideoDisplayOrder.orderedIdentities(order, removed, hidden, count, includeHidden = false),
        )
        // 空表=自然顺序，同样按策略剔除
        assertEquals(
            listOf(2, 3),
            VideoDisplayOrder.orderedIdentities(emptyList(), removed, hidden, count, includeHidden = false),
        )
    }

    /** 画面路配对：剔除删除/隐藏/暂存删除后，格子编号是连续位置（第几格=视频几）。 */
    @Test
    fun numberedVisibleSlotsSkipsRemovedHiddenAndPendingAndRenumbersContiguously() {
        val count = 5
        val order = listOf(4, 2, 0, 3, 1)
        val removed = setOf(2)
        val hidden = setOf(0)
        val pending = setOf(3)

        // 剔除 2/0/3 后剩 4、1（保持显示序），编号从 1 起连续
        assertEquals(
            listOf(0 to 4, 1 to 1),
            VideoDisplayOrder.numberedVisibleSlots(order, removed, hidden, pending, count),
        )
        // 空表=自然顺序 0..4，同样剔除后剩 1、4
        assertEquals(
            listOf(0 to 1, 1 to 4),
            VideoDisplayOrder.numberedVisibleSlots(emptyList(), removed, hidden, pending, count),
        )
    }
}
