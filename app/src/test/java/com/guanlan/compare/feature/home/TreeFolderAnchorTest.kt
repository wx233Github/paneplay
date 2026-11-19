package com.guanlan.compare.feature.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 「锚定被点目录行」的纯函数门。
 *
 * 用户报障（2026-11-17）：树形目录打开/收起时整体位置会偏一下。根因是旧逻辑
 * [treeScrollAnchor] 锚「视口顶部仍在的那一行」，被点目录的子孙正好占住视口顶部时就会
 * 锚到更靠下的行并把偏移归零。[treeFolderAnchor] 改为锚被点的目录行本身——它在新旧
 * rows 里 key 与索引都不变（子树增删都在它下面），于是位置被钉住。
 *
 * 这些断言直接锁住返回的（新索引, 偏移），不靠实现反推：偏移的语义是
 * `requestScrollToItem` 的 `scrollOffset`（行顶部在视口起点上方多少像素）＝ `-LazyListItemInfo.offset`。
 */
class TreeFolderAnchorTest {

    private fun node(path: String) = FolderTreeNode(
        path = path,
        name = path.substringAfterLast('/'),
        depth = path.count { it == '/' },
        totalCount = 0,
        directCount = 0,
        videos = emptyList(),
        children = emptyList(),
    )

    private fun folder(path: String) =
        TreeRow.Folder(node = node(path), expanded = false, depth = path.count { it == '/' })

    @Test
    fun folderInViewportStaysPinned() {
        // 折叠 A：A 下所有子行消失，但 A 自身索引不变、像素位置要钉住。
        val old = listOf(folder("A"), folder("A/B"), folder("A/B/C"))
        val new = listOf(folder("A"))
        val anchor = treeFolderAnchor(old, new, folderPath = "A") { if (it == 0) -30 else null }
        assertEquals(0 to 30, anchor)
    }

    @Test
    fun expansionKeepsFolderIndexWhileSiblingsShiftDown() {
        // 展开 A 在 B 之前插入子行：B 的索引从 1 变 2，仍要钉回它原来的像素位置。
        val old = listOf(folder("A"), folder("B"))
        val new = listOf(folder("A"), folder("A/x"), folder("B"))
        val anchor = treeFolderAnchor(old, new, folderPath = "B") { if (it == 1) 12 else null }
        assertEquals(2 to -12, anchor)
    }

    @Test
    fun firstRowNegativeOffsetMatchesScrollOffsetConvention() {
        // 首行部分滚出视口：offset 为负，换算出的 scrollOffset 应为正。
        val old = listOf(folder("A"), folder("B"))
        val new = listOf(folder("A"))
        val anchor = treeFolderAnchor(old, new, folderPath = "A") { if (it == 0) -50 else null }
        assertEquals(0 to 50, anchor)
    }

    @Test
    fun folderNotVisibleReturnsNullSoCallerFallsBack() {
        val old = listOf(folder("A"), folder("B"))
        val anchor = treeFolderAnchor(old, old, folderPath = "B") { null }
        assertNull(anchor)
    }

    @Test
    fun unknownFolderReturnsNull() {
        val old = listOf(folder("A"))
        val anchor = treeFolderAnchor(old, old, folderPath = "Z") { 0 }
        assertNull(anchor)
    }
}
