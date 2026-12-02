package com.paneplay.media.thumb

import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.ts.TsExtractor
import com.paneplay.diagnostics.CrashBreadcrumb
import com.paneplay.media.ts.DolbyVisionExtractorsFactory
import java.io.File
import java.io.FileOutputStream

/**
 * 缩略图抓帧服务，跑在**独立进程** `:thumb`（见 `AndroidManifest.xml`）。
 *
 * ## 为什么必须分进程
 *
 * 抓帧要交给厂商的 GL/解码器/gralloc 通路，而这条通路在本机真机上**已经崩过五轮**
 * （详见 `GlFrameGrabber` 的 KDoc）。进程内 `try/catch` 对 native SIGSEGV 完全无效 ——
 * 唯一的隔离手段就是让崩溃只带走一个可牺牲的进程。分进程后最坏结果是缩略图缺失，
 * 首页与播放不再受影响。
 *
 * ## 为什么用 Messenger 而不是 AIDL
 *
 * 只有「给我一个 URI 的缩略图路径」这一种请求，AIDL 要多一份接口文件与 stub 生成，
 * 收益为零。`Messenger` 加 `Bundle` 已够，且 `Message.replyTo` 天然支持回传。
 *
 * ## 为什么回传**文件路径**而不是 Bitmap
 *
 * `Bitmap` 走跨进程要么 `Parcelable` 大对象（触达 1MB Binder 上限），要么 `ashmem` 共享内存；
 * 而缩略图本来就要落盘做缓存。这里直接在服务内完成抓帧 → JPEG 落盘，只回传一个字符串路径，
 * 主进程解码。跨进程零大数据传输，JPEG 顺带成为持久缓存。
 *
 * ## 线程模型（两处都是被坑出来的）
 *
 * - **每请求一个工作线程**。EGL 上下文属于「当前线程」，两个抓帧器共用一条线程会互相
 *   `eglMakeCurrent` 顶掉对方的上下文 → 抓到错画面或黑图（不报错，极难归因）。
 *   每个请求自带线程，上下文天然隔离。
 * - **不能阻塞等工作线程上的帧回调**。`SurfaceTexture` 的帧回调投递到**创建它的线程的
 *   Looper**（AOSP 已核：`mCreatorLooper`）。若在该线程上阻塞等待，回调永远排不进来 →
 *   必然死锁到超时。所以挂上表面后就交还 Looper，帧到达时在回调里完成读取与回包；
 *   超时用 `postDelayed`（同样不阻塞）。
 *
 * 队列与 `active` 的读写**只在 [coordinator] 线程**上发生；工作线程只做 GL/解码，结束后
 * 把结果 post 回 coordinator —— 避免跨线程共享可变状态。
 */
class ThumbnailService : Service() {
    /** 协调线程：接请求、排队、派发、回包。 */
    private lateinit var coordinator: HandlerThread
    private lateinit var coordinatorHandler: Handler
    private lateinit var messenger: Messenger

    /** 等待开工的请求。只在 [coordinatorHandler] 线程上访问。 */
    private val queue = ArrayDeque<PendingRequest>()

    /** 正在跑的请求。只在 [coordinatorHandler] 线程上访问。 */
    private val active = mutableSetOf<PendingRequest>()

    /**
     * 并发上限。
     *
     * 为什么不串行：首页 6 路可能同时请求，串行时排在后头的要等前面全部跑完，可能超过客户端
     * 超时 —— 客户端会把它们记成失败，几次之后触发熔断，表现为「只有第一张缩略图出得来」。
     *
     * 为什么不放开：每个抓帧要一个 EGL 上下文 + 一个解码器实例，历史教训是**多路 4K 解码器
     * 同时跑会把堆顶满**（见 `docs/rules-playback.md` 的缓冲规则）。2 是折中。
     */
    private val maxConcurrent = 2

