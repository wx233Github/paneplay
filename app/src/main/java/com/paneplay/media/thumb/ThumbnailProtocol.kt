package com.paneplay.media.thumb

import java.io.File

/**
 * 缩略图抓帧的**协议与纯逻辑**：进程间消息码、目标尺寸、像素重排、失败熔断。
 *
 * 拆出来的理由与 `media/` 下其他纯函数一致：本机没有 adb，真机验证一次要用户手动装包
 * 回传日志。下面这些判定写错**都不会抛异常**，只会让缩略图**花屏、倒置或干脆不出来**，
 * 靠肉眼发现成本极高 —— 必须能离线锁住。
 */
internal object ThumbnailProtocol {
    /** 缩略图最大宽度。抽帧在 GPU 侧就按这个尺寸渲染，不产生全尺寸中间物。 */
    const val TARGET_WIDTH = 512

    /**
     * **取帧算法版本**，参与磁盘缓存键。
     *
     * 改了任何影响「取哪一帧 / 怎么渲染」的逻辑，**必须把这个数字加一**。
     *
     * 为什么必需（2026-09-23 实测）：缓存键原先只有 `uri:文件指纹`，不含算法信息。于是修好
     * 「黑开头」的选帧逻辑后，**用户机器上已经缓存的黑色缩略图仍会命中**，看起来跟没修一样
     * （「2 没变化」的第二个原因）。文件指纹只在视频内容变化时变，而算法升级与视频无关。
     *
     * 版本号一变，所有旧缓存自然失效并重抓一次 —— 这正是我们要的语义。
     *
     * 历史：1 = 初版（固定取第 0 帧）；2 = 多候选点按亮度筛选 + `OPTION_CLOSEST`；
     * 3 = `BitmapParams` 强制 ARGB_8888；4 = 候选点扩到 12 秒 + GPU 路径改「按间隔多帧采样」；
     * 5 = MMR 改「关键帧探测 + 精取」两阶段 + GPU 加速播放；
     * 6 = 回退版本 5 的 MMR 两阶段（真机证伪：SYNC 探测与 CLOSEST 精取取到不同的帧 → 交付暗帧）；
     * 7 = MPEG-TS 直接跳过 MMR 探测（省约 2.2 秒必然白费的扫描）；
     * 8 = 缩略图尺寸统一到 [TARGET_WIDTH]（原系统档请求 256、抓帧档 512 两套并存，
     *     配 `ContentScale.Crop` 会裁出不同构图 —— 用户 2026-11-17 报「同视频不同分辨率
     *     缩略图不一样，都不在一个画面上的」）；
     * 9 = 新增 FFmpeg(MediaInfo) 抽帧档（解 10bit/TS/DV）、指纹退化到仍可缓存
     *     （用户 2026-11-18 报「4K 10bit 仍无缩略图、同片不同分辨率不一致、还是无缓存」）。
     *
     * **改完必须递增**：曾两次出现「改了取帧逻辑但忘了加一」，用户机器上的旧黑图继续命中，
     * 表现就是「修了跟没修一样」。**新增候选点、改采样策略、改渲染方式都算**。
     */
    const val CACHE_ALGORITHM_VERSION = 10

    /**
     * 熔断窗口：同一 URI 连续失败够 [FAILURE_LIMIT] 次后，只在这么长时间内短路。
     *
     * 为什么不是永久熔断：一次偶发失败（`:thumb` 进程正忙、解码器被占）会把这条视频**永久**
     * 钉在占位图上，只有重启应用才恢复 —— 2026-11-15 用户报「缩略图点了也没作用」的一半原因就在这。
     * 窗口到期自动再试一次；与 `LibraryThumbnailCache` 那层的抓帧 TTL 共用这个时长。
     */
    const val FAILURE_WINDOW_MS = 60_000L

    /** 抓一帧的总等待上限。超过即判失败，由调用方回落占位图。 */
    const val GRAB_TIMEOUT_MS = 8_000L

    /**
     * GPU 路径「等画面出现」的采样间隔（毫秒）。
     *
     * 为什么要有间隔：`glReadPixels` 在 4K 源上很贵，不能每帧都做。帧回调本身仍然**每帧都跑**
     * （必须调 `updateTexImage` 消费 BufferQueue，见 `GlFrameGrabber`），只是**读回**按此间隔节流。
     */
    const val SAMPLE_INTERVAL_MS = 400L

    /**
     * GPU 路径等待画面的总预算（毫秒），**从首帧到达算起**。
     *
     * 2026-09-23 真机读数：`Dolby OnOff.ts` 的开头是黑场，首帧 `lum=1`。片头黑场实测约 3~5 秒
     * （用户确认），故预算取 6 秒以越过它。上限受两个既有超时约束：客户端 [GRAB_TIMEOUT_MS]
     * （8s）与服务端「8s + 2s」，6 秒留出初始化与写盘余量。
     */
    const val SAMPLE_BUDGET_MS = 6_000L

