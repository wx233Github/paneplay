package com.guanlan.compare.media.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import android.util.Size
import com.guanlan.compare.media.VideoThumbnailReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 视频库列表的缩略图缓存（进程级）。
 *
 * ## 为什么不复用首页那份 [com.guanlan.compare.feature.home.ThumbnailCache]
 * 两者取图的**代价差两个数量级**：
 * - 首页会话行那份走跨进程 `ThumbnailService` 抓帧（GL + 解码器 + 磁盘缓存，为 SAF URI 兜底）；
 * - 视频库的行数可能是几百条，必须走系统媒体库的 `ContentResolver.loadThumbnail`（系统侧已缓存缩略图，
 *   一次 binder 调用，API 29+ 可用 = 本项目 minSdk 29 全覆盖）。
 *
 * 共用一个 LruCache 会互相挤掉（首页 20 条会话 vs 视频库几百条），且无法分辨是哪一类在涨。
 * 分家的代价是**内存归因必须求和**：`MainActivityExport.memoryAttributionLine` 的 `thumb=` 读数
 * 已把两者相加，新增第三类位图缓存时必须一并计入，否则归因失真。
 */
internal object LibraryThumbnailCache : LruCache<String, Bitmap>(64) {
    /** 当前占用（字节）。逐键取值相加，与首页那份同法。 */
    fun byteCount(): Long {
        var total = 0L
        for (key in snapshot().keys) total += get(key)?.allocationByteCount?.toLong() ?: 0L
        return total
    }
}

/**
 * 读一条设备视频的缩略图。链路：内存缓存 → 系统媒体库 `loadThumbnail` → **内嵌封面** → null。
 * **失败一律返回 null**，调用方画占位（不崩、不拖慢列表）。
 *
 * 键用 URI 字符串而不是 `LibraryVideo.id`：列表项同时来自 `MediaStore.Video` 与
 * `MediaStore.Files` 两张表，URI 才带得出来源集合（可见行与隐藏行同 id 时 id 会撞）。
 *
 * ## 为什么补「内嵌封面」这一档
 * `loadThumbnail` 只认**能提供缩略图的 content URI**。文件系统那一路（`VolumeScanner` 产出的行，
 * 以及 `.nomedia`/点开头目录里的行）用的是 `Uri.fromFile`，对它必然失败 —— 那些行原先**永远是占位图**。
 * 带内嵌封面的容器（内嵌 poster 的 mp4/mkv）在这一档能直接拿到一张高质量图。
 *
 * ## 顺序为什么是「系统缩略图在前、内嵌封面在后」
 * **顺序：内嵌封面优先，系统缩略图兜底**（2026-10-14 用户拍板「甲」）。
 *
 * 为什么改：系统缩略图（`loadThumbnail`，一次 binder 调用）对视频给的是**某一帧**，
 * 而内嵌封面是作者给的"这张视频长这样" —— 带封面的片子应当显示封面（第 36 条真机验证：
 * `testdata/cover-art-sample.mp4`，封面为纯品红）。
 *
 * 代价与挡法：内嵌封面要新建 `MediaMetadataRetriever`、打开文件、解析容器头，**比 binder 调用贵** ✗。
 * 挡法有三层：①结果进 `LibraryThumbnailCache`（同一 URI 只付一次）；②整个读取在 `Dispatchers.IO`；
 * ③列表是 `LazyColumn`，只对**可见行**取图。若真机上快速滑动仍见卡顿，下一步是加"**廉价探测**"：
 * 只对 MP4 家族扫容器头里有没有 `covr` 原子，有才走 MMR（纯函数可门）。
 *
 * @param filePath 该行在文件系统上的绝对路径（`LibraryVideo.filePath`）。为 null 时按 URI 取；
 *   content URI 与 `file:` URI 都能读。
 */
internal suspend fun loadLibraryThumbnail(
    context: Context,
    uri: Uri,
    filePath: String? = null,
): Bitmap? =
    withContext(Dispatchers.IO) {
        val key = uri.toString()
        LibraryThumbnailCache.get(key)?.let { return@withContext it }
        val system = runCatching {
            context.contentResolver.loadThumbnail(uri, Size(THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT), null)
        }.getOrNull()
        // 封面优先（用户拍板「甲」）：带 cover art 的片子显示封面，没有才退回系统缩略图
        val bitmap = readEmbeddedArtwork(context, uri, filePath) ?: system
        bitmap?.also { LibraryThumbnailCache.put(key, it) }
    }

/**
 * 一条视频的缩略图，**两条路兜底**：先 [loadLibraryThumbnail]（系统缩略图 / 内嵌封面），
 * 取不到再退回跨进程抓帧（`VideoThumbnailReader`）。
 *
 * 为什么必须两条路：本页与会话里可能混着两种 URI —— 从视频库点开的（MediaStore，
 * `loadThumbnail` 一次 binder 调用就够）和从「导入…」（SAF）进来的（系统媒体库不认识它）。
 * 只留一条路的话，总有一类永远显示占位图标。抓帧那一档的结果同样进 [LibraryThumbnailCache]，
 * 同一 URI 只付一次代价。
 *
 * 所有读取都在 `Dispatchers.IO`：列表滚动时只在可见行上跑。
 */
internal suspend fun loadVideoThumbnail(context: Context, uri: Uri): Bitmap? {
    loadLibraryThumbnail(context, uri)?.let { return it }
    return withContext(Dispatchers.IO) { VideoThumbnailReader.read(context, uri) }
        ?.also { LibraryThumbnailCache.put(uri.toString(), it) }
}

/**
 * 取容器内嵌封面（poster/cover）。失败一律返回 null。
 *
 * 先 `inJustDecodeBounds` **只量尺寸**、再按 [embeddedArtworkSampleSize] 抽样解码：内嵌封面常按
 * 原始分辨率存放（4K poster 不罕见），直接解码会在滚动时瞬时吃掉几十 MB —— 这是 OOM 的经典来源。
 */
private fun readEmbeddedArtwork(context: Context, uri: Uri, filePath: String?): Bitmap? = runCatching {
    MediaMetadataRetriever().use { retriever ->
        val direct = filePath?.takeIf { it.isNotBlank() }
        if (direct != null) {
            retriever.setDataSource(direct)
        } else if (uri.scheme == "file") {
            retriever.setDataSource(uri.path)
        } else {
            retriever.setDataSource(context, uri)
        }
        val bytes = retriever.embeddedPicture ?: return@use null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = embeddedArtworkSampleSize(bounds.outWidth, bounds.outHeight)
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }
}.getOrNull()

/**
 * `inSampleSize` 抽样倍数：取**最大的 2 的幂**，使抽样后的宽或高仍不小于 [target]。
 *
 * 纯函数，可门。`inSampleSize` 只在 2 的幂上有实际效果，故这里只回幂值。
 * 宽高非正（量尺寸失败）时回 1 —— 与「不抽样」同义。
 */
internal fun embeddedArtworkSampleSize(
    width: Int,
    height: Int,
    target: Int = THUMBNAIL_WIDTH,
): Int {
    if (width <= 0 || height <= 0) return 1
    var sample = 1
    while (width / (sample * 2) >= target || height / (sample * 2) >= target) sample *= 2
    return sample
}

/**
 * 请求尺寸。列表行缩略图最大约 108×62dp，xhdpi 下约 216×124px；
 * 取 256 的方形上界即可（`loadThumbnail` 会按短边等比缩，不会拉变形）。
 */
private const val THUMBNAIL_WIDTH = 256
private const val THUMBNAIL_HEIGHT = 256
