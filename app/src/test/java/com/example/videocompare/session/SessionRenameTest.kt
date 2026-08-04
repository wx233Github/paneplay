package com.example.videocompare.session

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionRenameTest {
    @Test
    fun renamingTrimsWhitespaceAndRefreshesTimestamp() {
        val original = session(name = "旧名称", updatedAtMs = 1L)

        val renamed = SessionLibrary.rename(original, "  新名称  ", nowMs = 2L)

        assertEquals("新名称", renamed.name)
        assertEquals(2L, renamed.updatedAtMs)
    }

    @Test
    fun blankNameKeepsExistingName() {
        val original = session(name = "原会话", updatedAtMs = 1L)

        assertEquals("原会话", SessionLibrary.rename(original, "   ", nowMs = 2L).name)
    }

    private fun session(name: String, updatedAtMs: Long) = ComparisonSession(
        id = "session", name = name, updatedAtMs = updatedAtMs,
        videoUris = listOf("a", "b"), referenceSource = "video-0", audioSource = "video-0",
        offsetsMs = listOf(0L, 0L), stepMs = 500L, audioVolumePercent = 100L,
    )
}
