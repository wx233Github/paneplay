package com.guanlan.compare.media.library

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 删除的「乐观移除 + 可撤销窗口」（2026-11-04 拍板「乙」）里那两段纯逻辑。
 *
 * 这两段不碰 ContentResolver，但要保证：撤销把行放回**原位**（不是追加到末尾）、
 * 失败回滚不重复插入、只摘目标 uri。
 */
@RunWith(RobolectricTestRunner::class)
class VideoDeletionTest {

    private fun video(id: Long, name: String) = LibraryVideo(
        id = id,
        uri = Uri.parse("content://media/external/video/media/$id"),
        displayName = name,
        durationMs = 1_000L,
        sizeBytes = 1_000L,
        dateModifiedMs = id,
        folderPath = "Movies",
        width = 1_920,
        height = 1_080,
    )

    private val a = video(1, "a.mp4")
    private val b = video(2, "b.mp4")
    private val c = video(3, "c.mp4")

    @Test
    fun withoutUrisDropsOnlyTheTargets() {
        val rows = listOf(a, b, c)
        assertEquals(
            "只摘掉传入的那几条，其余行原样保留",
            listOf(a, c),
            withoutUris(rows, setOf(b.uri)),
        )
        assertEquals(
            "一条都不摘时列表不变（不能顺手重排）",
            rows,
            withoutUris(rows, emptySet()),
        )
    }

    @Test
    fun restorePutsRowsBackAtTheirOriginalIndexes() {
        val entries = listOf(0 to a, 2 to c)
        assertEquals(
            "撤销必须把行插回**原位**（追加到末尾会让用户眼前那一屏整体挪位）",
            listOf(a, b, c),
            restoreVideoRows(listOf(b), entries),
        )
    }

    @Test
    fun restoreSkipsRowsThatAreAlreadyThere() {
        val rows = listOf(a, b, c)
        assertEquals(
            "已经在列表里的行不重复插入（失败回滚与撤销共用这条，重复插会多出两条一样的）",
            rows,
            restoreVideoRows(rows, listOf(0 to a)),
        )
    }

    @Test
    fun restoreHandlesDeletedTail() {
        // 原列表 [a,b,c] 删掉 c（下标 2），剩下 [a,b] → 撤销插回末尾
        assertEquals(
            "删的是末尾那条时，插回末尾",
            listOf(a, b, c),
            restoreVideoRows(listOf(a, b), listOf(2 to c)),
        )
    }
}