    /** GPU 路径最多采样多少次（兜底，防高帧率下采样过密）。 */
    const val MAX_SAMPLES = 24

    /**
     * GPU 抓帧时的**播放倍速**。
     *
     * 为什么必须加速（2026-09-24 真机读数）：采样按**墙钟**推进，实时播放时
     * [SAMPLE_BUDGET_MS]（6s）只能覆盖约 6 秒内容，而杜比视界演示片的黑场长达**十余秒**
     * —— 6 秒预算**根本越不过去**。真机实证：`Dolby OnOff.ts` 采满 16 次、`chosen lum=5`，
     * 交出的仍是一张暗图（阈值是 16）。3 倍速让同样的墙钟预算覆盖约 18 秒内容。
     *
     * 取 3 而非更高：4K 杜比视界解码本身吃紧，倍速过高会因丢帧拖长实际推进时间，收益反降。
     */
    const val GRAB_PLAYBACK_SPEED = 3f

    /** 同一 URI 连续失败多少次后熔断（不再请求）。见 [ThumbnailFailureGuard]。 */
    const val FAILURE_LIMIT = 2

    /** Messenger 消息码：请求抓帧。 */
    const val MSG_GRAB = 1

    /** Messenger 消息码：抓帧结果（`Bundle`，键见下面三个常量）。 */
    const val MSG_RESULT = 2

    /** 结果键：是否成功。 */
    const val KEY_OK = "ok"

    /**
     * 请求键：要抓帧的视频 URI（字符串形式）。
     *
     * 两侧**只准**引用这一个常量。曾经客户端与服务端各写一份 `private const val KEY_URI = "uri"`，
     * 任一侧改了字面量，另一侧拿到的是 null —— 表现是「缩略图全都不出来」，
     * 而编译、单测、日志全都正常。
     */
    const val KEY_URI = "uri"

    /** 结果键：成功时是 `cacheDir` 下 JPEG 的绝对路径；失败时是错误描述。 */
    const val KEY_PAYLOAD = "payload"

    /**
     * 服务端比客户端多留的退出时间（毫秒）。
     *
     * 客户端在 [GRAB_TIMEOUT_MS] 就放弃（它要尽快给列表回落占位图）；服务端多留这一段，
     * 用来把已经抓到的帧写完盘并回包。反过来（服务端先放弃）会让「慢」一律记成「失败」，
     * 于是同一路视频每次滚动都要重抓一遍。
     */
    const val SERVER_GRACE_MS = 2_000L

    /** 服务端等帧的总时长：比客户端那条线晚 [SERVER_GRACE_MS] 收手。 */
    fun serverTimeoutMs(): Long = GRAB_TIMEOUT_MS + SERVER_GRACE_MS

    /** 缩略图 JPEG 的输出质量。列表展示用，90 足够且比 100 快不少。 */
    const val JPEG_QUALITY = 90

    /** 缩略图**持久缓存**目录名，由 `ThumbnailDiskCache` 管理（键 = `SHA-256(uri:指纹)`）。 */
    const val CACHE_DIR = "thumbnails"

    /**
     * 跨进程**传输**目录名：`:thumb` 写完、主进程读走即删。
     *
     * 为什么不直接写进 [CACHE_DIR]：持久缓存的键是 `SHA-256(uri:指纹)`，而服务端只知道 URI、
     * 算不出主进程用的键 —— 写进去也命中不了，只会留下永远不被读的垃圾文件。传输文件是一次性的，
     * 单独放一个目录，语义清楚且便于整体清理。
     */
    const val TRANSPORT_DIR = "thumb-transport"

    /**
     * 传输文件的落点（服务端写、客户端读走即删）。
     *
     * 文件名由 URI 的哈希决定：同一 URI 重复请求命中同一文件（天然幂等），换 URI 自动换文件。
     * 用哈希而不是原始名，是为了避开路径分隔符与非法字符。
     */
    fun transportFile(cacheDir: File, uri: String): File =
        File(File(cacheDir, TRANSPORT_DIR), "${uri.hashCode().toUInt().toString(16)}.jpg")
}

/**
 * 目标尺寸：把**长边**缩到 [maxWidth] 以内（等比），两边都取偶数、下限 2。
 *
 * 为什么按长边而不是按宽：竖屏视频（1080x1920）若只约束宽，会得到 512x910 的细长图，
 * 在列表里被裁剪成一条。按长边约束则横竖屏都以同一像素预算出图。
 *
 * 为什么必须偶数：色度是 2x2 半采样，纹理上传与 JPEG 编码在奇数尺寸下会错行
 * （表现为右侧/底部一条彩边）。
 *
 * 不放大：源比目标还小时按原尺寸出图（放大只是浪费内存和编码时间）。
 *
 * 例：3840x2160 → 512x288；1920x1080 → 512x288；1080x1920 → 288x512；320x240 → 320x240。
 */
