package com.guanlan.compare.session

import android.content.Context

/**
 * 最近播放视频的持久化。
 *
 * **独立 prefs 文件**（`recent_videos`），与 `ComparisonSessionStore` 的 `comparison_sessions` 同形：
 * 这是**数据**不是设置，设置一律住 `MainActivity.getPreferences(MODE_PRIVATE)`。
 *
 * 写盘策略照 `ComparisonSessionStore`：每次 `clear()` 后整体重放 —— 条数上限 30、每条约 100B，
 * 全量重放的成本低于「按索引差量维护」带来的错位风险（索引差量要在删除时搬移所有后续键）。
 */
class RecentVideoStore(context: Context) {
    private val preferences = context.getSharedPreferences("recent_videos", Context.MODE_PRIVATE)

    fun loadAll(): List<RecentVideo> {
        val count = preferences.getInt(KEY_COUNT, 0)
        return (0 until count)
            .mapNotNull { index ->
                preferences.getString("$KEY_ITEM_PREFIX$index", null)?.let(RecentVideoCodec::decode)
            }
            .sortedByDescending { it.lastPlayedAtMs }
    }

    /** 记一条播放（同 URI 覆盖、超限截断）。 */
    fun record(video: RecentVideo) {
        saveAll(RecentVideoLibrary.upsert(loadAll(), video))
    }

    /**
     * 一次记多条（开始对比时把所选每一路都记上）。
     *
     * 🚫 不要写成循环调 [record]：每次 record 都是一次「全量读 + clear + 全量写」，
     * 4 路就是 8 次盘操作，而这次写盘正好落在「进入对比页」那一帧上（主线程）。
     */
    fun recordAll(videos: List<RecentVideo>) {
        if (videos.isEmpty()) return
        saveAll(videos.fold(loadAll()) { acc, video -> RecentVideoLibrary.upsert(acc, video) })
    }

    fun remove(uri: String) {
        saveAll(RecentVideoLibrary.remove(loadAll(), uri))
    }

    fun clear() {
        saveAll(emptyList())
    }

    private fun saveAll(videos: List<RecentVideo>) {
        preferences.edit().clear().apply {
            putInt(KEY_COUNT, videos.size)
            videos.forEachIndexed { index, video ->
                putString("$KEY_ITEM_PREFIX$index", RecentVideoCodec.encode(video))
            }
        }.apply()
    }

    private companion object {
        const val KEY_COUNT = "count"
        const val KEY_ITEM_PREFIX = "video_"
    }
}
