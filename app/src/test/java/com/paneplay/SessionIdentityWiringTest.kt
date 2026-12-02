package com.paneplay

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import com.paneplay.hasSnippet

/**
 * 对比会话「换视频不新建会话」的接线门。
 *
 * 背景（2026-11-22 用户报）：从「全部会话/收藏」打开一条既有会话、再换掉其中一路视频，
 * 结果列表里多出一条新会话。根因是 `loadVideos` 每次都把 `currentSessionId` 重算成
 * 「当前 URI 组合」，恢复既有会话时覆盖了它自己的 id，换视频后 `saveSession` upsert 出新行。
 *
 * 门只锁「恢复态沿用 session.id / 新建态才用 URI 组合」这两处接线，防回归。
 */
class SessionIdentityWiringTest {

    private fun src(): String = File("src/main/java/com/paneplay/MainActivity.kt").readText()

    @Test
    fun restoringSessionKeepsItsOwnIdInsteadOfRegeneratingFromUris() {
        val code = src()
        assertTrue(
            "恢复既有会话后必须沿用 session.id（否则换视频会 upsert 出新会话）",
            code.hasSnippet("currentSessionId = session.id.ifEmpty"),
        )
        assertTrue(
            "新建会话才用 URI 组合定型 id，恢复态不得覆盖",
            code.hasSnippet("if (!isRestoringSession) {") &&
                code.hasSnippet("currentSessionId = uris.joinToString(\"|\") { it.toString() }"),
        )
    }
}
