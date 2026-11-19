package com.guanlan.compare.media.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import android.util.Size
import com.guanlan.compare.media.VideoThumbnailReader
import com.guanlan.compare.media.thumb.ThumbnailDiskCache
import com.guanlan.compare.media.thumb.ThumbnailFrameSelection
import com.guanlan.compare.media.thumb.ThumbnailProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.io.File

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
 * 抓帧档（`VideoThumbnailReader`，跨进程）在**全进程内串行**。
 *
 * 抓帧要起解码器 + GL 上下文（还有 :thumb 进程一次往返，超时 [ThumbnailProtocol.GRAB_TIMEOUT_MS] = 8s），
 * 比前两档贵两个数量级。几百行的列表若并发抓帧，几个解码器同时抢显存会把列表本身拖慢，
 * 所以一次只放一路：拿不到规格的行就继续显示占位，轮到它时出图。
 */
private val grabGate = Semaphore(1)

/**
 * 抓帧失败的**过期时间**：失败过的 URI 在这段时间内不再重试。
 *
 * 为什么需要：`loadThumbnail` / 内嵌封面失败的片子（录屏类最常见）会在每次滚动经过视口时
 * 再付一次 8 秒超时的代价。用户 2026-11-15 报「刷新点了没用」，那次把「失败即用不再试」
 * 做成了永久熔断 —— 切到历史页抓过一次后回视频库就出图了，正是这个坑的旁证。
 *
 * 到期后允许再试一次：文件可能刚被别的 App 写完、或 :thumb 进程刚被回收。
 */
private const val GRAB_FAILURE_TTL_MS = ThumbnailProtocol.FAILURE_WINDOW_MS

private val grabFailedAt = ConcurrentHashMap<String, Long>()

private fun grabAllowed(key: String): Boolean {
    val at = grabFailedAt[key] ?: return true
    if (System.currentTimeMillis() - at < GRAB_FAILURE_TTL_MS) return false
    grabFailedAt.remove(key)
    return true
}

/**
 * 读一条设备视频的缩略图。链路：内存缓存 → **内嵌封面** → 系统媒体库 `loadThumbnail`
 * → 跨进程抓帧 → null。**失败一律返回 null**，调用方画占位（不崩、不拖慢列表）。
 *
 * ## 为什么要四档（用户 2026-11-15：「刷新图标按了没用，切到历史页缩略图就出来了」）
 * 前两档都不认「录屏这类既没有内嵌封面、系统媒体库又给不出缩略图」的文件 —— 那一类行原先
 * 永远是占位图，而历史页能出图是因为它多走了一档抓帧。现在把抓帧并进本函数：**同一个入口、
 * 逐档降级**，列表与历史页不再各走一套链路（两条路不一致就是当初"点刷新没反应"的根因）。
 *
 * 抓帧档的代价由三层挡着：①结果进 [LibraryThumbnailCache]（同一 URI 只付一次）；
 * ②[grabGate] 全进程串行，一次只抓一路；③[grabFailedAt] 失败后 60s 内不再试。
 * 加上列表本身是 `LazyColumn`（只对可见行取图），滚动时不会堆起一串抓帧。
 *
 * ## 其它既有约定（别丢）
 * 键用 URI 字符串而不是 `LibraryVideo.id`：列表项同时来自 `MediaStore.Video` 与 `MediaStore.Files`
 * 两张表，URI 才带得出来源集合（可见行与隐藏行同 id 时 id 会撞）。
 *
 * 内嵌封面这一档专治「`loadThumbnail` 只认能提供缩略图的 content URI」：文件系统那一路
 * （`VolumeScanner` 产出的行、`.nomedia`/点开头目录里的行）用 `Uri.fromFile`，对它必然失败。
 * 顺序是**内嵌封面优先、系统缩略图兜底**（2026-10-14 用户拍板「甲」）：
 * `loadThumbnail` 给的是某一帧，内嵌封面是作者给的「这张视频长这样」。
 *
 * @param filePath 该行在文件系统上的绝对路径（`LibraryVideo.filePath`）。为 null 时按 URI 取；
 *   content URI 与 `file:` URI 都能读。
 */
