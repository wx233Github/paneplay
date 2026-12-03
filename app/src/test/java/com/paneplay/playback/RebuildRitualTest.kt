package com.paneplay.playback

import com.paneplay.hasSnippet
import com.paneplay.stripComments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 「重建后把每路运行态归零再重新推到新播放器上」必须只有一份实现。
 *
 * 这是 9 步仪式里重复过两次的那段（`rebuildAllPlayers` 与 `switchSession` 各抄一遍，
 * 6 行清表 + 2 行推送）。判据是源码计数而不是行为：两处顺序都对，但只要有一处被单独改，
 * 下一次改动就只会落到其中一处，表现为「切换会话后某路音量回到满值」或「降级集合残留」。
 *
 * 顺序本身也有判据：`restorePerSourcePlaybackState` 必须早于调用方的 `setMediaItem`，
 * 否则新播放器先按默认参数起播（用户听到一瞬间满音量）。
 */
class RebuildRitualTest {
    private val source = stripComments(File("src/main/java/com/paneplay/MainActivityPlayers.kt").readText())

    private fun count(token: String): Int = source.split(token).size - 1

    @Test
    fun theResetRitualExistsExactlyOnce() {
        assertEquals("清表四连只许出现在 resetPerSourceRuntime 里（多一处就是又有路径自己抄了一遍）", 1, count("readyStates.clear()"))
        assertEquals(1, count("bufferStartsAtMs.clear()"))
        assertEquals(1, count("renderTrackers.clear()"))
        assertEquals(1, count("playCommandIssued = false"))
    }

    @Test
    fun resetPushesPlayableSetBeforeRestoringPerSourceState() {
        val body = source.substringAfter("fun MainActivity.resetPerSourceRuntime(")
            .substringBefore("\n}\n")
        val refresh = body.indexOf("refreshPlayableSources()")
        val restore = body.indexOf("restorePerSourcePlaybackState(")
        assertTrue("两行都必须在这个函数里", refresh >= 0 && restore >= 0)
        assertTrue("可播集合必须先重算再恢复各路状态", refresh < restore)
    }

    @Test
    fun bothRebuildPathsCallTheSharedRitual() {
        assertEquals(
            "两条重建路径都必须调它（自己再写一遍就不叫收敛了）：调用点 2 处 + 定义 1 处",
            3,
            count("resetPerSourceRuntime("),
        )
        assertTrue(source.hasSnippet("resetPerSourceRuntime(detachedPositions)"))
    }
}
