package com.guanlan.compare.session

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 最近播放持久化门：跨实例读回、同 URI 覆盖、坏数据跳过、上限生效。
 *
 * 「跨实例」是本门的关键装置：真机上「进程重启后最近播放还在」靠的就是重新构造 store 后读回，
 * 只测同一实例的内存态会漏掉写盘（`apply()` 没调、键名写错都会假绿）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecentVideoStoreTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("recent_videos", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun recordedEntriesSurviveANewStoreInstance() {
        RecentVideoStore(context).record(video("uri-a", "a.mp4", playedAt = 100L))
        RecentVideoStore(context).record(video("uri-b", "b.mp4", playedAt = 200L))

        val loaded = RecentVideoStore(context).loadAll()

        assertEquals(listOf("uri-b", "uri-a"), loaded.map { it.uri })
    }

    @Test
    fun recordingTheSameUriTwiceKeepsOneEntryWithTheLatestPosition() {
        val store = RecentVideoStore(context)
        store.record(video("uri-a", "a.mp4", playedAt = 100L, position = 10L))
        store.record(video("uri-a", "a.mp4", playedAt = 300L, position = 99L))

        val loaded = store.loadAll()

        assertEquals(1, loaded.size)
        assertEquals(99L, loaded.first().positionMs)
    }

    @Test
    fun storeEnforcesTheLimit() {
        val store = RecentVideoStore(context)
        (1..RecentVideoLibrary.LIMIT + 5).forEach { index ->
            store.record(video("uri-$index", "v$index.mp4", playedAt = index.toLong()))
        }

        assertEquals(RecentVideoLibrary.LIMIT, store.loadAll().size)
    }

    @Test
    fun corruptedEntryIsSkippedWithoutLosingTheRest() {
        // 直接往盘上写一条坏记录：模拟老版本写了不兼容内容，或写盘被截断
        context.getSharedPreferences("recent_videos", Context.MODE_PRIVATE).edit()
            .putInt("count", 2)
            .putString("video_0", "garbage")
            .putString("video_1", RecentVideoCodec.encode(video("uri-good", "good.mp4", playedAt = 1L)))
            .commit()

        val loaded = RecentVideoStore(context).loadAll()

        assertEquals(1, loaded.size)
        assertEquals("uri-good", loaded.first().uri)
    }

    @Test
    fun clearRemovesEverythingIncludingTheCount() {
        val store = RecentVideoStore(context)
        store.record(video("uri-a", "a.mp4", playedAt = 1L))

        store.clear()

        assertTrue(RecentVideoStore(context).loadAll().isEmpty())
    }

    /**
     * 一次记多条：**顺序与去重都要与逐条 record 等价**（它是 record 的批量版，不是另一套语义）。
     *
     * ⚠ 装置的坑：两个 `RecentVideoStore` 实例共享**同一个 prefs 文件**，若先跑批量、后跑逐条，
     * 批量那次的读数会被逐条那次覆盖掉，断言就成了空转（第一版就是这么写的，注入「只写最后一条」
     * 的缺陷时它照样绿）。故批量结果必须**当场取下来**再动另一边。
     */
    @Test
    fun recordAllMatchesRecordingOneByOne() {
        val batched = RecentVideoStore(context).also { store ->
            store.recordAll(
                listOf(
                    video("uri-a", "a.mp4", playedAt = 100L),
                    video("uri-b", "b.mp4", playedAt = 300L),
                    // 与第一条同 URI：批量路径也必须去重，只留新的那条
                    video("uri-a", "a.mp4", playedAt = 400L, position = 42L),
                ),
            )
        }.loadAll()

        val oneByOne = RecentVideoStore(context)
        oneByOne.clear()
        oneByOne.record(video("uri-a", "a.mp4", playedAt = 100L))
        oneByOne.record(video("uri-b", "b.mp4", playedAt = 300L))
        oneByOne.record(video("uri-a", "a.mp4", playedAt = 400L, position = 42L))

        assertEquals(listOf("uri-a", "uri-b"), batched.map { it.uri })
        assertEquals("批量结果必须与逐条完全一致（含 position 被后一条覆盖）", oneByOne.loadAll(), batched)
    }

    @Test
    fun recordAllWithEmptyListTouchesNothing() {
        val store = RecentVideoStore(context)
        store.record(video("uri-a", "a.mp4", playedAt = 1L))

        store.recordAll(emptyList())

        assertEquals("空批量不得把已有记录清掉（saveAll(emptyList()) 会 clear）", 1, store.loadAll().size)
    }

    private fun video(uri: String, name: String, playedAt: Long, position: Long = -1L) = RecentVideo(
        uri = uri,
        displayName = name,
        lastPlayedAtMs = playedAt,
        durationMs = 60_000L,
        positionMs = position,
    )
}
