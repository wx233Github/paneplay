package com.guanlan.compare.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.media.Image
import android.media.ImageReader
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.guanlan.compare.diagnostics.RuntimeLog
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * 项目库缩略图，**双路径**（按开销从低到高）：
 *
 * 1. [readWithRetriever]：系统 `MediaMetadataRetriever`，快、覆盖大多数容器；
 * 2. [readWithExoPlayer]：ExoPlayer 抽帧，兜底它读不出视频轨的容器 —— MPEG-TS 是典型
 *    （它与 `MediaExtractor` 同源读不出 TS 的视频轨，而 ExoPlayer 用的是播放同一套解析器）。
 *
 * 为什么不再"只用 ExoPlayer"：它对少数流会抽帧超时，而 `MediaMetadataRetriever` 本来能出图；
 * 串起来才不会把本来能用的场景一起拖垮（曾经因为只用 ExoPlayer 且建播放器用错线程，
 * 让**所有**缩略图一起消失）。
 */
object VideoThumbnailReader {

    /** 缩略图最大宽度；按视频真实宽高比等比缩到这一档。 */
    private const val MAX_THUMB_WIDTH = 512

    /** 抽帧等待首帧的上限。音频文件、损坏流都不该把调用方挂住。 */
    private const val TIMEOUT_MS = 5_000L

    fun read(context: Context, uri: Uri): Bitmap? =
        readWithRetriever(context, uri) ?: readWithExoPlayer(context, uri)

    /** 首选路径：系统解析器。会为 MPEG-TS 返回 null，那种情况交给下面的 ExoPlayer。 */
    private fun readWithRetriever(context: Context, uri: Uri): Bitmap? = runCatching {
        MediaMetadataRetriever().use { retriever ->
            retriever.setDataSource(context, uri)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            if (width == null || height == null || width <= 0 || height <= 0) {
                // 元数据缺失时退回原尺寸帧（仅做兜底，避免生成整幅大图失败）
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } else {
                val scale = minOf(1f, MAX_THUMB_WIDTH.toFloat() / width)
                retriever.getScaledFrameAtTime(
                    0L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    (width * scale).toInt().coerceAtLeast(1),
                    (height * scale).toInt().coerceAtLeast(1),
                )
            }
        }
    }.getOrNull()

    private fun readWithExoPlayer(context: Context, uri: Uri): Bitmap? {
        val thread = HandlerThread("guanlan-thumbnail").apply { start() }
        val handler = Handler(thread.looper)
        val frameReady = CountDownLatch(1)
        val bitmap = AtomicReference<Bitmap?>(null)
        // 记录卡在哪一步：超时后靠它区分「尺寸回调没来」和「有表面但没帧」
        val stage = AtomicReference("init")
        var player: ExoPlayer? = null
        var imageReader: ImageReader? = null
        // ⚠ 播放器**必须**在它自己的 Looper 上创建：media3 的 ExoPlayerImpl 构造会校验
        // 「当前线程 == applicationLooper」，在 `Dispatchers.IO` 的线程池线程（无 Looper）
        // 直接抛 IllegalStateException —— 曾经因此让所有缩略图变成 null。
        handler.post {
            try {
                val exoPlayer = ExoPlayer.Builder(context.applicationContext).build()
                player = exoPlayer
                // ⚠ 抽帧绝不能出声：项目库会给每个会话并发调一次，而 ExoPlayer 默认连音频一起播
                // —— 实测「打开 app 还没进会话就听到声音」。除关音量外还禁用音频轨，连解码都不做。
                exoPlayer.volume = 0f
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
                // 先不给 surface：拿到真实尺寸才能建不变形的 ImageReader。
                // 无 surface 时视频帧被丢弃，不阻塞解码，所以这里不必等它起播。
                exoPlayer.setVideoSurface(null)
                exoPlayer.addListener(object : Player.Listener {
                    override fun onVideoSizeChanged(videoSize: VideoSize) {
                        stage.set("size=${videoSize.width}x${videoSize.height}")
                        if (videoSize.width <= 0 || videoSize.height <= 0) return
                        val scale = minOf(1f, MAX_THUMB_WIDTH.toFloat() / videoSize.width)
                        val width = (videoSize.width * scale).toInt().coerceAtLeast(1)
                        val height = (videoSize.height * scale).toInt().coerceAtLeast(1)
                        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
                        reader.setOnImageAvailableListener({ source ->
                            val image = source.acquireLatestImage()
                                ?: return@setOnImageAvailableListener
                            stage.set("frame")
                            image.use {
                                if (bitmap.get() == null) bitmap.set(it.toBitmap())
                            }
                            frameReady.countDown()
                        }, handler)
                        imageReader = reader
                        exoPlayer.setVideoSurface(reader.surface)
                    }
                })
                exoPlayer.setMediaItem(MediaItem.fromUri(uri))
                exoPlayer.prepare()
                exoPlayer.playWhenReady = true
            } catch (t: Throwable) {
                stage.set("fail:${t.javaClass.simpleName}:${t.message}")
                RuntimeLog.log("thumb:fail seg=${uri.lastPathSegment} ${t.javaClass.simpleName}: ${t.message}")
                frameReady.countDown()
            }
        }
        // 在调用方（IO）线程等首帧：handler 线程不能阻塞，否则 ImageReader 回调排不进来
        val ready = frameReady.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        handler.post {
            runCatching { imageReader?.close() }
            runCatching { player?.release() }
            thread.quitSafely()
        }
        val result = bitmap.get()
        RuntimeLog.log(
            "thumb:${if (result != null) "ok" else "null"} seg=${uri.lastPathSegment} " +
                "ready=$ready stage=${stage.get()} size=${result?.width}x${result?.height}",
        )
        return result
    }

    /** ImageReader 给的是带行填充的 RGBA_8888，按 pixelStride/rowStride 还原。 */
    private fun Image.toBitmap(): Bitmap {
        val plane = planes[0]
        val rowPadding = plane.rowStride - plane.pixelStride * width
        val padded = Bitmap.createBitmap(
            width + rowPadding / plane.pixelStride,
            height,
            Bitmap.Config.ARGB_8888,
        )
        plane.buffer.rewind()
        padded.copyPixelsFromBuffer(plane.buffer)
        if (rowPadding == 0) return padded
        val cropped = Bitmap.createBitmap(padded, 0, 0, width, height)
        padded.recycle()
        return cropped
    }
}