    override fun onCreate() {
        super.onCreate()
        // 必须在这里初始化：`:thumb` 是**独立进程**，不会执行 `MainActivity.onCreate`，
        // 而 `CrashBreadcrumb.mark` 在未 init 时静默 return —— 忘了这一句，本进程所有埋点
        // 全部丢失，抓帧崩溃时报告里什么都看不到（等于又回到「只有一句 Native崩溃」）。
        CrashBreadcrumb.init(applicationContext)
        coordinator = HandlerThread("paneplay-thumb-coordinator").apply { start() }
        coordinatorHandler = Handler(
            coordinator.looper,
            Handler.Callback { message ->
                onRequest(message)
                true
            }
        )
        messenger = Messenger(coordinatorHandler)
        CrashBreadcrumb.mark("thumb:service created")
    }

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onDestroy() {
        coordinator.quitSafely()
        super.onDestroy()
    }

    /** 一次抓帧请求的全部状态。可变字段只在 [coordinatorHandler] 线程上访问。 */
    private class PendingRequest(
        val uri: String,
        val replyTo: Messenger?
    ) {
        var finished = false

        /**
         * 已开始收尾（[finishWithBest] 只允许走一次）。**跨线程读写**：收尾在工作线程，
         * 超时兜底从协调线程投递过去，故加 `@Volatile`。
         */
        @Volatile
        var finishing = false
        var timeout: Runnable? = null
        var worker: HandlerThread? = null

        var player: ExoPlayer? = null
        var grabber: GlFrameGrabber? = null
        var frameSeen = false

        /** 首帧到达时刻（`elapsedRealtime`）；0 表示还没到。预算从这一刻算起。 */
        var firstFrameAtMs = 0L

        /** 下一次允许**读回**的时刻（节流；消费本身每帧都做）。 */
        var nextSampleAtMs = 0L

        /** 已完成的采样次数（含失败外的成功读回）。 */
        var sampleCount = 0

        /**
         * 手上**最亮**的那张位图及其亮度；作为「预算内始终没等到够亮的帧」时的后备。
         *
         * 为什么必须留后备：片头黑场超过预算时，宁可给一张偏暗的图，也不能判失败
         * —— 失败会连败两次触发熔断，让该 URI 在进程存活期间彻底没有缩略图。
         */
        var bestBitmap: Bitmap? = null
        var bestLuminance = -1
    }

    private fun onRequest(message: Message) {
        if (message.what != ThumbnailProtocol.MSG_GRAB) return
        val uriString = message.data.getString(KEY_URI) ?: return
        queue.addLast(PendingRequest(uri = uriString, replyTo = message.replyTo))
        pump()
    }

    /** 有空位就取下一条开工。 */
    private fun pump() {
        while (active.size < maxConcurrent) {
            val request = queue.removeFirstOrNull() ?: return
            active.add(request)
            start(request)
        }
    }

    /**
     * 起工作线程并开工。**所有结束路径都汇到 [complete]**，保证：
     * ① 只从 active 里摘掉自己；② 只回包一次；③ 队列一定会被推进（否则后续请求永久卡住）。
     */
    private fun start(request: PendingRequest) {
        // 超时从**开工**算起（不是入队）：排队等待不该计入抓帧预算，否则排在后面的请求会在
        // 还没拿到解码器时就被判超时。比客户端多等 2s，让服务端先放弃并回包，避免「假超时」。
        val timeout = Runnable {
            CrashBreadcrumb.mark("thumb:service timeout")
            // 超时不等于失败：若预算内已采到过帧，就用**手上最亮的那张**收尾（片头黑场超过
            // 采样预算时，采到的都是暗帧，但给一张暗图远好过判失败 —— 失败会连败两次触发熔断，
            // 让该 URI 在进程存活期间彻底没有缩略图）。`bestBitmap` 是工作线程状态，故投回去收尾。
            val worker = request.worker
            if (worker != null) {
                Handler(worker.looper).post {
                    if (!request.finishing) finishWithBest(request)
                }
            } else {
                complete(request, ok = false, payload = "超时未见帧")
            }
        }
        request.timeout = timeout
        coordinatorHandler.postDelayed(timeout, ThumbnailProtocol.GRAB_TIMEOUT_MS + 2_000L)

        val worker = HandlerThread("paneplay-thumb-worker").apply { start() }
        request.worker = worker
        Handler(worker.looper).post { runGrab(request, worker) }
    }

