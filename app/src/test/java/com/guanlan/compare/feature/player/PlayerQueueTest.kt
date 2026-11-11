package com.guanlan.compare.feature.player

import android.net.Uri
import com.guanlan.compare.media.library.LibraryVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 播放页「上一支 / 下一支」队列的**纯逻辑门**（`playerQueueOf` / `playerQueueReusable`，不碰界面）。
 *
 * 口径是「所见即队列」：队列 = 用户点开那一刻眼前那份列表的顺序与内容。
 * 挡的是这些会让两枚键失去意义的口径错误：
 * ① 当前这一支不在来源列表里时**没插进去** → 两枚键全灰；
 * ② 当前这一支**重复出现两次** → 「下一支」会先翻到自己；
 * ③ 名次被调换 → 用户在列表里点第 3 条，却从第 1 条开始翻；
 * ④ 退出播放页再进来时**无视缓存**重建 → 用户删掉的行、拖过的顺序全部复原。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlayerQueueTest {

    private fun request(name: String) = PlayerRequest(uri = Uri.parse("content://test/$name"), title = name)

    @Test
    fun theCurrentItemKeepsItsPlaceWhenItIsAlreadyInTheSourceList() {
        val a = request("a")
        val b = request("b")
        val c = request("c")

        // 在列表中间点开 b：队列原样保留（b 的前后就是用户眼前的上下一条）
        assertEquals(listOf(a, b, c), playerQueueOf(b, listOf(a, b, c)))
    }

    @Test
    fun anUnknownItemIsPutInFrontSoThereIsAlwaysSomethingToPlayNext() {
        val fresh = request("fresh")

        // 来源列表里没有这一支（例如刚加进文件夹就点了）：插到最前 —— 「上一支」灰、「下一支」可翻
        assertEquals(listOf(fresh, request("a")), playerQueueOf(fresh, listOf(request("a"))))
    }

    @Test
    fun theQueueIsTheRequestItselfWhenTheSourceIsEmpty() {
        val only = request("only")

        // 来源列表是空的：队列里就这一支，两枚键都灰（不是空列表 —— 否则 index = -1 也算不到自己）
        assertEquals(listOf(only), playerQueueOf(only, emptyList()))
        assertSame(only, playerQueueOf(only, emptyList()).single())
    }

    @Test
    fun theCachedQueueSurvivesWhenTheSameSourceComesBack() {
        val a = request("a")
        val b = request("b")
        // 用户在播放列表里删掉了 b：缓存只剩 a
        val edited = listOf(a)

        // 同一个文件夹、点的还是 a → 沿用缓存，删掉的 b 不会回来
        assertTrue(
            playerQueueReusable(
                cachedOriginKey = "library:Movies",
                incoming = PlayerQueueOrigin(key = "library:Movies", items = listOf(a, b)),
                cachedQueue = edited,
                current = a,
            ),
        )
    }

    @Test
    fun anotherSourceRebuildsTheQueue() {
        val a = request("a")

        assertFalse(
            playerQueueReusable(
                cachedOriginKey = "library:Movies",
                incoming = PlayerQueueOrigin(key = "favorites", items = listOf(a)),
                cachedQueue = listOf(a),
                current = a,
            ),
        )
    }

    @Test
    fun aVideoTheUserDeletedIsNotReused() {
        val a = request("a")
        val b = request("b")

        // 同一个来源，但点的是缓存里已经删掉的那支 → 必须重建，否则 index = -1、两枚键全灰
        assertFalse(
            playerQueueReusable(
                cachedOriginKey = "favorites",
                incoming = PlayerQueueOrigin(key = "favorites", items = listOf(a, b)),
                cachedQueue = listOf(a),
                current = b,
            ),
        )
    }
    @Test
    fun theOriginCarriesDurationForThePlaylistRow() {
        val video = LibraryVideo(
            id = 1L,
            uri = Uri.parse("content://test/a.mp4"),
            displayName = "a.mp4",
            durationMs = 120_000L,
            sizeBytes = 0L,
            dateModifiedMs = 0L,
            folderPath = "Movies",
            width = 1920,
            height = 1080,
        )

        val item = playerQueueOriginOf("library:Movies", listOf(video)).items.single()

        assertEquals(
            "时长要跟着走：第二行的「已看/总长」读它，漏了每行只能写「已看 0:31」",
            120_000L,
            item.durationMs,
        )
    }

}
