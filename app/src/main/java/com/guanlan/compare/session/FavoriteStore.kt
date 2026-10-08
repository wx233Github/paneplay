package com.guanlan.compare.session

import android.content.Context
import com.guanlan.compare.media.library.LibraryVideo

/**
 * 收藏的持久化。
 *
 * **独立 prefs 文件**（`favorites`），形态照 [RecentVideoStore]：`count` + `item_$i`，
 * 每次 `clear()` 后整体重放 —— 收藏条数是几百量级、每条约 100B，全量重放的成本低于
 * 「按索引差量维护」带来的错位风险（索引差量要在删除时搬移所有后续键）。
 *
 * 这是**数据**不是设置（设置一律住 `MainActivity.getPreferences(MODE_PRIVATE)`）。
 */
class FavoriteStore(context: Context) {
    private val preferences = context.getSharedPreferences("favorites", Context.MODE_PRIVATE)

    fun loadAll(): List<FavoriteItem> = (0 until preferences.getInt(KEY_COUNT, 0))
        .mapNotNull { index ->
            preferences.getString("$KEY_ITEM_PREFIX$index", null)?.let(FavoriteCodec::decode)
        }

    /**
     * 批量收藏视频（一次写盘）。
     *
     * 🚫 不要写成循环调单条：每次写都是「全量读 + clear + 全量写」，4 路就是 8 次盘操作，
     * 而它落在「点收藏」那一帧上（主线程）。
     *
     * @return 实际新增的条数（已收藏过的不计）。
     */
    fun addVideos(videos: List<LibraryVideo>, nowMs: Long): Int {
        if (videos.isEmpty()) return 0
        var items = loadAll()
        var added = 0
        videos.forEach { video ->
            val key = favoriteKeyOf(video)
            if (FavoriteLibrary.isFavorite(items, key)) return@forEach
            items = FavoriteLibrary.add(
                items,
                FavoriteItem(
                    id = FavoriteLibrary.nextId(items),
                    kind = FavoriteKind.VIDEO,
                    targetKey = key,
                    title = video.displayName,
                    addedAtMs = nowMs,
                ),
            )
            added++
        }
        if (added > 0) saveAll(items)
        return added
    }

    /** 新建收藏夹，返回它的 id。 */
    fun addFolder(title: String, parentId: Long?, nowMs: Long): Long {
        val items = loadAll()
        val id = FavoriteLibrary.nextId(items)
        saveAll(
            items + FavoriteItem(
                id = id,
                parentId = parentId,
                kind = FavoriteKind.FOLDER,
                title = title,
                addedAtMs = nowMs,
            ),
        )
        return id
    }

    /** 移动（含拒绝规则，见 [FavoriteLibrary.move]）。 */
    fun move(ids: Set<Long>, parentId: Long?) {
        saveAll(FavoriteLibrary.move(loadAll(), ids, parentId))
    }

    /** 删除这些 id 及其全部子孙。 */
    fun remove(ids: Set<Long>) {
        saveAll(FavoriteLibrary.remove(loadAll(), ids))
    }

    fun clear() {
        saveAll(emptyList())
    }

    private fun saveAll(items: List<FavoriteItem>) {
        preferences.edit().clear().apply {
            putInt(KEY_COUNT, items.size)
            items.forEachIndexed { index, item ->
                putString("$KEY_ITEM_PREFIX$index", FavoriteCodec.encode(item))
            }
        }.apply()
    }

    private companion object {
        const val KEY_COUNT = "count"
        const val KEY_ITEM_PREFIX = "item_"
    }
}
