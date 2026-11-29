package com.guanlan.compare.media.library

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.guanlan.compare.diagnostics.RuntimeLog
import java.util.concurrent.ConcurrentHashMap

/**
 * 时长的**兜底读数**（2026-11-14 用户报障：视频库里有两条录屏显示不出时长）。
 *
 * 列表的时长只来自 MediaStore 的 `DURATION` 列（[VideoLibraryQuery]）与文件系统扫描
 * （[VolumeScanner] 刻意写 0）—— 系统的行没写这一列时，界面就完全没有时长角标。
 * 这里对这类行补一次 `MediaMetadataRetriever` 读取：
 *
 * - 每支只试一次（成功则缓存，失败也记进 [attempts]），避免滚动时反复花几十毫秒；
 * - 只对**读不到**的行调用（调用点在行的组合里），正常视频零开销；
 * - 读不到就保持 0：界面继续不画角标，「不知道」不编成「0:00」。
 */
internal object DurationBackfill {

    private val cache = ConcurrentHashMap<String, Long>()
    private val attempts = ConcurrentHashMap.newKeySet<String>()

    /** 已读到的值（读不到为 0）。纯内存查询，可在组合期调用。 */
    fun peek(uriKey: String): Long = cache[uriKey] ?: 0L

    /**
     * 读一次时长。
     *
     * 阻塞调用（几十毫秒量级），必须在后台线程；同一支在本进程内只会真正读一次。
     *
     * @return 毫秒；读不到返回 0
     */
    fun read(context: Context, uri: Uri, filePath: String? = null): Long {
        val key = uri.toString()
        cache[key]?.let { return it }
        if (!attempts.add(key)) return 0L
        val value = runCatching {
            MediaMetadataRetriever().use { retriever ->
                val direct = filePath?.takeIf { it.isNotBlank() }
                if (direct != null) retriever.setDataSource(direct) else retriever.setDataSource(context, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
            }
        }.getOrDefault(0L).coerceAtLeast(0L)
        if (value > 0L) cache[key] = value
        // 读不到也要留读数：用户下次说"还是没有时长"时，日志能说明是没读到还是没走到这里
        RuntimeLog.log("lib:duration seg=${uri.lastPathSegment} ms=$value")
        return value
    }

    /** 测试用：清空记忆（正式代码不调用）。 */
    internal fun clearForTest() {
        cache.clear()
        attempts.clear()
    }
}
