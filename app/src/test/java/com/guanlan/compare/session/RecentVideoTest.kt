package com.guanlan.compare.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 最近播放列表的纯逻辑门：去重 / 上限 / 编解码。
 *
 * 不碰 `SharedPreferences`，故不需要 Robolectric（与 `SessionLibraryTest` 同形态）。
 */
class RecentVideoTest {

    @Test
    fun upsertDeduplicatesByUriAndMovesTheEntryToTheFront() {
        val old = video("content://media/external/video/media/1", "a.mp4", playedAt = 100L, position = 5L)
        val other = video("content://media/external/video/media/2", "b.mp4", playedAt = 200L)

        val result = RecentVideoLibrary.upsert(listOf(other, old), old.copy(lastPlayedAtMs = 300L, positionMs = 42L))

        assertEquals(2, result.size)
        assertEquals("content://media/external/video/media/1", result.first().uri)
        // 位置随新记录更新（进度条读它）
        assertEquals(42L, result.first().positionMs)
        assertEquals(listOf(300L, 200L), result.map { it.lastPlayedAtMs })
    }

    @Test
    fun upsertKeepsOnlyTheMostRecentEntriesUpToTheLimit() {
        val existing = (1..RecentVideoLibrary.LIMIT).map { index ->
            video("uri-$index", "v$index.mp4", playedAt = index.toLong())
        }

        val result = RecentVideoLibrary.upsert(existing, video("uri-new", "new.mp4", playedAt = 9_999L))

        assertEquals(RecentVideoLibrary.LIMIT, result.size)
        assertEquals("uri-new", result.first().uri)
        // 最老的一条被挤出：上限必须真的生效，否则 SharedPreferences 会无界增长
        assertTrue(result.none { it.uri == "uri-1" })
    }

    @Test
    fun removeDropsOnlyTheMatchingUri() {
        val videos = listOf(
            video("uri-a", "a.mp4", playedAt = 1L),
            video("uri-b", "b.mp4", playedAt = 2L),
        )

        assertEquals(listOf("uri-b"), RecentVideoLibrary.remove(videos, "uri-a").map { it.uri })
    }

    @Test
    fun codecSurvivesSeparatorsAndChineseNames() {
        val original = video(
            uri = "content://media/external/file/7?x=a|b",
            name = "测试 | 视频.mp4",
            playedAt = 1_700_000_000_000L,
            position = 1_234L,
        )

        // `|` 既是字段分隔符又出现在字段里 —— 靠 Base64 隔离；少了编码这一步这条必红
        assertEquals(original, RecentVideoCodec.decode(RecentVideoCodec.encode(original)))
    }

    @Test
    fun legacyRecordWithoutPositionDecodesToNoProgress() {
        val legacy = RecentVideoCodec.encode(video("uri-a", "a.mp4", playedAt = 5L)).split("|").take(4).joinToString("|")

        // 老记录（4 段）读不到第 5 段 → positionMs = -1（界面不画进度条），不得整条丢弃
        assertEquals(-1L, RecentVideoCodec.decode(legacy)?.positionMs)
    }

    @Test
    fun anExtraTrailingFieldFromAnOlderBuildIsIgnored() {
        // 体积那一位（第 6 段）在 2026-11-08 撤了：老记录多出来的一段必须**被忽略**而不是让整条错位
        val encoded = RecentVideoCodec.encode(video("uri-a", "a.mp4", playedAt = 5L, position = 30_000L))
        val withTrailingSize = "$encoded|4722366464"

        val decoded = RecentVideoCodec.decode(withTrailingSize)
        assertEquals("老记录仍然可用", "a.mp4", decoded?.displayName)
        assertEquals("进度不受影响", 30_000L, decoded?.positionMs)
        assertEquals("5 段就能编码出完整记录", encoded, RecentVideoCodec.encode(decoded!!))
    }

    @Test
    fun malformedRecordIsRejectedInsteadOfCrashing() {
        assertNull(RecentVideoCodec.decode(""))
        assertNull(RecentVideoCodec.decode("only-one-field"))
        // 第 3 段不是数字：整条丢弃（loadAll 静默跳过），不得让最近播放页崩在解码上
        assertNull(RecentVideoCodec.decode("dXJp|bmFtZQ|not-a-number|0"))
    }

    private fun video(
        uri: String,
        name: String,
        playedAt: Long,
        position: Long = -1L,
    ) = RecentVideo(
        uri = uri,
        displayName = name,
        lastPlayedAtMs = playedAt,
        durationMs = 60_000L,
        positionMs = position,
    )
}
