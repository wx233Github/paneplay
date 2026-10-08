package com.guanlan.compare.media.library

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 视频库缓存门：跨实例读回、字段无损、坏行跳过、上限生效、分隔符不破格式。
 *
 * 「跨实例」是本门的关键装置（照 `RecentVideoStoreTest`）：真机上「进程重启后先画上次的列表」
 * 靠的就是重新构造 cache 后读回，只测同一实例的内存态会漏掉写盘。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryVideoCacheTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        LibraryVideoCache(context).clear()
    }

    @Test
    fun savedVideosSurviveANewCacheInstanceWithEveryFieldIntact() {
        val original = video(id = 7L, uri = "content://media/external/video/media/7", name = "片名.mp4")
        LibraryVideoCache(context).save(listOf(original))

        val loaded = LibraryVideoCache(context).load()

        assertEquals(1, loaded.size)
        assertEquals(original, loaded.first())
    }

    @Test
    fun nullFilePathRoundTripsAsNull() {
        LibraryVideoCache(context).save(listOf(video(id = 1L, uri = "content://a/1", name = "a.mp4")))

        assertNull(LibraryVideoCache(context).load().first().filePath)
    }

    @Test
    fun nonNullFilePathRoundTrips() {
        LibraryVideoCache(context).save(
            listOf(video(id = 1L, uri = "content://a/1", name = "a.mp4").copy(filePath = "/storage/emulated/0/Movies/a.mp4")),
        )

        assertEquals("/storage/emulated/0/Movies/a.mp4", LibraryVideoCache(context).load().first().filePath)
    }

    /**
     * 分隔符与换行不得破格式：文件名里真能出现 `|`，而记录是「一行一条」。
     * 靠 Base64 兜住 —— 若哪天有人图省事改成裸拼字符串，本条红。
     */
    @Test
    fun separatorsAndNewlinesInTextFieldDoNotBreakTheLineFormat() {
        val nasty = "怪|名字\n第二行.mp4"
        LibraryVideoCache(context).save(listOf(video(id = 1L, uri = "content://a/1", name = nasty)))

        val loaded = LibraryVideoCache(context).load()

        // 先判条数再取元素：不然「分隔符破了 → 解出 0 条」会以 `List is empty` 报出来，
        // 红的时候指不到「格式被破」这个判据本身（反向实验时踩到过）
        assertEquals("一条记录必须仍是一行", 1, loaded.size)
        assertEquals("含 | 与换行的展示名必须无损读回", nasty, loaded.first().displayName)
    }

    @Test
    fun corruptedLineIsSkippedWithoutLosingTheRest() {
        // 直接往盘上写一条坏行：模拟老版本写了不兼容内容，或写盘被截断
        cacheFile().writeText(
            "garbage\n" + LibraryVideoCodec.encode(video(id = 2L, uri = "content://a/2", name = "good.mp4")),
        )

        val loaded = LibraryVideoCache(context).load()

        assertEquals(1, loaded.size)
        assertEquals("content://a/2", loaded.first().uri.toString())
    }

    @Test
    fun missingFileLoadsEmptyInsteadOfThrowing() {
        assertTrue(cacheFile().delete() || !cacheFile().exists())

        assertTrue(LibraryVideoCache(context).load().isEmpty())
    }

    @Test
    fun clearRemovesTheCachedList() {
        LibraryVideoCache(context).save(listOf(video(id = 1L, uri = "content://a/1", name = "a.mp4")))

        LibraryVideoCache(context).clear()

        assertTrue(LibraryVideoCache(context).load().isEmpty())
    }

    @Test
    fun savingAnEmptyListIsReadBackAsEmpty() {
        LibraryVideoCache(context).save(emptyList())

        assertTrue(LibraryVideoCache(context).load().isEmpty())
    }

    @Test
    fun underTheLimitTheListIsLeftUntouched() {
        val videos = (1..5).map { video(id = it.toLong(), uri = "content://a/$it", name = "$it.mp4") }

        assertEquals("未超限时不得重排（列表顺序由界面那层排序决定）", videos, LibraryVideoCachePolicy.cap(videos))
    }

    @Test
    fun overTheLimitTheMostRecentlyModifiedOnesAreKept() {
        val videos = (1..LibraryVideoCachePolicy.LIMIT + 10).map {
            video(id = it.toLong(), uri = "content://a/$it", name = "$it.mp4").copy(dateModifiedMs = it.toLong())
        }

        val capped = LibraryVideoCachePolicy.cap(videos)

        assertEquals(LibraryVideoCachePolicy.LIMIT, capped.size)
        assertEquals("必须留下最近修改的那些（tail 在任何排序下都不是第一眼要找的）", LibraryVideoCachePolicy.LIMIT + 10L, capped.first().dateModifiedMs)
        assertEquals("最老的那些被丢掉", 11L, capped.last().dateModifiedMs)
    }

    /**
     * 文件名是**持久化契约**（改名 = 老用户的缓存静默失效，只剩首次安装那次的空态），故在此钉住。
     */
    private fun cacheFile(): File = File(context.filesDir, "library_videos.cache")

    private fun video(id: Long, uri: String, name: String) = LibraryVideo(
        id = id,
        uri = Uri.parse(uri),
        displayName = name,
        durationMs = 62_000L,
        sizeBytes = 1_073_741_824L,
        dateModifiedMs = 1_710_000_000_000L,
        folderPath = "Movies/子目录",
        width = 1920,
        height = 1080,
        fromHiddenDir = true,
        filePath = null,
    )
}
