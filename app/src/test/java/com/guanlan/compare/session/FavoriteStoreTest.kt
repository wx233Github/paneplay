package com.guanlan.compare.session

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.guanlan.compare.media.library.LibraryVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 收藏持久化门：跨实例读回、坏数据跳过、批量写、级联删除、移动。
 *
 * 「跨实例」是关键装置：真机上「重开后收藏还在」靠的就是重新构造 store 后读回，
 * 只测同一实例的内存态会漏掉写盘（`apply()` 没调、键名写错都会假绿）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FavoriteStoreTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("favorites", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun video(id: Long, name: String, path: String? = "/Movies/$name") = LibraryVideo(
        id = id,
        uri = Uri.parse("content://media/external/video/media/$id"),
        displayName = name,
        durationMs = 1000L,
        sizeBytes = 1L,
        dateModifiedMs = 0L,
        folderPath = "Movies",
        width = 0,
        height = 0,
        filePath = path,
    )

    @Test
    fun itemsSurviveANewInstance() {
        val store = FavoriteStore(context)
        val folderId = store.addFolder("动画", null, nowMs = 10L)
        store.addVideos(listOf(video(1, "a|b\nc.mp4")), nowMs = 20L)

        val reread = FavoriteStore(context).loadAll()

        assertEquals(2, reread.size)
        assertEquals(folderId, reread.first { it.kind == FavoriteKind.FOLDER }.id)
        assertNull("根级 parentId 必须原样还原成 null，不能变成 -1", reread.first { it.kind == FavoriteKind.FOLDER }.parentId)
        assertEquals("含 `|` 与换行的展示名必须无损", "a|b\nc.mp4", reread.first { it.kind == FavoriteKind.VIDEO }.title)
    }

    @Test
    fun badRowsAreSkippedInsteadOfLosingTheWholeList() {
        val store = FavoriteStore(context)
        store.addVideos(listOf(video(1, "a.mp4")), nowMs = 1L)
        context.getSharedPreferences("favorites", Context.MODE_PRIVATE).edit()
            .putString("item_1", "这不是一条合法记录").putInt("count", 3).commit()

        val items = FavoriteStore(context).loadAll()

        assertEquals("坏行只丢自己，合法行必须留下", 1, items.size)
        assertEquals("a.mp4", items.first().title)
    }

    @Test
    fun addVideosSkipsAlreadyFavoritedOnes() {
        val store = FavoriteStore(context)
        assertEquals(2, store.addVideos(listOf(video(1, "a.mp4"), video(2, "b.mp4")), nowMs = 1L))
        assertEquals("已收藏过的不再新增", 0, store.addVideos(listOf(video(9, "a.mp4")), nowMs = 2L))
        assertEquals(2, FavoriteStore(context).loadAll().size)
    }

    @Test
    fun removeCascadesThroughTheStore() {
        val store = FavoriteStore(context)
        val folderId = store.addFolder("夹子", null, nowMs = 1L)
        store.addVideos(listOf(video(1, "a.mp4")), nowMs = 2L)
        store.move(setOf(store.loadAll().first { it.kind == FavoriteKind.VIDEO }.id), folderId)

        store.remove(setOf(folderId))

        assertEquals("删夹子要连里面的视频一起删", emptyList<FavoriteItem>(), FavoriteStore(context).loadAll())
    }

    @Test
    fun moveRefusesAnIllegalTargetEvenThroughTheStore() {
        val store = FavoriteStore(context)
        val parent = store.addFolder("A", null, nowMs = 1L)
        val child = store.addFolder("B", parent, nowMs = 2L)

        store.move(setOf(parent), child)

        assertNull(
            "非法移动必须原地不动（A 本来在根级，写盘也不该把它写坏）",
            FavoriteStore(context).loadAll().first { it.title == "A" }.parentId,
        )
    }

    @Test
    fun clearEmptiesTheStore() {
        val store = FavoriteStore(context)
        store.addVideos(listOf(video(1, "a.mp4")), nowMs = 1L)

        store.clear()

        assertTrue(FavoriteStore(context).loadAll().isEmpty())
    }

    @Test
    fun favoriteKeyPrefersPathAndFallsBackToUri() {
        assertEquals("/Movies/a.mp4", favoriteKeyOf(video(1, "a.mp4")))
        assertEquals(
            "取不到路径的行回落 URI —— 加入与失联判定用的是同一个函数，所以两边仍然自洽",
            "content://media/external/video/media/2",
            favoriteKeyOf(video(2, "b.mp4", path = null)),
        )
    }
}
