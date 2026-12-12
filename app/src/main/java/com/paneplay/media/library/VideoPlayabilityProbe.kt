package com.paneplay.media.library

import android.media.MediaMetadataRetriever
import com.paneplay.diagnostics.RuntimeLog
import com.paneplay.media.VideoContainerMime
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * 文件系统扫描的**内容复核**：扩展名像视频、但容器损坏 / 没有视频轨的文件不能进库
 * （用户 2026-12-12 报：这类文件在库里点开不能播，媒体信息也读不到）。
 *
 * 为什么不用「MediaStore 有没有索引」代替：只有拿到「所有文件访问」才走文件系统扫描，
 * 补的正是 MediaStore 结构上看不到的文件；系统没索引的文件，也就没有系统替我们验过。
 *
 * 读法与 AOSP 一致，**判定不同**（`MediaProvider/scan/ModernMediaScanner.scanItemVideo` 已核实）：
 * 它同样逐文件 `MediaMetadataRetriever` + `FileInputStream.getFD()`，但读失败只
 * `logTroubleScanning` 记一条日志、**照样建行** —— 所以系统库里本来就存在「没有媒体信息」的行，
 * 用户看到的那几条多半就是从 MediaStore 来的。系统库是全局索引、宁滥勿缺；
 * 我们是**播放选择器**，列出来就是要能播，故读不出来即剔除。
 *
 * 判据：
 * - `METADATA_KEY_HAS_VIDEO == "yes"`，或宽高至少一项 > 0 —— 有视频轨才算视频；
 * - 读不出来（`setDataSource` 抛异常 = 容器损坏 / 不认识的格式）→ **不收**。
 *
 * `.ts/.m2ts/.mts` 家族跳过本复核：它们已由 [MpegTsSniffer] 做过头校验，而 MMR 对部分
 * MPEG-TS 变体支持不稳，再验一次会把真视频误杀（`VideoAdmission` 的既有取舍同款）。
 *
 * 结果按「路径 + 大小 + 修改时间」缓存：扫描是每次刷新的热路径，不能每轮都重开一遍文件。
 */
internal object VideoPlayabilityProbe {
    /** 缓存上限；超了就整体清空（条目很小，重建成本远低于逐个淘汰的复杂度）。 */
    private const val CacheLimit = 4096

    private data class Key(
        val path: String,
        val size: Long,
        val modified: Long
    )

    private val cache = ConcurrentHashMap<Key, Boolean>()

    fun isPlayable(file: File): Boolean {
        val name = file.name
        // TS 家族由文件头嗅探负责，这里不重复判定（见类注释）。
        if (VideoContainerMime.fromFileName(name) == VideoContainerMime.MPEG_TS) return true
        val key = Key(
            path = file.absolutePath,
            size = runCatching { file.length() }.getOrDefault(0L),
            modified = runCatching { file.lastModified() }.getOrDefault(0L),
        )
        cache[key]?.let { return it }
        val verdict = probe(file)
        if (cache.size >= CacheLimit) cache.clear()
        cache[key] = verdict
        return verdict
    }

    /** 只读文件头与元数据块，不解码帧；用 fd 而不是路径，避免文件名里的 `#` 被当 fragment。 */
    private fun probe(file: File): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            FileInputStream(file).use { stream ->
                retriever.setDataSource(stream.fd)
            }
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            hasVideo || width > 0 || height > 0
        } catch (t: Throwable) {
            // 损坏容器、截断下载、伪装成视频的其它格式都会走到这里。
            RuntimeLog.log("lib:probe-drop name=${file.name} ex=${t.javaClass.simpleName}")
            false
        } finally {
            runCatching { retriever.release() }
        }
    }
}