internal suspend fun loadLibraryThumbnail(
    context: Context,
    uri: Uri,
    filePath: String? = null,
    /**
     * 前两档的实现。默认是真读（系统缩略图 / 内嵌封面）；只有单测会传假实现 —— 它们是
     * "第几档先试、失败了降哪一档"这条**顺序**的唯一被测对象，真实现要么要系统媒体库、
     * 要么要解码器，都不适合在 JVM 里造。
     */
    artworkTier: suspend () -> Bitmap? = { readEmbeddedArtwork(context, uri, filePath) },
    systemTier: suspend () -> Bitmap? = { systemThumbnail(context, uri) },
    /** 第三档（跨进程抓帧）。同上，单测替换。 */
    grabTier: suspend () -> Bitmap? = { runCatching { VideoThumbnailReader.read(context, uri) }.getOrNull() },
): Bitmap? =
    withContext(Dispatchers.IO) {
        val key = uri.toString()
        LibraryThumbnailCache.get(key)?.let { return@withContext it }
        // 全档磁盘缓存：便宜档（内嵌封面 / 系统缩略图）以前只进内存、冷启动全丢。先查盘，让任何
        // 档拿到的图都能跨启动复用。指纹取不到（provider 不返回 size）= 内容可能变过，跳过缓存
        // （宁可每次重读，也不能用不可靠的键长期显示错图）。
        val fingerprint = runCatching { ThumbnailDiskCache.fingerprint(context, uri) }.getOrNull()
        if (fingerprint != null) {
            ThumbnailDiskCache.read(context, uri, fingerprint)?.let {
                LibraryThumbnailCache.put(key, it)
                return@withContext it
            }
        }
        // 纯黑帧先留着当兜底、但**不算成功**：继续往下一档走，抓帧那一档会去挑更亮的帧。
        // 2026-11-16 用户报「缩略图以前纯黑的会被跳过，现在又出黑图了」—— 跳过逻辑一直只在
        // 抓帧档里（ThumbnailFrameSelection），而前两档（内嵌封面 / 系统 loadThumbnail）拿到
        // 黑帧就直接进缓存了，抓帧根本没轮到。
        var blackFallback: Bitmap? = null
        suspend fun keep(b: Bitmap?): Bitmap? {
            if (b == null) return null
            if (!isNearlyBlack(b)) return b
            if (blackFallback == null) blackFallback = b
            return null
        }
        // 封面优先（用户拍板「甲」）：带 cover art 的片子显示封面，没有才退回系统缩略图
        val cheap = keep(artworkTier()) ?: keep(systemTier())
        if (cheap != null) {
            LibraryThumbnailCache.put(key, cheap)
            if (fingerprint != null) persistCheapBitmap(context, uri, fingerprint, cheap)
            return@withContext cheap
        }
        val grabbed = if (!grabAllowed(key)) {
            null
        } else {
            grabGate.withPermit {
                // 双检：排队期间同一 URI 可能已经被别的行填好缓存
                LibraryThumbnailCache.get(key) ?: run {
                    val g = grabTier()
                    if (g != null && isNearlyBlack(g)) {
                        if (blackFallback == null) blackFallback = g
                        null
                    } else {
                        g
                    }
                }
            }
        }
        if (grabbed == null) {
            grabFailedAt[key] = System.currentTimeMillis()
        } else {
            grabFailedAt.remove(key)
        }
        // 全档都只有黑帧时，给黑图而不是空占位：黑图至少告诉你「这行有片子、只是画面黑」，
        // 空占位与「读不到」长得一模一样。缓存它 —— 再跑一遍链路拿到的还是同一张黑图，
        // 只会白白再付一次 8 秒超时。
        val result = grabbed ?: blackFallback
        if (result != null) LibraryThumbnailCache.put(key, result)
        result
    }

