package com.paneplay.session

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 「历史页会话对比」排序口径门。
 *
 * 两条用户报障把这两个相反的要求钉在一起：
 * - 打开/返回一个会话**不该**把它提到列表最前（用户报「点第 2/3 个会话返回后列表右移」）；
 * - 但真正**用了/改了**会话（播放推进、改名、加删换路）时排序**要**更新（用户报「排序不会更新」）。
 *
 * 判据落在 [ComparisonSessionStore.save]：只有「除时间戳外什么都没变」的保存沿用旧时间戳，
 * 其它任何真实变化都刷新时间戳。用两个实例读回，确认是落盘而非内存态。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ComparisonSessionStoreOrderingTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("comparison_sessions", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun viewOnlyResaveKeepsTheOldTimestamp() {
        val original = session("a", updatedAtMs = 1_000L)
        ComparisonSessionStore(context).save(original)

        // 模拟「打开又返回」：只有 updatedAtMs 被重写成 now，其余字段一模一样
        ComparisonSessionStore(context).save(original.copy(updatedAtMs = 9_000L))

        assertEquals(1_000L, ComparisonSessionStore(context).loadAll().single { it.id == "a" }.updatedAtMs)
    }

    @Test
    fun realChangeRefreshesTheTimestamp() {
        val original = session("a", updatedAtMs = 1_000L)
        ComparisonSessionStore(context).save(original)

        // 播放推进 = lastPositions 变化 → 属于真实变化，必须刷新时间戳
        ComparisonSessionStore(context).save(
            original.copy(updatedAtMs = 9_000L, lastPositions = listOf(5_000L, 0L)),
        )

        assertEquals(9_000L, ComparisonSessionStore(context).loadAll().single { it.id == "a" }.updatedAtMs)
    }

    @Test
    fun usingASessionMovesItToTheFront() {
        ComparisonSessionStore(context).save(session("a", updatedAtMs = 1_000L))
        ComparisonSessionStore(context).save(session("b", updatedAtMs = 2_000L))
        assertEquals(listOf("b", "a"), ComparisonSessionStore(context).loadAll().map { it.id })

        // 用了 a（播放推进）→ 它应排到最前
        ComparisonSessionStore(context).save(
            session("a", updatedAtMs = 3_000L).copy(lastPositions = listOf(1_200L, 0L)),
        )

        assertEquals(listOf("a", "b"), ComparisonSessionStore(context).loadAll().map { it.id })
    }

    private fun session(id: String, updatedAtMs: Long) = ComparisonSession(
        id = id,
        name = "会话$id",
        updatedAtMs = updatedAtMs,
        videoUris = listOf("uri-a", "uri-b"),
        referenceSource = "video-0",
        audioSource = "all",
        offsetsMs = listOf(0L, 0L),
        stepMs = 500L,
        audioVolumePercent = 100L,
        lastPositions = listOf(0L, 0L),
        detachedSources = emptyList(),
        lastPlaying = false,
    )
}