internal fun thumbnailTargetSize(
    frameWidth: Int,
    frameHeight: Int,
    maxWidth: Int = ThumbnailProtocol.TARGET_WIDTH,
): Pair<Int, Int> {
    if (frameWidth <= 0 || frameHeight <= 0) return 2 to 2
    val limit = maxWidth.coerceAtLeast(2)
    val longEdge = maxOf(frameWidth, frameHeight)
    val scale = minOf(1.0, limit.toDouble() / longEdge)

    fun even(v: Int) = (v / 2 * 2).coerceAtLeast(2)
    return even((frameWidth * scale).toInt()) to even((frameHeight * scale).toInt())
}

/**
 * `glReadPixels` 的字节流 → Compose `Bitmap` 能用的 ARGB 像素数组。
 *
 * 两处必须做对，否则缩略图**花屏或倒置**而不报错：
 *
 * 1. **字节序**：`glReadPixels(GL_RGBA, GL_UNSIGNED_BYTE)` 给出的是字节序列
 *    `R,G,B,A`。若直接把它当 `IntBuffer` 读，在小端设备上每个 int 是 `0xAABBGGRR`
 *    （即 R 与 B 对调）—— 必须按字节取再重排，不能依赖端序。
 * 2. **行序**：GL 的原点在**左下**，而 `Bitmap` 在**左上**。读回后必须整体翻转行，
 *    否则缩略图上下颠倒。
 *
 * @param bytes 长度须 ≥ `width * height * 4`。
 * @param flipVertically 是否翻转行序（GL 读回默认需要）。
 */
internal fun rgbaBytesToArgb(
    bytes: ByteArray,
    width: Int,
    height: Int,
    flipVertically: Boolean = true,
): IntArray {
    require(width > 0 && height > 0) { "尺寸必须为正：${width}x$height" }
    require(bytes.size >= width * height * 4) {
        "字节数 ${bytes.size} 不足以容纳 ${width}x$height 的 RGBA（需 ${width * height * 4}）"
    }
    val out = IntArray(width * height)
    for (row in 0 until height) {
        val srcRow = if (flipVertically) height - 1 - row else row
        var src = srcRow * width * 4
        var dst = row * width
        for (col in 0 until width) {
            val r = bytes[src].toInt() and 0xFF
            val g = bytes[src + 1].toInt() and 0xFF
            val b = bytes[src + 2].toInt() and 0xFF
            val a = bytes[src + 3].toInt() and 0xFF
            out[dst] = (a shl 24) or (r shl 16) or (g shl 8) or b
            src += 4
            dst++
        }
    }
    return out
}

/**
 * 失败熔断：同一 URI 连续失败 [ThumbnailProtocol.FAILURE_LIMIT] 次后不再请求。
 *
 * 为什么必须有：`:thumb` 是独立进程，抓帧失败（甚至进程被 GL 驱动带走）后，首页每次重组
 * 都会再发一次请求 → 反复拉起进程、反复崩。没有熔断，用户看到的是「首页一直卡顿」，
 * 比缩略图缺失更糟。
 *
 * 只在**成功**时清零：失败是这条流/这台设备的能力问题，重试大概率还是失败。
 */
internal class ThumbnailFailureGuard(
    private val limit: Int = ThumbnailProtocol.FAILURE_LIMIT,
    private val windowMs: Long = ThumbnailProtocol.FAILURE_WINDOW_MS,
    /** 时钟。单测注入假时间，免得真等 60 秒。 */
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val failures = HashMap<String, Int>()
    private val lastFailureAt = HashMap<String, Long>()
    private val lock = Any()

    /** 是否还该为这个 URI 发起请求（窗口过期即视为可以再试）。 */
    fun shouldAttempt(uri: String): Boolean = synchronized(lock) {
        val count = failures[uri] ?: return@synchronized true
        if (clock() - (lastFailureAt[uri] ?: 0L) >= windowMs) {
            failures.remove(uri)
            lastFailureAt.remove(uri)
            true
        } else {
            count < limit
        }
    }

    fun recordFailure(uri: String) {
        synchronized(lock) {
            failures[uri] = (failures[uri] ?: 0) + 1
            lastFailureAt[uri] = clock()
        }
    }

    fun recordSuccess(uri: String) {
        synchronized(lock) {
            failures.remove(uri)
            lastFailureAt.remove(uri)
        }
    }

    /** 仅供诊断与测试。 */
    fun failureCount(uri: String): Int = synchronized(lock) { failures[uri] ?: 0 }

    /** 单测用：清空全部熔断记忆，免得同一进程里的用例互相影响。 */
    fun clear() {
        synchronized(lock) {
            failures.clear()
            lastFailureAt.clear()
        }
    }
}
