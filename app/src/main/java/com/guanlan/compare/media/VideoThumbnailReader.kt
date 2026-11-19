package com.guanlan.compare.media

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.SystemClock
import com.guanlan.compare.diagnostics.CrashBreadcrumb
import com.guanlan.compare.diagnostics.RuntimeLog
import com.guanlan.compare.media.thumb.ThumbnailDiskCache
import com.guanlan.compare.media.thumb.ThumbnailFailureGuard
import com.guanlan.compare.media.thumb.ThumbnailFrameSelection
import com.guanlan.compare.media.thumb.ThumbnailFramePolicy
import com.guanlan.compare.media.thumb.ThumbnailProtocol
import com.guanlan.compare.media.thumb.ThumbnailService
import io.github.anilbeesetti.nextlib.mediainfo.MediaInfoBuilder
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * 项目库缩略图，**三级路径**（按开销从低到高）：
 *
 * 1. 磁盘缓存（[ThumbnailDiskCache]）：跨进程重启复用，命中即返回 —— 解决「每次进 app 都重新加载」；
 * 2. [readWithRetriever]：系统 `MediaMetadataRetriever`，快、覆盖大多数容器；
 * 3. [readWithMediaInfo]：nextlib FFmpeg 软解（`MediaInfo`），能解 10bit HEVC/AV1、MPEG-TS、
 *    杜比视界这类 `MediaMetadataRetriever` 读不出视频轨的容器 —— 跑在**主进程**，比 `:thumb`
 *    快且稳，还天然按「时长 × 比例」取帧（与分辨率无关）；
 * 4. [readWithThumbnailProcess]：最后的兜底，把抓帧交给 `:thumb` 独立进程（`ThumbnailService`）。
 *
 * ## 取帧时间点不再固定在 0ms
 *
 * 片头黑场、淡入是常见剪辑手法，取第 0 帧会得到全黑缩略图。现在在若干候选时间点各取一帧、
 * **挑第一个够亮的**（判据见 [ThumbnailFrameSelection]）；首个候选点就够亮时立刻停手，
 * 正常视频仍只取一次。
 *
 * ## 为什么 TS 抓帧必须另起进程（2026-09-23 第五轮真机实证）
 *
 * 曾经在**主进程内**用 `ImageReader` + YUV 平面转换抓帧，连续五轮真机 native 崩溃：
 * 配 `YCBCR_P010` 崩在读平面数据、配 `YUV_420_888` 崩在 `getPlanes()` 本身
 * （见 `thumb/GlFrameGrabber` 的 KDoc：厂商私有 10bit 缓冲的 CPU 侧映射不可访问）。
 * native SIGSEGV 绕过 Java 的所有兜底，唯一可行的隔离手段是**让崩溃只带走一个可牺牲的进程**。
 */
object VideoThumbnailReader {

    /** 同一 URI 的失败熔断，见 [ThumbnailFailureGuard]。 */
    private val failureGuard = ThumbnailFailureGuard()

    /**
     * 回包专用 Looper，**进程内共享**（不再每次调用新建一条线程）。
     *
     * 为什么不挂主 Looper：主线程此刻正忙于首页重组（可能同时发起多路请求），回包排在它后面
     * 会被显著拖延甚至超出超时 → 无谓失败并触发熔断。
     *
     * 为什么共享而不是每次新建：`read()` 在冷启动时会被并发调用多次，每次新建一条
     * `HandlerThread` 纯属浪费。各请求的回包靠各自的 `Handler` 实例区分
     * （`Message.replyTo` 指向的就是那个实例）。
     *
     * **刻意不 quit**：它是共享的，任何一次调用结束都不能把它关掉（关了后续请求就收不到回包）。
     * 随进程退出回收。
     */
    private val replyLooper: android.os.Looper by lazy {
        HandlerThread("guanlan-thumb-reply").apply { start() }.looper
    }

