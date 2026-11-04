package com.guanlan.compare.feature.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 范围页勾选语义的门（纯函数）。
 *
 * 这条需求来自一次真机报障（用户 2026-10-30）：「点了子目录之后，父目录再也清不掉」。
 * 真因是**显示判据与点击判据不是同一套**：显示用双向前缀匹配（我或子孙在集合里就算勾上），
 * 点击只看「我自己在不在集合里」。所以勾了 `A/B` 之后点父目录 `A`，只会把 `A` 加进集合、
 * 画面几乎没有变化，父目录永远取消不了。
 *
 * 这里把两套判据收成一份（[FolderScopeSelection]），并用**两态可区分**的断言钉住：
 * 勾过的父目录再点一下，必须真的清空整棵子树。
 */
class FolderScopeSelectionTest {

    private val tree = listOf("DCIM", "DCIM/Camera", "DCIM/Screen", "Movies")

    @Test
    fun stateOfReportsOnInheritedPartialAndOff() {
        assertEquals(
            FolderScopeCheckState.OFF,
            FolderScopeSelection.stateOf("DCIM", emptySet(), tree),
        )
        assertEquals(
            "自己勾了 = 实勾",
            FolderScopeCheckState.ON,
            FolderScopeSelection.stateOf("DCIM", setOf("DCIM"), tree),
        )
        // 勾了父目录 → 子目录行是「被上级包含」，不是「自己勾了」
        assertEquals(
            FolderScopeCheckState.INHERITED,
            FolderScopeSelection.stateOf("DCIM/Camera", setOf("DCIM"), tree),
        )
        // 勾了子目录 → 父目录行是「部分覆盖」（半选），仍可点
        assertEquals(
            FolderScopeCheckState.PARTIAL,
            FolderScopeSelection.stateOf("DCIM", setOf("DCIM/Camera"), tree),
        )
        // 子孙被勾不影响兄弟目录
        assertEquals(
            FolderScopeCheckState.OFF,
            FolderScopeSelection.stateOf("Movies", setOf("DCIM/Camera"), tree),
        )
    }

    @Test
    fun onlyTheInheritedRowIsNotDirectlyToggleable() {
        // 半选（子孙有勾）必须可点 —— 点一下等于"勾上这一层"，这正是父目录能清掉的前提
        assertTrue(FolderScopeSelection.isToggleable(FolderScopeCheckState.PARTIAL))
        assertTrue(FolderScopeSelection.isToggleable(FolderScopeCheckState.OFF))
        assertTrue(FolderScopeSelection.isToggleable(FolderScopeCheckState.ON))
        // 被上级包含的行不可单独改，只能先取消上级
        assertFalse(FolderScopeSelection.isToggleable(FolderScopeCheckState.INHERITED))
    }

    @Test
    fun togglingAFreshDirectorySelectsOnlyItself() {
        assertEquals(
            "勾父目录只写父目录这一条，不要顺手把子孙也塞进集合（计数会虚高）",
            setOf("DCIM"),
            FolderScopeSelection.toggle("DCIM", emptySet(), tree),
        )
    }

    @Test
    fun togglingAParentThatAlreadyCoversChildrenClearsTheWholeSubtree() {
        // 用户报障的原现场：只有子目录在集合里，父目录行显示半选；点父必须清掉
        assertEquals(
            emptySet<String>(),
            FolderScopeSelection.toggle("DCIM", setOf("DCIM/Camera"), tree),
        )
        assertEquals(
            emptySet<String>(),
            FolderScopeSelection.toggle("DCIM", setOf("DCIM"), tree),
        )
        // 兄弟目录不受牵连
        assertEquals(
            setOf("Movies"),
            FolderScopeSelection.toggle("DCIM", setOf("DCIM/Camera", "Movies"), tree),
        )
    }

    @Test
    fun togglingAChildUnderASelectedParentLeavesTheSelectionAlone() {
        // 已被上级包含的目录不能单独勾/取消（界面给提示，这里兜底保持不变）
        assertEquals(
            setOf("DCIM"),
            FolderScopeSelection.toggle("DCIM/Camera", setOf("DCIM"), tree),
        )
    }

    @Test
    fun togglingALeafTogglesJustItself() {
        assertEquals(
            setOf("Movies"),
            FolderScopeSelection.toggle("Movies", emptySet(), tree),
        )
        assertEquals(
            emptySet<String>(),
            FolderScopeSelection.toggle("Movies", setOf("Movies"), tree),
        )
    }
}
