package com.guanlan.compare.feature.home

import com.guanlan.compare.media.library.LibraryFolderPath
import com.guanlan.compare.media.library.LibraryVideo
import com.guanlan.compare.ui.format.DisplayFormat

/**
 * 列表行的副标题 = 按**用户开的显示项**拼出来的那串小字。
 *
 * 纯函数（可门）：不碰 Compose、不查库，进度由调用方从最近播放记录里取好传进来。
 *
 * 拼接顺序固定（不随集合的迭代顺序变），否则同一设置在不同机型上会排出不同的副标题 —— 
 * `Set` 的迭代顺序是插入序，而插入序取决于用户点开关的先后。
 *
 * 全为空（用户把副标题相关的项全关了）时返回 `null`，调用方据此**整行不画**，
 * 而不是画一行空的 `Text`（空 Text 会占一行高度，行高忽高忽低）。
 *
 * @param progressMs 最近播放位置；`null` 或 ≤0 表示没看过，此时 [LibraryDisplayField.PROGRESS] 不出一项。
 * @param frameRate 帧率；`null` = 读不到，此时 [LibraryDisplayField.FRAME_RATE] 不出一项
 *   （与「播放进度」同一口径：拿不到的数据不出空位）。
 */
internal fun libraryRowSubtitle(
    video: LibraryVideo,
    fields: Set<LibraryDisplayField>,
    progressMs: Long? = null,
    frameRate: Float? = null,
): String? {
    val parts = buildList {
        if (LibraryDisplayField.SIZE in fields) DisplayFormat.size(video.sizeBytes)?.let(::add)
        if (LibraryDisplayField.DATE in fields) DisplayFormat.date(video.dateModifiedMs)?.let(::add)
        // 帧率紧跟日期：用户给的示例就是「292.3MB · 2026/9/25 · 24fps」
        if (LibraryDisplayField.FRAME_RATE in fields) frameRateText(frameRate)?.let(::add)
        if (LibraryDisplayField.EXTENSION in fields) extensionOf(video.displayName)?.let(::add)
        if (LibraryDisplayField.RESOLUTION in fields && video.width > 0 && video.height > 0) {
            add("${video.width}×${video.height}")
        }
        if (LibraryDisplayField.PATH in fields) {
            add(video.folderPath.ifEmpty { LibraryFolderPath.ROOT_NAME })
        }
        if (LibraryDisplayField.PROGRESS in fields) progressText(progressMs, video.durationMs)?.let(::add)
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

/**
 * 帧率文案：`24fps` / `29.97fps` / `23.98fps`。读不到（null、≤0、非有限值）返回 null → 不出这一项。
 *
 * 判据：保留两位小数，**只去掉末尾的 0**（24.000 → `24fps`、29.970 → `29.97fps`、
 * 23.976 → `23.98fps`）。刻意**不把 23.976 抹成 24**：补帧/超分判读时「这片是不是整 24」
 * 本身是信息，抹平了就分不出 23.976 与 24.000 两条路。小数点固定用 `.`（不随系统区域变逗号）。
 */
internal fun frameRateText(frameRate: Float?): String? {
    if (frameRate == null || !frameRate.isFinite() || frameRate <= 0f) return null
    val text = String.format(java.util.Locale.US, "%.2f", frameRate).trimEnd('0').trimEnd('.')
    return "${text}fps"
}

/** 「已看 mm:ss / mm:ss」；缺时长时只报「已看 mm:ss」。 */
private fun progressText(progressMs: Long?, durationMs: Long): String? {
    if (progressMs == null || progressMs <= 0L) return null
    val seen = DisplayFormat.duration(progressMs) ?: return null
    val total = DisplayFormat.duration(durationMs)
    return if (total == null) "已看 $seen" else "已看 $seen / $total"
}

/** 扩展名大写（`movie.mp4` → `MP4`）。无扩展名（没有点、或以点结尾）时返回 null。 */
private fun extensionOf(displayName: String): String? {
    val dot = displayName.lastIndexOf('.')
    if (dot <= 0 || dot == displayName.lastIndex) return null
    return displayName.substring(dot + 1).uppercase()
}