    /** 在工作线程上：建 GL 表面与播放器，把帧回调接上，然后交还 Looper（不等待）。 */
    private fun runGrab(request: PendingRequest, worker: HandlerThread) {
        try {
            val grabber = GlFrameGrabber()
            request.grabber = grabber
            val surface = grabber.create()
            // 帧到达时当场读取（回调就在本工作线程上，GL 上下文当前）
            grabber.onFrameAvailable = { onGrabberFrame(request, grabber) }
            val exoPlayer = ExoPlayer.Builder(applicationContext)
                // 播放器必须建在**它的监听回调所在线程**上：media3 会校验
                // 「当前线程 == applicationLooper」，且下面用到的 `worker.looper` 是
                // 本抓帧器 SurfaceTexture 的创建 looper（帧回调也投到这里）。
                .setLooper(worker.looper)
                // 必须走与播放器同一套 TS 解析链：官方 TsExtractor 不认 PMT 里的杜比视界
                // 描述符，也把 RPU/增强层排除在样本外 → 视频轨拿不到样本、一帧都不渲染。
                .setMediaSourceFactory(
                    ProgressiveMediaSource.Factory(
                        DefaultDataSource.Factory(applicationContext),
                        DolbyVisionExtractorsFactory(TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES),
                    ),
                )
                .build()
            request.player = exoPlayer
            exoPlayer.volume = 0f
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .build()
            exoPlayer.addListener(object : Player.Listener {
                override fun onTracksChanged(tracks: Tracks) {
                    val video = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO } ?: return
                    val format = runCatching {
                        if (video.length == 0) null else video.getTrackFormat(0)
                    }.getOrNull() ?: return
                    if (format.width > 0 && format.height > 0) {
                        grabber.setSourceSize(format.width, format.height)
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    CrashBreadcrumb.mark("thumb:service player error ${error.errorCodeName}")
                }
            })
            exoPlayer.setVideoSurface(surface)
            exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(request.uri)))
            exoPlayer.prepare()
            // 加速推进：黑场可能长达十余秒，实时播放在采样预算内越不过去（见 GRAB_PLAYBACK_SPEED）
            exoPlayer.setPlaybackSpeed(ThumbnailProtocol.GRAB_PLAYBACK_SPEED)
            exoPlayer.playWhenReady = true
        } catch (t: Throwable) {
            CrashBreadcrumb.mark("thumb:service start failed ${t.javaClass.simpleName}")
            coordinatorHandler.post {
                complete(request, ok = false, payload = "${t.javaClass.simpleName}: ${t.message}")
            }
        }
    }

    /**
     * 收到一帧：按间隔采样，直到够亮 / 预算用尽，然后交 [finishWithBest] 收尾。
     *
     * **刻意不做 `seekTo` 重试**（2026-09-23 真机回归：TS 缩略图重新消失）。
     *
     * 曾按 MMR 路径那套思路，在首帧偏暗时 `player.seekTo(候选点)` 再抓一帧。但这条 GPU 路径
     * 服务的正是 **MPEG-TS / 杜比视界**，而这类流的**时长常常未知** ——
     * `MainActivityPlayers.kt` 里那条 `TS_TIMESTAMP_SEARCH_BYTES` 规则就是为它加的
     * （「PCR 扫不到时时长就是 TIME_UNSET，进度条取到 0，等于拖不动」）。
     * 时长未知时 `seekTo` 落不到目标位置，等不到新帧 → 只能空等到超时 →
     * 真机读数实证：`thumb:service dark lum=1, seek 1000ms` 之后就是 `thumb:client timeout`。
     *
     * 现在的做法：**不 seek，让播放自然推进**，按 [ThumbnailProtocol.SAMPLE_INTERVAL_MS]
     * 的间隔连续采样、始终只留最亮的一张，直到越过片头黑场（实测 3~5 秒）或预算用尽。
     * 这条路径与 seek 无关，因此时长未知也不受影响。
     *
     * 运行在工作线程（帧回调线程），GL 上下文当前有效。
     */
    private fun onGrabberFrame(request: PendingRequest, grabber: GlFrameGrabber) {
        if (request.finishing) return
        request.frameSeen = true
        val now = SystemClock.elapsedRealtime()
        if (request.firstFrameAtMs == 0L) {
            // 首帧：立即采样一次（正常视频在这里就拿到够亮的帧并收尾，不受采样机制拖慢）
            request.firstFrameAtMs = now
            request.nextSampleAtMs = now
        }
        // 节流的是**读回**（glReadPixels 很贵），不是消费 —— 消费每帧都在 GlFrameGrabber
        // 的回调里做了，所以这里直接 return 不会堵住解码器。
        if (now < request.nextSampleAtMs) return
        request.nextSampleAtMs = now + ThumbnailProtocol.SAMPLE_INTERVAL_MS

        val bitmap = grabber.captureFrame()
        if (bitmap == null) {
            val why = grabber.lastFailure() ?: "未知原因"
            if (request.bestBitmap == null) {
                // 一帧都没采到 → 真失败
                CrashBreadcrumb.mark("thumb:service no frame: $why")
                request.finishing = true
                coordinatorHandler.post { complete(request, ok = false, payload = why) }
            } else {
                // 采到过 → 不因为这一帧失败而丢掉已采到的最亮帧
                CrashBreadcrumb.mark("thumb:service capture failed, use best: $why")
                finishWithBest(request)
            }
            return
        }

        val luminance = ThumbnailFrameSelection.averageLuminance(bitmap.toPixels())
        request.sampleCount++
        if (request.bestBitmap == null || luminance > request.bestLuminance) {
            request.bestBitmap?.recycleSafely()
            request.bestBitmap = bitmap
            request.bestLuminance = luminance
        } else {
            bitmap.recycleSafely()
        }
        CrashBreadcrumb.mark(
            "thumb:service sample #${request.sampleCount} " +
                "lum=$luminance best=${request.bestLuminance}",
        )

        val brightEnough = request.bestLuminance >= ThumbnailFrameSelection.BLACK_LUMINANCE_THRESHOLD
        val keepGoing = ThumbnailFrameSelection.shouldContinueSampling(
            sampleIndex = request.sampleCount,
            elapsedMs = now - request.firstFrameAtMs,
            maxSamples = ThumbnailProtocol.MAX_SAMPLES,
            budgetMs = ThumbnailProtocol.SAMPLE_BUDGET_MS,
        )
        if (brightEnough || !keepGoing) {
            finishWithBest(request)
        }
    }

    /**
     * 用手上**最亮**的那张位图收尾：写盘、回包。
     *
     * 必须与帧回调在**同一线程**（工作线程）调用：`bestBitmap` 是工作线程状态。
     * 幂等：由 [PendingRequest.finishing] 保证只走一次。
     */
    private fun finishWithBest(request: PendingRequest) {
        if (request.finishing) return
        request.finishing = true
        val chosen = request.bestBitmap
        request.bestBitmap = null
        if (chosen == null) {
            CrashBreadcrumb.mark("thumb:service finish without frame")
            coordinatorHandler.post { complete(request, ok = false, payload = "未采到任何帧") }
            return
        }
        CrashBreadcrumb.mark(
            "thumb:service chosen lum=${request.bestLuminance} samples=${request.sampleCount}",
        )
        val path = runCatching { writeJpeg(request.uri, chosen).absolutePath }
            .getOrElse { t -> "写盘失败：${t.javaClass.simpleName}" }
        chosen.recycleSafely()
        coordinatorHandler.post {
            complete(request, ok = path.endsWith(".jpg"), payload = path)
        }
    }

    private fun Bitmap.recycleSafely() {
        runCatching { if (!isRecycled) recycle() }
    }

    private fun Bitmap.toPixels(): IntArray = runCatching {
        val pixels = IntArray(width * height)
        getPixels(pixels, 0, width, 0, 0, width, height)
        pixels
    }.getOrDefault(IntArray(0))

    private fun complete(request: PendingRequest, ok: Boolean, payload: String) {
        if (request.finished) return
        request.finished = true
        request.timeout?.let { coordinatorHandler.removeCallbacks(it) }
        // GL 资源必须在**创建它的线程**上释放（EGL 上下文属于当前线程）。
        // 在 coordinator 线程上 close() 是错的：那会让 eglMakeCurrent/glDelete* 作用于
        // 一个 current 并不在本线程的上下文 → 释放失败或行为未定义。
        // 所以先在这里解绑表面（跨线程安全，Player 自己会切线程），再把释放投回工作线程。
        runCatching { request.player?.setVideoSurface(null) }
        val worker = request.worker
        val grabber = request.grabber
        if (worker != null) {
            Handler(worker.looper).post {
                // 后备位图由工作线程回收（异常/超时路径下可能仍持有）
                request.bestBitmap?.recycleSafely()
                request.bestBitmap = null
                runCatching { grabber?.close() }
                runCatching { request.player?.release() }
                request.player = null
                request.grabber = null
                worker.quitSafely()
            }
        } else {
            runCatching { request.player?.release() }
            request.player = null
            request.grabber = null
        }
        request.worker = null
        active.remove(request)

        val reply = Message.obtain(null, ThumbnailProtocol.MSG_RESULT).apply {
            data = Bundle().apply {
                putBoolean(ThumbnailProtocol.KEY_OK, ok)
                putString(ThumbnailProtocol.KEY_PAYLOAD, payload)
            }
        }
        runCatching { request.replyTo?.send(reply) }
        CrashBreadcrumb.mark("thumb:service reply ok=$ok frame=${request.frameSeen}")
        pump()
    }

    /**
     * 落盘并返回文件。
     *
     * 文件名由 URI 的哈希决定：同一 URI 重复请求命中同一文件（天然幂等），换 URI 自动换文件。
     * 用 `hashCode` 而不是原始名，避免路径分隔符与非法字符。
     */

    /**
     * 落盘到**传输目录**并返回文件（主进程读走即删，见 [ThumbnailProtocol.TRANSPORT_DIR]）。
     *
     * 文件名由 URI 的哈希决定：同一 URI 重复请求写同一个文件（天然幂等），换 URI 自动换文件。
     * 用 `hashCode` 而不是原始名，避免路径分隔符与非法字符。
     */
    private fun writeJpeg(uriString: String, bitmap: Bitmap): File {
        val dir = File(cacheDir, ThumbnailProtocol.TRANSPORT_DIR).apply { mkdirs() }
        // 顺手清掉上次遗留的传输文件（正常路径下主进程会删，异常退出会留下）
        runCatching {
            dir.listFiles()?.forEach { if (it.name.endsWith(".tmp")) it.delete() }
        }
        val name = "${uriString.hashCode().toUInt().toString(16)}.jpg"
        val file = File(dir, name)
        val tmp = File(dir, "$name.tmp")
        FileOutputStream(tmp).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, ThumbnailProtocol.JPEG_QUALITY, out)
        }
        // 先写临时文件再改名：主进程可能并发读，直接写目标文件会读到半张图
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
        CrashBreadcrumb.mark("thumb:service jpeg ${file.length()}B")
        return file
    }

    private companion object {
        const val KEY_URI = "uri"
    }
}
