package com.guanlan.compare.media.library

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.guanlan.compare.diagnostics.RuntimeLog
import java.util.concurrent.ConcurrentHashMap

/**
 * 分辨率的兜底读数（2026-11-23 用户报：隐藏目录行只显示体积，而媒体信息页有分辨率/时长）。
 *
 * 与 [DurationBackfill] 同一套思路：隐藏行（MediaStore.Files，media_type=NONE）常缺
 * `WIDTH`/`HEIGHT` 列，列表副标题因此画不出分辨率。这里按 **filePath 优先** 用
 * [MediaMetadataRetriever] 直读一次（内容 Uri 常被系统解析器拒），每支只试一次并缓存。
 *
 * 隐藏行与普通行因此走同一份口径：分辨率在副标题、时长在缩略图角标。
 */
internal object ResolutionBackfill {

    private val cache = ConcurrentHashMap<String, Pair<Int, Int>>()
    private val attempts = ConcurrentHashMap.newKeySet<String>()

    /** 已读到的分辨率；没读过/读不到为 null。纯内存查询，可在组合期调用。 */
    fun peek(uriKey: String): Pair<Int, Int>? = cache[uriKey]

    /**
     * 读一次分辨率。阻塞调用（几十毫秒量级），必须在后台线程；同一支本进程只真正读一次。
     *
     * @return 宽×高（已按旋转交换成竖向即 width<height 的自然显示尺寸）；读不到返回 null
     */
    fun read(context: Context, uri: Uri, filePath: String? = null): Pair<Int, Int>? {
        val key = uri.toString()
        cache[key]?.let { return it }
        if (!attempts.add(key)) return null
        val value = runCatching {
            MediaMetadataRetriever().use { retriever ->
                val direct = filePath?.takeIf { it.isNotBlank() }
                if (direct != null) retriever.setDataSource(direct) else retriever.setDataSource(context, uri)
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 0
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 0
                if (w <= 0 || h <= 0) return@use null
                val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull() ?: 0
                if (rotation == 90 || rotation == 270) h to w else w to h
            }
        }.getOrNull()
        if (value != null) cache[key] = value
        RuntimeLog.log("lib:resolution seg=${uri.lastPathSegment} res=$value")
        return value
    }

    /** 测试用：清空记忆（正式代码不调用）。 */
    internal fun clearForTest() {
        cache.clear()
        attempts.clear()
    }
}
