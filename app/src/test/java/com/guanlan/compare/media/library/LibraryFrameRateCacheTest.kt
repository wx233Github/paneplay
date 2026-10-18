package com.guanlan.compare.media.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 帧率缓存门：**读不出来也要记住**、值能读回、上限生效。
 *
 * 为什么第一条最要紧：`MediaStore` 里多数文件没有帧率，读容器头又拿不到时，
 * 若不记住「问过了、没有」，每次滚回这一行都要再开一次容器 —— 列表就会越滑越慢，
 * 而这种退化在源码上完全看不出来（`get` 返回 null 与「没问过」长得一样）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryFrameRateCacheTest {

    @Before
    fun setUp() {
        LibraryFrameRateCache.clear()
    }

    @Test
    fun unknownVideoIsNotYetAsked() {
        assertFalse(
            "没问过就断言「没有帧率」会把懒读整个跳过",
            LibraryFrameRateCache.contains("content://media/external/video/media/1"),
        )
    }

    @Test
    fun unreadableVideoIsRememberedAsUnknownInsteadOfBeingRetried() {
        val key = "content://media/external/video/media/1"
        LibraryFrameRateCache.put(key, null)

        assertTrue("读不出来也是一种答案，必须记住", LibraryFrameRateCache.contains(key))
        assertNull(LibraryFrameRateCache.get(key))
    }

    @Test
    fun knownFrameRateIsReadBack() {
        val key = "content://media/external/video/media/2"
        LibraryFrameRateCache.put(key, 23.976f)

        assertEquals(23.976f, LibraryFrameRateCache.get(key)!!, 0.0001f)
    }

    @Test
    fun cacheStaysBoundedAndDropsTheOldest() {
        repeat(LibraryFrameRateCache.LIMIT + 50) { index ->
            LibraryFrameRateCache.put("content://media/external/video/media/$index", index.toFloat())
        }

        assertEquals(LibraryFrameRateCache.LIMIT, LibraryFrameRateCache.size())
        assertFalse(
            "最老的一条应被淘汰（上限不生效 = 进程内无限增长）",
            LibraryFrameRateCache.contains("content://media/external/video/media/0"),
        )
        assertTrue(LibraryFrameRateCache.contains("content://media/external/video/media/${LibraryFrameRateCache.LIMIT + 49}"))
    }
}
