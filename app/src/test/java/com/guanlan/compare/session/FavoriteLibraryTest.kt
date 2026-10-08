package com.guanlan.compare.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 收藏纯逻辑门。
 *
 * 这些判据在真机上很难复现（删收藏夹、把夹子拖进自己的子孙里），但在纯函数上是几行断言 ——
 * 所以规则全压在 [FavoriteLibrary] 里、用门钉住，界面层只负责调它。
 */
class FavoriteLibraryTest {
    private fun folder(id: Long, title: String, parentId: Long? = null, at: Long = 0L) =
        FavoriteItem(id = id, parentId = parentId, kind = FavoriteKind.FOLDER, title = title, addedAtMs = at)

    private fun video(id: Long, key: String, parentId: Long? = null, at: Long = 0L) =
        FavoriteItem(id = id, parentId = parentId, kind = FavoriteKind.VIDEO, targetKey = key, title = key, addedAtMs = at)

    @Test
    fun addIsIdempotentForTheSameVideo() {
        val once = FavoriteLibrary.add(emptyList(), video(1, "/a.mp4"))

        assertEquals(1, once.size)
        assertEquals("同一目标再加一次必须原样返回，不得产生第二条", once, FavoriteLibrary.add(once, video(2, "/a.mp4")))
    }

    @Test
    fun foldersAreNotDeduplicated() {
        val items = FavoriteLibrary.add(emptyList(), folder(1, "动画"))
        val withSecond = FavoriteLibrary.add(items, folder(2, "动画"))

        assertEquals("收藏夹没有外部目标，同名是合法的（不同父夹下同名很常见）", 2, withSecond.size)
    }

    @Test
    fun childrenPutFoldersFirstThenNewestFirst() {
        val items = listOf(
            video(1, "/old.mp4", at = 100),
            folder(2, "夹子", at = 50),
            video(3, "/new.mp4", at = 900),
        )

        assertEquals(listOf(2L, 3L, 1L), FavoriteLibrary.children(items, null).map { it.id })
    }

    @Test
    fun childrenOnlyReturnDirectChildren() {
        val items = listOf(folder(1, "A"), folder(2, "B", parentId = 1), folder(3, "C", parentId = 2))

        assertEquals(listOf(2L), FavoriteLibrary.children(items, 1L).map { it.id })
        assertEquals(listOf(3L), FavoriteLibrary.children(items, 2L).map { it.id })
    }

    @Test
    fun descendantIdsWalkTheWholeSubtree() {
        val items = listOf(folder(1, "A"), folder(2, "B", parentId = 1), folder(3, "C", parentId = 2), video(4, "/x.mp4", parentId = 3))

        assertEquals(setOf(2L, 3L, 4L), FavoriteLibrary.descendantIds(items, setOf(1L)))
    }

    @Test
    fun removeAlsoTakesTheDescendants() {
        val items = listOf(folder(1, "A"), video(2, "/in.mp4", parentId = 1), video(3, "/out.mp4"))

        assertEquals(
            "删收藏夹必须连里面的东西一起删，否则它们变成再也点不到的孤儿",
            listOf(3L),
            FavoriteLibrary.remove(items, setOf(1L)).map { it.id },
        )
    }

    @Test
    fun moveRejectsAParentInsideTheMovedSubtree() {
        val items = listOf(folder(1, "A"), folder(2, "B", parentId = 1))

        assertEquals("把父夹挪进自己的子夹会让整棵子树脱落", items, FavoriteLibrary.move(items, setOf(1L), 2L))
    }

    @Test
    fun moveRejectsItselfAMissingTargetAndAVideoTarget() {
        val items = listOf(folder(1, "A"), folder(2, "B"), video(3, "/x.mp4"))

        assertEquals("移进自己", items, FavoriteLibrary.move(items, setOf(1L), 1L))
        assertEquals("移进不存在的夹子", items, FavoriteLibrary.move(items, setOf(1L), 99L))
        assertEquals("目标不是收藏夹（这里给的是视频 id）也必须拒绝", items, FavoriteLibrary.move(items, setOf(1L), 3L))
    }

    @Test
    fun moveSetsTheParentWhenTheTargetIsLegal() {
        val items = listOf(folder(1, "A"), folder(2, "B"), video(3, "/x.mp4"))

        val moved = FavoriteLibrary.move(items, setOf(3L), 2L)
        assertEquals(2L, moved.first { it.id == 3L }.parentId)

        assertNull("移回根级要把 parentId 落成 null（不是 -1）", FavoriteLibrary.move(moved, setOf(3L), null).first { it.id == 3L }.parentId)
    }

    @Test
    fun ancestorsReturnTheChainRootFirst() {
        val items = listOf(folder(1, "A"), folder(2, "B", parentId = 1), folder(3, "C", parentId = 2))

        assertEquals(listOf(1L, 2L), FavoriteLibrary.ancestors(items, 3L).map { it.id })
        assertTrue(FavoriteLibrary.ancestors(items, 1L).isEmpty())
    }

    @Test
    fun lostVideoIdsOnlyFlagVideosMissingFromTheLibrary() {
        val items = listOf(video(1, "/here.mp4"), video(2, "/gone.mp4"), folder(3, "夹子"))

        assertEquals(setOf(2L), FavoriteLibrary.lostVideoIds(items, setOf("/here.mp4")))
    }

    @Test
    fun nextIdContinuesFromTheMax() {
        assertEquals(1L, FavoriteLibrary.nextId(emptyList()))
        assertEquals(8L, FavoriteLibrary.nextId(listOf(video(3, "/a"), video(7, "/b"))))
    }
}
