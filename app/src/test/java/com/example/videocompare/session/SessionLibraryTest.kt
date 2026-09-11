package com.example.videocompare.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionLibraryTest {
    @Test
    fun upsertMovesUpdatedSessionToTheFront() {
        val first = session("first", 100L)
        val second = session("second", 200L)

        val result = SessionLibrary.upsert(listOf(first), second)

        assertEquals(listOf("second", "first"), result.map(ComparisonSession::id))
    }

    @Test
    fun upsertKeepsEverySessionSortedByRecency() {
        val sessions = (1L..7L).map { session("$it", it) }

        val result = SessionLibrary.upsert(sessions, session("latest", 10L))

        // 不截断：7 条旧会话 + 1 条新会话全部保留（早先限 5 条使项目库列表永远不可滑动）
        assertEquals(8, result.size)
        assertEquals("latest", result.first().id)
        assertEquals(
            listOf(10L, 7L, 6L, 5L, 4L, 3L, 2L, 1L),
            result.map(ComparisonSession::updatedAtMs),
        )
    }

    @Test
    fun sessionWithTwoVideosCanBeOpened() {
        assertTrue(SessionLibrary.canOpen(session("one", 1L)))
    }

    private fun session(id: String, updatedAt: Long) = ComparisonSession(
        id = id,
        name = "会话 $id",
        updatedAtMs = updatedAt,
        videoUris = listOf("content://video/1", "content://video/2"),
        referenceSource = "video-0",
        audioSource = "video-0",
        offsetsMs = listOf(0L, 0L),
        stepMs = 500L,
        audioVolumePercent = 100L,
    )
}
