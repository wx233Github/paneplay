package com.guanlan.compare.ui.format

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 视频库列表行的读数格式化。**全部是纯函数**（无 Android 依赖），门 `DisplayFormatTest` 直接判。
 *
 * 形态照用户给的视频列表截图：行内只有「时长角标 + 名称 + 体积 · 日期」三样读数，
 * 不做分辨率/编码/码率（那些是对比页的判据，列表里只会把一行挤成两行）。
 */
internal object DisplayFormat {

    /**
     * 时长角标：`mm:ss`，满一小时用 `h:mm:ss`（截图形态 `26:02`）。
     *
     * 读不出时长（系统没索引到，值为 0）时返回 null —— 画一个 `0:00` 是**假读数**，
     * 用户会以为视频是空的；宁可这条不画角标。
     */
    fun duration(durationMs: Long): String? {
        if (durationMs <= 0L) return null
        val totalSeconds = durationMs / 1_000L
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }

    /**
     * 体积：`1018.1MB` 形态（与 `VideoMetadataLabel.formatBitrate` 的 MB 一位小数同读法）。
     *
     * 用 1024 进制（GB/MB/KB）而不是 1000：文件管理器与系统设置都按 1024 显示，
     * 用 1000 会让同一个文件在两处读数不同，用户会以为是别的东西。
     */
    fun size(sizeBytes: Long): String? = when {
        sizeBytes <= 0L -> null
        sizeBytes >= 1_073_741_824L -> "%.1fGB".format(sizeBytes / 1_073_741_824.0)
        sizeBytes >= 1_048_576L -> "%.1fMB".format(sizeBytes / 1_048_576.0)
        sizeBytes >= 1_024L -> "%.0fKB".format(sizeBytes / 1_024.0)
        else -> "${sizeBytes}B"
    }

    /** 日期：`yyyy/M/d`（截图形态 `2024/3/16`）。取不到时返回 null。 */
    fun date(dateModifiedMs: Long): String? = if (dateModifiedMs <= 0L) {
        null
    } else {
        SimpleDateFormat("yyyy/M/d", Locale.getDefault()).format(Date(dateModifiedMs))
    }

    /** 行副标题 = `体积 · 日期`；两项都缺时返回 null（整行只剩名称，不留空行占位）。 */
    fun subtitle(sizeBytes: Long, dateModifiedMs: Long): String? =
        listOfNotNull(size(sizeBytes), date(dateModifiedMs))
            .takeIf { it.isNotEmpty() }
            ?.joinToString(" · ")
}