/** 便宜档出图后落盘（跨启动复用）。失败静默 —— 缓存是尽力而为，不能因为它影响出图。 */
private fun persistCheapBitmap(context: Context, uri: Uri, fingerprint: String, bitmap: Bitmap) {
    runCatching {
        val tmp = File.createTempFile("thumb-cheap", ".jpg", context.cacheDir)
        tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, ThumbnailProtocol.JPEG_QUALITY, it) }
        ThumbnailDiskCache.store(context, uri, fingerprint, tmp)
        tmp.delete()
    }
}

/** 第 2 档：系统媒体库缩略图（`binder` 一次调用）。失败一律返回 null。 */
private fun systemThumbnail(context: Context, uri: Uri): Bitmap? = runCatching {
    context.contentResolver.loadThumbnail(uri, Size(THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT), null)
}.getOrNull()

/**
 * 判一帧是不是「接近全黑」。
 *
 * 阈值与 [com.guanlan.compare.media.thumb.ThumbnailFrameSelection.BLACK_LUMINANCE_THRESHOLD] 同一份语义：
 * 只把「接近全黑」当无效，夜间/暗调画面不会被误判。
 *
 * 按最多 8×8 的格点采样再算平均：几百行的列表若每行读全幅像素，光这一项就能吃掉几毫秒 × 行数。
 * 全黑场在任何格点上都是全黑，判据不受影响。
 */
private fun isNearlyBlack(bitmap: Bitmap): Boolean {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return false
    val stepX = (w / 8).coerceAtLeast(1)
    val stepY = (h / 8).coerceAtLeast(1)
    val pixels = IntArray(64)
    var n = 0
    var y = 0
    while (y < h && n < pixels.size) {
        var x = 0
        while (x < w && n < pixels.size) {
            pixels[n++] = bitmap.getPixel(x, y)
            x += stepX
        }
        y += stepY
    }
    if (n == 0) return false
    return ThumbnailFrameSelection.averageLuminance(pixels.copyOf(n)) <
        ThumbnailFrameSelection.BLACK_LUMINANCE_THRESHOLD
}

/** 单测用：清掉「失败后 60s 内不再试」的记忆，免得同一进程里的用例互相影响。 */
internal fun clearGrabFailuresForTest() {
    grabFailedAt.clear()
}

/**
 * 一条视频的缩略图（历史页等入口用）。
 *
 * 2026-11-15 起它只是 [loadLibraryThumbnail] 的别名：抓帧那一档已经并进那条链路里
 * （列表与历史页各走一套，正是当初「列表点刷新没反应、切到历史页却有图」的根因）。
 * 保留这个名字是因为调用点还有几处，且语义确实是"给我这条视频的图"。
 */
internal suspend fun loadVideoThumbnail(context: Context, uri: Uri): Bitmap? =
    loadLibraryThumbnail(context, uri)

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
 * 请求尺寸。**三档统一到 [ThumbnailProtocol.TARGET_WIDTH]**。
 *
 * 2026-11-17 用户报「同视频不同分辨率缩略图不一样，都不在一个画面上的」：原先系统档请求 256、
 * 内嵌封面按 `embeddedArtworkSampleSize` 抽到 ≥256 不封顶、抓帧档按 512 缩放 —— 三套尺寸配
 * `ContentScale.Crop`，同一支片子在不同入口会裁出不同构图。尺寸只留这一处真源；
 * 改它必须连带递增 [ThumbnailProtocol.CACHE_ALGORITHM_VERSION]，否则旧尺寸的图继续命中。
 */
private const val THUMBNAIL_WIDTH = ThumbnailProtocol.TARGET_WIDTH
private const val THUMBNAIL_HEIGHT = ThumbnailProtocol.TARGET_WIDTH
