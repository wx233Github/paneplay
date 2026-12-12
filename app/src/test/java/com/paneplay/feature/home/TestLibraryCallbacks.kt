package com.paneplay.feature.home

import com.paneplay.media.library.LibraryVideo
import com.paneplay.media.library.VideoSort
import com.paneplay.session.FavoriteItem
import com.paneplay.session.FavoriteKind

/**
 * 门用的一整包视频库回调（默认全是空实现）。
 *
 * 抽出来的理由：[LibraryCallbacks] 有 8 个 lambda，每条 `HomeScreen` 行为门各写一遍，
 * 「这条门关心哪个回调」会被样板淹没；命名参数只覆盖关心的那几个。
 * 本文件只服务门，不进生产代码。
 */
internal fun testLibraryCallbacks(
    onViewModeChange: (LibraryViewMode) -> Unit = {},
    onFolderViewModeChange: (LibraryViewMode) -> Unit = {},
    onContentModeChange: (LibraryContentMode) -> Unit = {},
    onSortChange: (VideoSort) -> Unit = {},
    onDisplayFieldsChange: (Set<LibraryDisplayField>) -> Unit = {},
    onSubtitleStyleChange: (LibrarySubtitleStyle) -> Unit = {},
    onScopeIncludedChange: (Set<String>) -> Unit = {},
    onScopeExcludedChange: (Set<String>) -> Unit = {},
    onIndexHiddenChange: (Boolean) -> Unit = {},
    onIgnoreNoMediaChange: (Boolean) -> Unit = {},
    onRefresh: () -> Unit = {},
    onNewRowsShown: () -> Unit = {},
    onImport: () -> Unit = {},
    onRequestPermission: () -> Unit = {},
    onRequestAllFilesAccess: () -> Unit = {},
    onOpenVideo: (LibraryVideo, List<LibraryVideo>) -> Unit = { _, _ -> },
): LibraryCallbacks = LibraryCallbacks(
    onViewModeChange = onViewModeChange,
    onFolderViewModeChange = onFolderViewModeChange,
    onContentModeChange = onContentModeChange,
    onSortChange = onSortChange,
    onDisplayFieldsChange = onDisplayFieldsChange,
    onSubtitleStyleChange = onSubtitleStyleChange,
    onScopeIncludedChange = onScopeIncludedChange,
    onScopeExcludedChange = onScopeExcludedChange,
    onIndexHiddenChange = onIndexHiddenChange,
    onIgnoreNoMediaChange = onIgnoreNoMediaChange,
    onRefresh = onRefresh,
    onNewRowsShown = onNewRowsShown,
    onImport = onImport,
    onRequestPermission = onRequestPermission,
    onRequestAllFilesAccess = onRequestAllFilesAccess,
    onOpenVideo = onOpenVideo,
)

/** 门用的最小视频库项：只填行内会渲染的字段。 */
internal fun testLibraryVideo(
    id: Long,
    name: String,
    sizeBytes: Long = 0L,
    dateModifiedMs: Long = 0L,
    durationMs: Long = 0L,
    folderPath: String = "",
    width: Int = 1920,
    height: Int = 1080,
): LibraryVideo = LibraryVideo(
    id = id,
    uri = android.net.Uri.parse("content://media/external/video/media/$id"),
    displayName = name,
    durationMs = durationMs,
    sizeBytes = sizeBytes,
    dateModifiedMs = dateModifiedMs,
    folderPath = folderPath,
    width = width,
    height = height,
)

/**
 * 门用的一整包收藏回调（默认全是空实现）。理由同 [testLibraryCallbacks]：
 * 4 个 lambda 每条门各写一遍会把「这条门关心哪个回调」淹没。
 */
internal fun testFavoriteCallbacks(
    onAddFolder: (String, Long?) -> Long = { _, _ -> 0L },
    onMove: (Set<Long>, Long?) -> Unit = { _, _ -> },
    onDelete: (Set<Long>) -> Unit = {},
    onOpenVideo: (LibraryVideo, List<LibraryVideo>) -> Unit = { _, _ -> },
    onRelocate: (Long, String, String) -> Unit = { _, _, _ -> },
): FavoriteCallbacks = FavoriteCallbacks(
    onAddFolder = onAddFolder,
    onMove = onMove,
    onDelete = onDelete,
    onOpenVideo = onOpenVideo,
    onRelocate = onRelocate,
)

/** 门用的最小收藏项。 */
internal fun testFavoriteItem(
    id: Long,
    title: String,
    kind: FavoriteKind = FavoriteKind.VIDEO,
    targetKey: String = "",
    parentId: Long? = null,
    addedAtMs: Long = 0L,
): FavoriteItem = FavoriteItem(
    id = id,
    parentId = parentId,
    kind = kind,
    targetKey = targetKey,
    title = title,
    addedAtMs = addedAtMs,
)
