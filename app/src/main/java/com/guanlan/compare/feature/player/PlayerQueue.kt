package com.guanlan.compare.feature.player

import com.guanlan.compare.media.library.LibraryVideo

/**
 * 播放页队列的**来源**：用户点开这一支时，眼前那一份列表的完整顺序。
 *
 * `key` 只用来判断「这次和上次是不是同一个来源」—— 同一个来源再次进入播放页时沿用上次的编辑结果
 * （删掉的、拖过的顺序都还在），换了来源则按新列表重建。
 */
internal data class PlayerQueueOrigin(
    val key: String,
    val items: List<PlayerRequest>,
)

/**
 * 库 / 收藏的「眼前这份列表」→ 队列来源。
 *
 * 带上每支的 `durationMs`：播放列表第二行的时长读数要用它，进播放页之前宿主手上只有这份元数据
 * （漏带的表现是「每行都算不出总长」，第二行退化成「已看 0:31」）。
 */
internal fun playerQueueOriginOf(key: String, videos: List<LibraryVideo>): PlayerQueueOrigin =
    PlayerQueueOrigin(
        key = key,
        items = videos.map {
            PlayerRequest(
                uri = it.uri,
                title = it.displayName,
                durationMs = it.durationMs,
            )
        },
    )

/**
 * 播放页的「上一支 / 下一支」队列（**纯函数**，门 `PlayerQueueTest` 直接判）。
 *
 * ## 口径
 * 队列 = 用户点开那一刻**眼前那份列表**的顺序与内容（项目库 / 收藏 / 最近播放各自成队列，
 * 跟随该列表当时的排序与筛选）。当前这一支不在其中时排到最前，于是它至少还有「下一支」。
 *
 * ## 为什么不再用最近播放
 * 最近播放是「看过的顺序」，与用户眼前这批视频的排列无关：从文件夹 A 点开第二支，
 * 队列里第一支却是上个礼拜看过的另一支片子，「上一支」还永远是灰的。分享同一份列表，
 * 点开谁，上一支/下一支就是它在列表里的邻居。
 */
internal fun playerQueueOf(
    current: PlayerRequest,
    source: List<PlayerRequest>,
): List<PlayerRequest> =
    // 同 URI 覆盖：来源里已经有这一支时，保持它原本的名次
    if (source.any { it.uri == current.uri }) source else listOf(current) + source

/**
 * 这次进入播放页，能否沿用缓存里的队列。
 *
 * 判据两条同时成立：
 * - 来源没变（同一个文件夹 / 同一个收藏页 / 最近播放）；
 * - 这一支仍在缓存队列里（用户没在这台机器上把它删掉）。
 *
 * 成立就不再重建 —— 否则删掉的行、拖过的顺序会在退出播放页再进来时全部复原，看起来像「改了白改」。
 * 队列本身仍然**不写盘**：进程结束即清空。
 */
internal fun playerQueueReusable(
    cachedOriginKey: String?,
    incoming: PlayerQueueOrigin,
    cachedQueue: List<PlayerRequest>,
    current: PlayerRequest,
): Boolean =
    cachedOriginKey == incoming.key && cachedQueue.any { it.uri == current.uri }