    /**
     * MMR 明确读不出元数据的 URI（容器不被系统解析器支持，如 MPEG-TS）。
     *
     * 为什么值得记（2026-09-24 真机性能读数）：这类 URI **每次都必然**走到
     * `no metadata, defer to thumb process`，而那一次尝试实测要花约 **2.5 秒**
     * （`Dolby OnOff.ts`：`thumb:read` 10:12:48.667 → `no metadata` 10:12:51.187）。
     * 记下结论后同一进程内再遇到它就直接走 `:thumb`，省掉这段必然白费的探测。
     *
     * 键用 URI 字符串：**容器是否被系统解析器支持是容器级属性**，与文件内容无关，
     * 所以用户换文件也不需要重试。
     *
     * 线程安全：`read()` 会被并发调用（冷启动 6 路），故用同步集合。
     */
    private val mmrUnusableUris: MutableSet<String> =
        java.util.Collections.synchronizedSet(mutableSetOf<String>())

    fun read(context: Context, uri: Uri): Bitmap? {
        CrashBreadcrumb.mark("thumb:read seg=${uri.lastPathSegment}")
        // 指纹取不到（provider 不返回 size）就没法判断内容是否变过，此时**跳过缓存**：
        // 用不可靠的键缓存会长期显示错图，比每次重抓更糟。
        val fingerprint = ThumbnailDiskCache.fingerprint(context, uri)
        if (fingerprint != null) {
            ThumbnailDiskCache.read(context, uri, fingerprint)?.let {
                CrashBreadcrumb.mark("thumb:ok(disk) seg=${uri.lastPathSegment}")
                return it
            }
        }
        // 必须**显式拆开**写成两条语句，不能用 `?:` 串联后再埋点：`?:` 的右操作数只会在左
        // 为 null 时求值，那样这条边界埋点就跑到「抓帧之后」了，语义完全颠倒（它要证明的是
        // 「MMR 完整返回了」）。
        // **首选档：FFmpeg(MediaInfo)**，对齐 Only Player 的读取顺序
        // （磁盘 → 内嵌/系统封面 → MediaInfo(FFmpeg) → MMR 兜底）。10bit HEVC/AV1、MPEG-TS 用它按
        // 「时长 × 比例」直接软解取帧，**不必先付 MMR 约 2.5s 的元数据探测开销**（用户 2026-11-18 报
        // 「4K10bit 缩略图比 Only Player 慢太多」）。取不到时再退回 MMR。
        val viaMediaInfo = readWithMediaInfo(context, uri)
        val viaRetriever = if (viaMediaInfo == null) when {
            // MPEG-TS：MMR 必然读不出元数据（实测约 2.2 秒白费），已知不可用容器也别重试。
            // 走到这里说明 MediaInfo 也没取到，只能交给 :thumb 自然播放兜底。
            VideoContainerMime.isMpegTs(uri.lastPathSegment) -> {
                CrashBreadcrumb.mark("thumb:mmr skipped (mpeg-ts) seg=${uri.lastPathSegment}")
                null
            }
            mmrUnusableUris.contains(uri.toString()) -> {
                CrashBreadcrumb.mark("thumb:mmr skipped (known no-metadata) seg=${uri.lastPathSegment}")
                null
            }
            else -> readWithRetriever(context, uri)
        } else null
        // 边界埋点：这一行证明 `readWithRetriever` **完整返回了**。若某次报告的最后一行是
        // `thumb:mmr size=null x null` 而没有本行，说明崩在它内部（含 `use{}` 的 close）。
        CrashBreadcrumb.mark(
            "thumb:retriever returned ${viaRetriever != null} seg=${uri.lastPathSegment}",
        )
        val bitmap = viaMediaInfo ?: viaRetriever ?: readWithThumbnailProcess(context, uri)
        if (bitmap != null && fingerprint != null) {
            // MMR 路径出的图也落盘：它同样值得跨启动复用
            runCatching {
                val tmp = File.createTempFile("thumb", ".jpg", context.cacheDir)
                tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, ThumbnailProtocol.JPEG_QUALITY, it) }
                ThumbnailDiskCache.store(context, uri, fingerprint, tmp)
                tmp.delete()
            }
        }
        CrashBreadcrumb.mark(
            "thumb:read done result=${if (bitmap != null) "ok" else "null"} seg=${uri.lastPathSegment}",
        )
        return bitmap
    }

    /**
     * 次选路径：系统解析器。会为 MPEG-TS 返回 null，那种情况交给 `:thumb` 进程。
     *
     * 元数据读不出时**必须直接返回 null，禁止再调 `getFrameAtTime()`**：MMR 既然读不出这个
     * 容器的元数据，就说明它不支持这个容器 —— 支持与否是容器级的，不会只有元数据不行而取帧
     * 可以。强取帧直接在 native 层崩（2026-09-22 真机实证，`runCatching` 拦不住）。
     */
    private fun readWithRetriever(context: Context, uri: Uri): Bitmap? = runCatching {
        MediaMetadataRetriever().use { retriever ->
            retriever.setDataSource(context, uri)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            CrashBreadcrumb.mark("thumb:mmr size=$width x $height")
            if (width == null || height == null || width <= 0 || height <= 0) {
                CrashBreadcrumb.mark("thumb:mmr no metadata, defer to thumb process")
                mmrUnusableUris.add(uri.toString())
                null
            } else {
                // 取「时长 × 50%」处那一帧（与分辨率无关，同片各分辨率出图一致）打头，
                // 后接兜底扫描点做避黑自愈；时长未知时策略内部只给候选点扫描。
                // 策略已写死（不再读设置），见 ThumbnailFramePolicy。
                val durationMs = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: -1L
                val policy = ThumbnailFramePolicy
                retrieveBrightestFrame(
                    retriever,
                    width,
                    height,
                    policy.targetTimestampsMs(durationMs),
                )
            }
        }
    }.getOrNull()

    /**
     * 在候选时间点各取一帧，返回**第一个够亮的**；都不够亮则返回最亮的那个。
     *
     * 短路语义：首个候选点（0ms）就达到亮度阈值时立刻返回 —— 正常视频不会因为这条逻辑变慢。
     * 只有首帧偏暗才继续往后取（片头黑场的情形）。
     *
     * **探测与交付必须是同一个 `OPTION_CLOSEST`**。2026-09-24 真机证伪了「关键帧探测 + 精取」
     * 的省时方案：同一时间点 `t=5000ms`，`OPTION_CLOSEST_SYNC` 给 `lum=16`（达标）、
     * `OPTION_CLOSEST` 给 `lum=5`（暗）—— **两者取的是不同的帧**。于是探测会在 `t=5s`
     * 就误判达标而收手，精取交付的却是 `lum=5` 的暗帧；反不如老老实实用 CLOSEST 扫到
     * `t=12s` 拿到 `lum=36`。结论：这条路上**没有便宜的近似**，探测值必须就是交付值。
     */
    private fun retrieveBrightestFrame(
        retriever: MediaMetadataRetriever,
        width: Int,
        height: Int,
        /** 依次尝试的目标时间戳（ms）；由 [ThumbnailFramePolicy.targetTimestampsMs] 给出。 */
        targetTimestampsMs: List<Long>,
    ): Bitmap? {
        val scale = minOf(1f, ThumbnailProtocol.TARGET_WIDTH.toFloat() / width)
        val outWidth = (width * scale).toInt().coerceAtLeast(1)
        val outHeight = (height * scale).toInt().coerceAtLeast(1)

        val timestamps = ArrayList<Long>(8)
        val frames = ArrayList<Bitmap>(8)
        val luminances = ArrayList<Int>(8)
        try {
            for (timestampMs in targetTimestampsMs) {
                val frame = runCatching {
                    scaledFrame(
                        retriever,
                        timestampMs,
                        MediaMetadataRetriever.OPTION_CLOSEST,
                        outWidth,
                        outHeight,
                    )
                }.getOrNull() ?: continue
                timestamps.add(timestampMs)
                frames.add(frame)
                luminances.add(ThumbnailFrameSelection.averageLuminance(frame.toPixels()))
                // 诊断：位图真实配置 + 亮度 —— 判「HARDWARE 位图导致误判黑帧」与
                // 「画面本身真黑」的分水岭，只有真机看得到。
                CrashBreadcrumb.mark(
                    "thumb:mmr probe t=${timestampMs}ms cfg=${frame.config} " +
                        "bytes=${frame.allocationByteCount} lum=${luminances.last()}",
                )
                // 短路：够亮就不再往后取（正常视频只看首帧，不因此变慢）
                if (luminances.last() >= ThumbnailFrameSelection.BLACK_LUMINANCE_THRESHOLD) break
            }
        } catch (t: Throwable) {
            CrashBreadcrumb.mark("thumb:mmr frames failed ${t.javaClass.simpleName}")
        }

        val index = ThumbnailFrameSelection.selectFrameIndex(luminances)
        if (index < 0) {
            CrashBreadcrumb.mark("thumb:mmr no frame")
            return null
        }
        CrashBreadcrumb.mark(
            "thumb:mmr picked=$index/${luminances.size} t=${timestamps[index]}ms " +
                "lum=${luminances[index]}",
        )
        // 释放没选中的帧，避免同时持有多个位图
        val chosen = frames[index]
        frames.forEachIndexed { i, b -> if (i != index) runCatching { b.recycle() } }
        return chosen
    }

    /**
     * 取一帧并缩放；API 30+ 走 `BitmapParams` 把位图**指定成 ARGB_8888**。
     *
     * 为什么必须指定（AOSP `Bitmap.java` 真源）：`getPixels()` 对 `Config#HARDWARE` 位图
     * **直接抛 `IllegalStateException`**（`checkHardware("pixel access is not supported on
     * Config#HARDWARE bitmaps")`）。HDR/DV 流取帧可能返回 HARDWARE/F16 位图，而本类的亮度
     * 计算正走 `getPixels`，异常被 `runCatching` 吞掉 → 亮度恒为 0 → 每帧都被判成黑帧。
     */
    private fun scaledFrame(
        retriever: MediaMetadataRetriever,
        timestampMs: Long,
        option: Int,
        outWidth: Int,
        outHeight: Int,
    ): Bitmap? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            retriever.getScaledFrameAtTime(
                timestampMs * 1_000L,
                option,
                outWidth,
                outHeight,
                MediaMetadataRetriever.BitmapParams().apply {
                    setPreferredConfig(Bitmap.Config.ARGB_8888)
                },
            )
        } else {
            retriever.getScaledFrameAtTime(timestampMs * 1_000L, option, outWidth, outHeight)
        }

    /** 取像素用于亮度统计。取不到（已回收等）返回空数组，亮度按 0 计。 */
    private fun Bitmap.toPixels(): IntArray = runCatching {
        val pixels = IntArray(width * height)
        getPixels(pixels, 0, width, 0, 0, width, height)
        pixels
    }.getOrDefault(IntArray(0))

    /**
     * FFmpeg(MediaInfo) 档：nextlib 的 FFmpeg 软解，读容器元数据 + 按任意时间戳取帧。
     *
     * 为什么需要（2026-11-18 用户报「4K 10bit 缩略图不显示、同片不同分辨率不一致、没有缓存」）：
     * `MediaMetadataRetriever` 对 10bit HEVC/AV1、MPEG-TS、杜比视界**读不出视频轨元数据**
     * （宽高为 null），只能退回 `:thumb` 进程「自然播放 + 墙钟采样」兜底 —— 那套在 4K10bit 上
     * 解码慢、6s 预算内越不过片头黑场，且不同分辨率解码速度不同 → 选中帧不同。FFmpeg 软解不受
     * 硬件/分辨率限制，直接按「时长 × 比例」取帧，与分辨率无关，兑现「同片各分辨率缩略图一致」。
     * 与 Only Player 的缩略图解码链（nextlib FFmpeg）同源。
     *
     * 只在前两级（磁盘缓存 / MMR）拿不到时才调用，正常视频不走这里，不拖慢列表。
     */
    private fun readWithMediaInfo(context: Context, uri: Uri): Bitmap? = runCatching {
        val info = MediaInfoBuilder().from(context = context, uri = uri).build()
            ?: return@runCatching null
        try {
            val durationMs = info.duration
            val policy = ThumbnailFramePolicy
            val timestamps = policy.targetTimestampsMs(durationMs)
            val frames = ArrayList<Bitmap>(timestamps.size)
            val luminances = ArrayList<Int>(timestamps.size)
            try {
                for (timestampMs in timestamps) {
                    val raw = runCatching { info.getFrameAt(timestampMs * 1_000L) }.getOrNull() ?: continue
                    val scaled = scaleForThumbnail(raw)
                    if (scaled !== raw) runCatching { raw.recycle() }
                    frames.add(scaled)
                    luminances.add(ThumbnailFrameSelection.averageLuminance(scaled.toPixels()))
                    // 短路：首个够亮的候选即收手（正常视频只解一帧）
                    if (luminances.last() >= ThumbnailFrameSelection.BLACK_LUMINANCE_THRESHOLD) break
                }
            } catch (t: Throwable) {
                CrashBreadcrumb.mark("thumb:mediainfo frames failed ${t.javaClass.simpleName}")
            }
            val index = ThumbnailFrameSelection.selectFrameIndex(luminances)
            if (index < 0) {
                CrashBreadcrumb.mark("thumb:mediainfo no frame seg=${uri.lastPathSegment}")
                return@runCatching null
            }
            CrashBreadcrumb.mark(
                "thumb:mediainfo picked=$index/${luminances.size} " +
                    "t=${timestamps[index]}ms lum=${luminances[index]} seg=${uri.lastPathSegment}",
            )
            val chosen = frames[index]
            frames.forEachIndexed { i, b -> if (i != index) runCatching { b.recycle() } }
            chosen
        } finally {
            runCatching { info.release() }
        }
    }.getOrNull()

    /** 把 FFmpeg 取出的整帧缩到 [ThumbnailProtocol.TARGET_WIDTH]（只缩不放，与 MMR 档口径一致）。 */
    private fun scaleForThumbnail(src: Bitmap): Bitmap {
        // HARDWARE 位图不能 getPixels()/compress()，必须先落到 ARGB_8888 软件位图。FFmpeg 抽帧在 10bit
        // 片会直接给 HARDWARE 帧，此时 `toPixels()` 抛异常、亮度按 0 计 → 整片被判黑（用户 2026-11-18 报
        // 「4K 10bit 缩略图是黑的、1080/2k 正常」）。这是除了时间戳单位之外的第二个黑图成因。
        val soft = if (src.config == Bitmap.Config.HARDWARE) {
            runCatching { src.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return src
        } else {
            src
        }
        val w = soft.width
        val h = soft.height
        if (w <= 0 || h <= 0) return soft
        if (w <= ThumbnailProtocol.TARGET_WIDTH) return soft
        val scale = ThumbnailProtocol.TARGET_WIDTH.toFloat() / w
        val outW = (w * scale).toInt().coerceAtLeast(1)
        val outH = (h * scale).toInt().coerceAtLeast(1)
        val scaled = runCatching { Bitmap.createScaledBitmap(soft, outW, outH, true) }.getOrDefault(soft)
        if (soft !== src && scaled !== soft) runCatching { soft.recycle() }
        return scaled
    }

    /**
     * 绑定 `:thumb` 进程抓帧，回传 JPEG 文件路径，主进程解码。
     *
     * 熔断：同一 URI 连败 [ThumbnailProtocol.FAILURE_LIMIT] 次就**不再绑进程** —— 否则首页每次
     * 重组都会重新拉起 `:thumb`、重新崩一次，表现为首页持续卡顿（比缺图更糟）。
     */
    private fun readWithThumbnailProcess(context: Context, uri: Uri): Bitmap? {
        val key = uri.toString()
        if (!failureGuard.shouldAttempt(key)) {
            CrashBreadcrumb.mark("thumb:skip (circuit open) seg=${uri.lastPathSegment}")
            return null
        }
        val startedAtMs = SystemClock.elapsedRealtime()
        val result = runCatching { bindAndGrab(context, uri, key) }.getOrElse { t ->
            CrashBreadcrumb.mark("thumb:client threw ${t.javaClass.simpleName}")
            null
        }
        val elapsed = SystemClock.elapsedRealtime() - startedAtMs
        lastDiagnostic = "thumb:${if (result != null) "ok" else "null"} " +
            "seg=${uri.lastPathSegment} elapsed=${elapsed}ms via=:thumb"
        RuntimeLog.log(lastDiagnostic)
        if (result != null) failureGuard.recordSuccess(key) else failureGuard.recordFailure(key)
        return result
    }

    /**
     * 绑定、发一次请求、等回包、解码。
     *
     * 必须在**非主线程**调用（首页在 `Dispatchers.IO` 上调）：这里会同步等待。
     *
     * 回包 Handler **刻意不挂主 Looper**：主线程此刻正忙于首页重组（同时发起多路请求），
     * 回包排在它后面会被显著拖延甚至超出超时 → 无谓失败并触发熔断。故这里显式起一条
     * `HandlerThread` 专收回包。
     */
    private fun bindAndGrab(context: Context, uri: Uri, key: String): Bitmap? {
        val done = CountDownLatch(1)
        val payload = AtomicReference<String?>(null)
        val okFlag = AtomicReference(false)
        val replyHandler = Handler(replyLooper) { msg ->
            if (msg.what == ThumbnailProtocol.MSG_RESULT) {
                okFlag.set(msg.data.getBoolean(ThumbnailProtocol.KEY_OK, false))
                payload.set(msg.data.getString(ThumbnailProtocol.KEY_PAYLOAD))
                done.countDown()
            }
            true
        }
        val replyMessenger = Messenger(replyHandler)
        val request = Message.obtain(null, ThumbnailProtocol.MSG_GRAB).apply {
            data = Bundle().apply { putString(KEY_URI, key) }
            replyTo = replyMessenger
        }
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                runCatching { Messenger(binder).send(request) }
                    .onFailure {
                        CrashBreadcrumb.mark("thumb:client send failed")
                        done.countDown()
                    }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                // 服务进程被杀（含 native 崩溃）会走这里：立刻放行，不等满超时
                CrashBreadcrumb.mark("thumb:client service disconnected")
                done.countDown()
            }
        }
        val intent = Intent(context, ThumbnailService::class.java)
        val bound = runCatching { context.bindService(intent, connection, Context.BIND_AUTO_CREATE) }
            .getOrDefault(false)
        if (!bound) {
            CrashBreadcrumb.mark("thumb:client bind failed")
            return null
        }
        try {
            // 客户端比服务端早 2s 放弃：服务端才是决定放弃的一方，客户端先超时只会把「慢」记成「失败」
            val finished = done.await(ThumbnailProtocol.GRAB_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            if (!finished) {
                CrashBreadcrumb.mark("thumb:client timeout")
                return null
            }
            if (!okFlag.get()) {
                CrashBreadcrumb.mark("thumb:client nok: ${payload.get()}")
                return null
            }
            val path = payload.get() ?: return null
            val file = File(path)
            if (!file.exists() || file.length() == 0L) {
                CrashBreadcrumb.mark("thumb:client file missing")
                return null
            }
            // 解码在调用方线程（IO），不在主线程
            val bytes = file.readBytes()
            // 传输文件是一次性的：读走即删，避免 cacheDir 积压（正常路径下服务端不清理目标文件）
            runCatching { file.delete() }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } finally {
            runCatching { context.unbindService(connection) }
        }
    }

    /**
     * 最近一次抽帧的读数，**与运行日志开关无关**。
     *
     * 为什么单独留一份：运行日志要手动拨开关且每次启动清空，而缩略图崩溃发生在启动后几秒内
     * ——用户根本来不及开（2026-09-22 实际反馈）。崩溃报告通过 `stateProvider` 读这里，
     * 于是**任何**崩溃都会自动带上缩略图的现场，不需要提前开任何开关。
     */
    @Volatile
    var lastDiagnostic: String = "none"
        private set

    private const val KEY_URI = "uri"
}
