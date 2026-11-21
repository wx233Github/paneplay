package com.guanlan.compare.media.library

import com.guanlan.compare.media.VideoContainerMime
import java.io.File

/**
 * 视频准入：一条「这个文件 / 这条记录要不要收进媒体库」的**唯一判定处**（评审候选 8）。
 *
 * 三个来源都走这里，免得同一规则在多处各写一遍后漂移：
 * - 文件系统扫描（[VolumeScanner]）；
 * - MediaStore 可见行（`Video.Media`）；
 * - MediaStore 隐藏行（`Files` + `media_type=0`）。
 *
 * 纯函数、无 Context，可直接 JVM 单测。隐藏项 / 目录策略（`.nomedia`、点开头目录）不在这里，
 * 属扫描器的目录级开关，由调用方先行处理。
 */
internal object VideoAdmission {
    private val TRASH_DIR_MARKERS = listOf("/.mediatrash/", "/.trash/", "/.recycle/")

    /**
     * 回收站 / 写入残留：文件名以 `.trashed-` / `.pending-` 开头，或位于回收站目录。
     * 这类文件扩展名仍是视频、文件也还在，靠 [File.exists] 判不出来，必须按形态判掉。
     */
    fun isTrashArtifact(name: String, filePath: String?): Boolean {
        val effective = filePath?.substringAfterLast('/') ?: name
        if (effective.startsWith(".trashed-") || effective.startsWith(".pending-")) return true
        if (filePath != null) {
            val lowerPath = filePath.lowercase()
            for (marker in TRASH_DIR_MARKERS) if (lowerPath.contains(marker)) return true
        }
        return false
    }

    /** 扩展名对应的容器是否为已知视频类型（不含内容校验）。 */
    fun isKnownVideoName(name: String): Boolean =
        VideoContainerMime.fromFileName(name) != null

    /**
     * 容器内容复核：`.ts/.m2ts/.mts` 只看扩展名会把 TypeScript 源码 / 文本误当视频，
     * 故 TS 家族必须文件头确认真 MPEG-TS 才保留；无路径或读不到（IO / 权限）时**保留**，
     * 不能因为读不到就把真 `.ts` 删了（评审 P2-3）。
     */
    fun isRealContainer(name: String, filePath: String?): Boolean {
        val mime = VideoContainerMime.fromFileName(name) ?: return true
        if (mime != VideoContainerMime.MPEG_TS) return true
        val path = filePath ?: return true
        return MpegTsSniffer.sniff(File(path)) != MpegTsSniffer.Verdict.NOT_TS
    }

    /** 收进库的完整准入：非残留 + 已知容器 + 真容器。 */
    fun admits(name: String, filePath: String?): Boolean {
        if (isTrashArtifact(name, filePath)) return false
        if (!isKnownVideoName(name)) return false
        return isRealContainer(name, filePath)
    }
}
