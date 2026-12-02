package com.paneplay.media.library

/**
 * 全量与增量两条刷新共用的**差异判定**与**分流规则**（评审候选 9）。
 *
 * 两个 `refreshLibrary*` 的骨架里，下面这段是逐字重复的：先取 previous 快照、再算
 * 「内容是否真变了（顺序无关）」与「哪几行是新增的」。收在这里一份，两边都调它，
 * 免得将来改判据时只改了一处、两条刷新口径漂移。纯函数，可 JVM 单测。
 */
internal data class LibraryRefreshDiff(
    val changed: Boolean,
    val added: Set<String>
)

internal fun diffLibraryRows(
    previous: List<LibraryVideo>,
    rows: List<LibraryVideo>,
): LibraryRefreshDiff = LibraryRefreshDiff(
    changed = !VideoLibraryQuery.sameContent(rows, previous),
    added = VideoLibraryQuery.addedUris(previous, rows),
)

/** 观察者一拍到达后该走哪条刷新。 */
internal sealed interface LibraryRefreshPlan {
    /** 整表重查（快路径）：说不出改了哪条，或没有任何具体 ID。 */
    data object Full : LibraryRefreshPlan

    /** 按 `_ID` 增量重查这几条。 */
    data class Incremental(
        val ids: Set<Long>
    ) : LibraryRefreshPlan
}

internal fun planLibraryRefresh(full: Boolean, ids: Set<Long>): LibraryRefreshPlan =
    if (full || ids.isEmpty()) LibraryRefreshPlan.Full else LibraryRefreshPlan.Incremental(ids)
