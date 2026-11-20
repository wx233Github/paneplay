package com.guanlan.compare.media.library

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 候选 9：两条刷新共用的差异判定与分流规则。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryRefreshTest {

    private fun video(id: Long, name: String = "v$id") = LibraryVideo(
        id = id,
        uri = Uri.parse("content://media/external/video/media/$id"),
        displayName = name,
        durationMs = 0L,
        sizeBytes = 0L,
        dateModifiedMs = 0L,
        folderPath = "Movies",
        width = 1920,
        height = 1080,
        filePath = null,
    )

    @Test
    fun identicalRowsAreNotChanged() {
        val a = listOf(video(1), video(2))
        val diff = diffLibraryRows(a, listOf(video(1), video(2)))
        assertFalse("顺序无关的同一批不算变化", diff.changed)
        assertTrue("没有新增", diff.added.isEmpty())
    }

    @Test
    fun addedRowIsReportedAsChangedAndAdded() {
        val previous = listOf(video(1))
        val diff = diffLibraryRows(previous, listOf(video(1), video(2)))
        assertTrue(diff.changed)
        assertEquals(1, diff.added.size)
    }

    @Test
    fun removedRowIsChangedButNotAdded() {
        val diff = diffLibraryRows(listOf(video(1), video(2)), listOf(video(1)))
        assertTrue(diff.changed)
        assertTrue(diff.added.isEmpty())
    }

    @Test
    fun planFullWhenUnclearOrEmpty() {
        assertTrue(planLibraryRefresh(full = true, ids = setOf(1L)) is LibraryRefreshPlan.Full)
        assertTrue(planLibraryRefresh(full = false, ids = emptySet()) is LibraryRefreshPlan.Full)
    }

    @Test
    fun planIncrementalWithIds() {
        val plan = planLibraryRefresh(full = false, ids = setOf(3L, 4L))
        assertTrue(plan is LibraryRefreshPlan.Incremental)
        assertEquals(setOf(3L, 4L), (plan as LibraryRefreshPlan.Incremental).ids)
    }
}
