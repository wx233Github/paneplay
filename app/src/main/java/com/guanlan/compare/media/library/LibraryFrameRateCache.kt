package com.guanlan.compare.media.library

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 视频库列表的**帧率**缓存（进程级）。
 *
 * ## 为什么需要它
 * `MediaStore` 里唯一与帧率有关的列是 `CAPTURE_FRAMERATE`，而它**通常只有相机录像才有** ——
 * 绝大多数下载/压制片拿不到。要显示帧率只能读容器头（`MediaFormat.KEY_FRAME_RATE`），
 * 那是「打开文件 + 解析轨道表」级别的开销，不能对几百行逐行做。
 *
 * ## 挡法（与缩略图同一套）
 * ① 结果进本缓存（**同一 URI 只付一次**）；② 读取在 `Dispatchers.IO`；③ 列表是 `LazyColumn`，
 * 只有**可见行**会触发读取（行组合时才跑 `produceState`）。
 *
 * ## 为什么不用 `LruCache`
 * 需要记住**「问过了、读不出来」**这一态（否则每个读不出的文件每次滚回来都要再开一次容器）。
 * `LruCache` 不收 null 值，硬塞哨兵值会把「有值」与「没有」两态混在一个类型里；
 * 这里用访问序 `LinkedHashMap` + `Float?` 值 + `contains` 判定，语义直白。
 */
internal object LibraryFrameRateCache {
    /** 上限与 `LibraryVideoCachePolicy.LIMIT` 同量级：进程内只需要覆盖一屏多一点。 */
    internal const val LIMIT = 2_000

    /** 访问序（第三个参数 `accessOrder = true`）：滚回去的最近行不会被先淘汰。 */
    private val values = object : LinkedHashMap<String, Float?>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Float?>): Boolean =
            size > LIMIT
    }

    /** 是否**已经问过**这个 URI（包括问过但读不出来 —— 那也是一种答案）。 */
    @Synchronized
    fun contains(key: String): Boolean = values.containsKey(key)

    /** 已缓存的帧率；`null` 表示「问过了，读不出来」。未问过时调用方应先 [contains]。 */
    @Synchronized
    fun get(key: String): Float? = values[key]

    @Synchronized
    fun put(key: String, frameRate: Float?) {
        values[key] = frameRate
    }

    /** 只给门用：门之间要能互相隔离。 */
    @Synchronized
    fun clear() {
        values.clear()
    }

    /** 只给门用：断言淘汰真的发生了。 */
    @Synchronized
    fun size(): Int = values.size
}

/**
 * 读一条设备视频的帧率：内存缓存 → 容器头 `KEY_FRAME_RATE` → null。
 *
 * **失败一律返回 null**（调用方据此不显示这一项），且失败也进缓存 —— 与缩略图同一口径：
 * 列表不能因为某个文件读不出来就反复重试它。
 *
 * @param filePath 该行在文件系统上的绝对路径（`LibraryVideo.filePath`）。为 null 时按 URI 取；
 *   content URI 与 `file:` URI 都能读。
 */
internal suspend fun loadLibraryFrameRate(
    context: Context,
    uri: Uri,
    filePath: String? = null,
): Float? =
    withContext(Dispatchers.IO) {
        val key = uri.toString()
        if (LibraryFrameRateCache.contains(key)) return@withContext LibraryFrameRateCache.get(key)
        val frameRate = readFrameRate(context, uri, filePath)
        LibraryFrameRateCache.put(key, frameRate)
        frameRate
    }

/**
 * 从容器头读帧率。`KEY_FRAME_RATE` 可能是 `Integer` 也可能是 `Float`（不同封装/设备不一致），
 * 故用 `getNumber` 而不是 `getInteger` —— 后者遇到 Float 会抛 `ClassCastException`，
 * 而我们的 catch 会把它当成「读不出来」，静默丢掉一个本来能拿到的读数。
 */
private fun readFrameRate(context: Context, uri: Uri, filePath: String?): Float? {
    val extractor = MediaExtractor()
    return try {
        val direct = filePath?.takeIf { it.isNotBlank() }
        when {
            direct != null -> extractor.setDataSource(direct)
            uri.scheme == "file" -> extractor.setDataSource(uri.path.orEmpty())
            else -> extractor.setDataSource(context, uri, null)
        }
        var frameRate: Float? = null
        for (index in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(index)
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            if (!mime.startsWith("video/")) continue
            frameRate = format.getNumber(MediaFormat.KEY_FRAME_RATE)?.toFloat()?.takeIf { it > 0f }
            break
        }
        frameRate
    } catch (t: Throwable) {
        // 读不出来就是读不出来（容器坏、无权限、轨道没写帧率）：不抛、不重试
        null
    } finally {
        runCatching { extractor.release() }
    }
}
