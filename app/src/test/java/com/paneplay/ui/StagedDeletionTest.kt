package com.paneplay.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 暂存语义：值相等的两条必须仍是两条。
 *
 * 这条不是假想——循环与标记都是 data class，`LoopRange(0, 1000)` 建两条时 `equals` 为真。
 * 若暂存用 `equals` 做键，删第一条会把第二条一起画成占位、撤销一条会把另一条也撤掉。
 */
class StagedDeletionTest {
    private data class Item(
        val a: Int,
        val b: Int
    )

    @Test
    fun equalValuedItemsStayDistinctByIdentity() {
        val staged = StagedDeletion<Item>(byIdentity = true)
        val first = Item(0, 1_000)
        val second = Item(0, 1_000)
        assertTrue(staged.stage(first))
        assertTrue("同值的第二条也必须能进暂存", staged.stage(second))
        assertEquals(2, staged.count)
        staged.drop(first)
        assertEquals("撤销一条不能带走另一条", 1, staged.count)
        assertTrue(second in staged)
        assertFalse(first in staged)
    }

    @Test
    fun sameInstanceIsNotStagedTwice() {
        val staged = StagedDeletion<Item>(byIdentity = true)
        val only = Item(5, 6)
        assertTrue(staged.stage(only))
        assertFalse("重复点击不重置窗口", staged.stage(only))
        assertEquals(1, staged.count)
    }

    @Test
    fun idKeysUseEquality() {
        val staged = StagedDeletion<Int>()
        assertTrue(staged.stage(3))
        assertFalse(staged.stage(3))
        assertEquals(1, staged.count)
        assertEquals(setOf(3), staged.drain())
        assertEquals(0, staged.count)
    }
}
