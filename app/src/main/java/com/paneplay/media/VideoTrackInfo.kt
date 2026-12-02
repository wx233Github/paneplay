package com.paneplay.media

import android.content.Context
import android.media.MediaFormat
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Tracks
import androidx.media3.inspector.MediaExtractorCompat
import com.paneplay.diagnostics.RuntimeLog

/**
 * 一条视频的**轨道读数**（图三那面板要显示的东西）。
 *
 * 全部字段可空：探不动时宁可整项不显示，也不要编一个「未知」的假值填进去。
 */
internal data class VideoTrackInfo(
    val videoMime: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val frameRate: Float? = null,
    val bitrateBps: Long? = null,
    val codecsString: String? = null,
    val audioMime: String? = null,
    /** 音频轨的采样率（Hz）。图六那一行。 */
    val audioSampleRate: Int? = null,
    /** 音频轨声道数。 */
    val audioChannelCount: Int? = null,
    /** 音频轨声明的码率（bps）。 */
    val audioBitrateBps: Long? = null,
)

/**
 * 读轨道信息。
 *
 * ## 为什么用 `MediaExtractorCompat` 而不是 `MetadataRetriever`
 * 两者都在 `media3-inspector` 里。`MetadataRetriever` 回的是 `ListenableFuture<TrackGroupArray>`，
 * 要接一层 Future→协程桥（本仓没有 `kotlinx-coroutines-guava`）；而 `MediaExtractorCompat` 是
 * **同步**的 `getTrackFormat(i) → MediaFormat`，正好是「点开面板读一次」这种一次性场景。
 * 取帧那条路另有 `inspector-frame`，两不相干。
 *
 * ## 为什么不用 `VideoMetadataReader`
 * 那个是**播放链路**的读数（判 HDR/杜比视界、决定软硬解、给检查页比对色彩范围），走
 * `MediaMetadataRetriever` + 专用解码器判定；这里要的是「文件里有什么轨道」的展示读数。
 * 两者目标不同，混在一起会让播放链路的判定被展示需求牵着走。
 *
 * 失败一律回 null（界面画「读不到轨道信息」），不抛。读取走调用方的 IO 线程。
 */
internal object VideoTrackInfoReader {
    fun read(context: Context, uri: Uri, filePath: String? = null): VideoTrackInfo? =
        runCatching {
            // `MediaExtractorCompat` **不实现** `AutoCloseable`（javap 核对过），`use {}` 编译不过，
            // 只能 try/finally 显式 release —— 漏掉它就是一个每次都泄漏一个 extractor 的面板。
            val extractor = MediaExtractorCompat(context)
            var openPfd: android.os.ParcelFileDescriptor? = null
            try {
                // 文件系统那一路的行是 `file:` URI（甚至只有 filePath），MediaExtractorCompat
                // 对它们要拿路径；content URI 走 (context, uri) 那个重载。
                // filePath 优先；否则当 uri 是「裸路径里含 # / ? 被 Uri.parse 拆成 fragment/query」时
                // （文件名含 # 的本地文件，如 Telegram 下载），用 uri.toString() 还原成完整文件路径再读，
                // 否则 setDataSource 会拿到带 fragment 的 uri 抛 FileDataSourceException（用户 2026-11-25 报）。
                // 裸路径被 Uri.parse 拆出 fragment/query 时，**优先**用原始字符串还原完整路径；
                // 传进来的 filePath 往往是同一 uri 被截断后的 path（非空、但少了 # 之后的部分），不能先信它。
                // 本地文件必须走 `Uri.fromFile(File(path))` → FileDataSource，而**不能**把路径字符串
                // 直接喂给 setDataSource(String)：那样 Media3 会把字符串再当成 URI 解析一次，文件名里的
                // `#` 被当作 fragment，抛 FileDataSourceException「uri has query and/or fragment」
                // （用户 2026-11-25 报「读不到媒体信息」，文件名含 `#`）。fromFile 会把 `#` 正确转义。
                // 重建被 Uri.parse 拆开的完整路径：把 fragment/query 原样拼回（`path?query#fragment`）。
                // 传进来的 filePath 往往是同一 uri 被 § 截断后的 path（非空但少了 fragment），不能先信它。
                // 只要有 fragment/query 就按「裸路径被 Uri.parse 拆开」还原，不再要求 scheme 为 file：
                // content:// 行的 path 不是 /storage 且无 fragment，不受影响；而 scheme 非 file 又带
                // fragment 的路径若不还原，会走到下面 else 分支 setDataSource(context, uri) 抛
                // FileDataSourceException（用户 2026-11-26 日志 path=/storage/…存在感 零 fragment=2.mp4）。
                val reconstructed = if ((uri.scheme == null || uri.scheme == "file") &&
                    (uri.fragment != null || uri.query != null)
                ) {
                    buildString {
                        append(uri.path.orEmpty())
                        if (uri.query != null) { append('?'); append(uri.query) }
                        if (uri.fragment != null) { append('#'); append(uri.fragment) }
                    }
                } else {
                    null
                }
                // 不要用 File.exists() 过滤：scoped storage 下对可读文件 File.exists() 也可能返回 false，
                // 会把已还原好的路径误判成不存在而退回带 fragment 的 uri，再次抛 FileDataSourceException。
                val localPath: String? = when {
                    !reconstructed.isNullOrBlank() -> reconstructed
                    !filePath.isNullOrBlank() -> filePath
                    uri.scheme == "file" && !uri.path.isNullOrBlank() -> uri.path
                    else -> null
                }
                if (com.paneplay.BuildConfig.DEBUG) {
                    RuntimeLog.log(
                        "vinfo:path scheme=${uri.scheme} path=${uri.path} frag=${uri.fragment} " +
                            "q=${uri.query} filePath=$filePath localPath=$localPath",
                    )
                }
                if (localPath != null) {
                    // 用文件描述符而非 Uri：MediaExtractorCompat 对 file Uri 会把已解码的 path（仍含 '#'）
                    // 再当字符串/URI 解析一次，文件名里的 '#' 又被拆成 fragment（用户 2026-11-26 日志
                    // localPath 正确但 setDataSource 仍抛 uri has query and/or fragment）。fd 由内核
                    // 直接 open()，'#' 不再参与任何 URI 解析。
                    // 评审 2026-11-29：不能在 setDataSource 后立刻关 fd —— getTrackFormat 在其后才读，
                    // 故 pfd 持有到外层 finally（extractor.release 之后）再关。
                    openPfd = android.os.ParcelFileDescriptor.open(
                        java.io.File(localPath), android.os.ParcelFileDescriptor.MODE_READ_ONLY,
                    )
                    extractor.setDataSource(openPfd!!.fileDescriptor)
                } else {
                    extractor.setDataSource(context, uri, emptyMap())
                }

                var info = VideoTrackInfo()
                for (index in 0 until extractor.trackCount) {
                    val format = runCatching { extractor.getTrackFormat(index) }.getOrNull() ?: continue
                    val mime = format.getString(MediaFormat.KEY_MIME)
                    when {
                        mime?.startsWith("video/") == true -> info = info.copy(
                            videoMime = mime,
                            width = format.intOrNull(MediaFormat.KEY_WIDTH),
                            height = format.intOrNull(MediaFormat.KEY_HEIGHT),
                            frameRate = format.floatOrNull(MediaFormat.KEY_FRAME_RATE),
                            bitrateBps = format.intOrNull(MediaFormat.KEY_BIT_RATE)?.toLong(),
                            codecsString = format.stringOrNull(KEY_CODECS_STRING),
                        )

                        mime?.startsWith("audio/") == true && info.audioMime == null ->
                            info = info.copy(
                                audioMime = mime,
                                audioSampleRate = format.intOrNull(MediaFormat.KEY_SAMPLE_RATE),
                                audioChannelCount = format.intOrNull(MediaFormat.KEY_CHANNEL_COUNT),
                                audioBitrateBps = format.intOrNull(MediaFormat.KEY_BIT_RATE)?.toLong(),
                            )
                    }
                }
                // 轨道里没写码率是常态（很多 mp4 只在 mdat 里隐含）。这里**不猜**：
                // 面板另有「平均码率」= 文件大小 / 时长（标签上写明是平均值）。
                info.takeIf { it.videoMime != null }
            } finally {
                extractor.release()
                runCatching { openPfd?.close() }
            }
        }.onFailure {
            RuntimeLog.log("vinfo:read-fail ex=${it.javaClass.simpleName} msg=${it.message}")
        }.getOrNull()

    /** `MediaFormat` 取值：不存在时 `getInteger` 会抛，故逐个 runCatching。 */
    private fun MediaFormat.intOrNull(key: String): Int? =
        runCatching { getInteger(key) }.getOrNull()

    private fun MediaFormat.floatOrNull(key: String): Float? =
        runCatching { getFloat(key) }.getOrNull()

    private fun MediaFormat.stringOrNull(key: String): String? =
        runCatching { getString(key) }.getOrNull()

    /**
     * `MediaFormat.KEY_CODECS_STRING`（RFC 6381 码流串，如 `hev1.1.6.L93.B0`）。
     *
     * 常量本身在 API 24+ 就有，但本仓 compileSdk 是 37，直接用常量而不是字面量
     * —— 写成 `"codecs-string"` 会在常量改名后静默失效。
     */
    private val KEY_CODECS_STRING = MediaFormat.KEY_CODECS_STRING
}

/**
 * MIME → 人读的编码器名（图三那行「H.265 / HEVC (High Efficiency Video Coding)」）。
 *
 * 纯函数，可门。只映射**本仓真的会见到的**那些：AOSP codec2 覆盖 H.264/HEVC/VP9/AV1/MPEG-4，
 * 其余回落到 MIME 原样（宁可显示 `video/x-ms-wmv` 也不要显示「未知编码器」——
 * 前者至少能拿去搜，后者什么信息都没有）。
 */
internal fun videoCodecLabel(mime: String?): String? = when (mime) {
    null -> null
    "video/avc" -> "H.264 / AVC"
    "video/hevc" -> "H.265 / HEVC"
    "video/x-vnd.on2.vp9" -> "VP9"
    "video/x-vnd.on2.vp8" -> "VP8"
    "video/av01" -> "AV1"
    "video/mp4v-es" -> "MPEG-4 Visual"
    "video/mpeg2" -> "MPEG-2"
    "video/3gpp" -> "H.263"
    "video/dolby-vision" -> "Dolby Vision"
    else -> mime
}

/** 容器 MIME → 人读的格式名（图三那行「QuickTime / MOV」）。同样回落到原样。 */
internal fun containerLabel(mime: String?): String? = when (mime) {
    null -> null
    "video/mp4" -> "MP4"
    "video/quicktime" -> "QuickTime / MOV"
    "video/x-matroska" -> "Matroska / MKV"
    "video/webm" -> "WebM"
    "video/mp2t" -> "MPEG-TS"
    "video/x-msvideo" -> "AVI"
    else -> mime
}

/**
 * live 播放器的轨道 → 中性模型（**播放页那侧**的数据来源）。
 *
 * 与 [VideoTrackInfoReader] 的区别是**读哪儿**：这里读 `Player.currentTracks`，即**正在播的那条流**
 * （自适应码率下会随换档变化），而不是把文件重新打开读一遍。
 *
 * 挑选规则：优先**选中**的视频组（自适应下多组只有一个在播），没有选中的才退回第一个；音频同理。
 * 一组视频轨都没有 → null（界面画失败态，**不编造**）。纯函数，可门。
 */
internal fun videoTrackInfoFromPlayerTracks(tracks: Tracks?): VideoTrackInfo? {
    val groups = tracks?.groups ?: return null
    val video = groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }
        ?: groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO }
        ?: return null
    val format = video.getTrackFormat(0)
    val audioFormat = (
        groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
            ?: groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO }
    )?.getTrackFormat(0)
    return VideoTrackInfo(
        videoMime = format.sampleMimeType ?: format.containerMimeType,
        width = format.width.takeIf { it > 0 },
        height = format.height.takeIf { it > 0 },
        frameRate = format.frameRate.takeIf { it > 0f },
        // `Format.NO_VALUE`（-1）与 0 都要落成 null：否则面板会画「比特率 -1.0 Mbps」
        bitrateBps = format.bitrate.takeIf { it != Format.NO_VALUE && it > 0 }?.toLong()
            ?: format.averageBitrate.takeIf { it != Format.NO_VALUE && it > 0 }?.toLong(),
        codecsString = format.codecs,
        audioMime = audioFormat?.sampleMimeType ?: audioFormat?.containerMimeType,
        audioSampleRate = audioFormat?.sampleRate?.takeIf { it > 0 },
        audioChannelCount = audioFormat?.channelCount?.takeIf { it > 0 },
        audioBitrateBps = audioFormat?.bitrate?.takeIf { it != Format.NO_VALUE && it > 0 }?.toLong(),
    )
}

/**
 * 开播时读到的 [VideoMetadata] → 中性模型（播放页的**兜底**）。
 *
 * 为什么需要兜底：刚进播放页或还在缓冲时 `currentTracks` 可能还是空的，而这时的分辨率/帧率/码率
 * 其实在开播前就由 `VideoMetadataReader` 读到了（判 HDR 与软硬解用的那份）。手上明明有数据却画
 * 「读不到轨道信息」= 骗用户。编码器名与音频轨这两项它给不了 → 留 null，整行不画。
 */
internal fun videoTrackInfoFromMetadata(metadata: VideoMetadata?): VideoTrackInfo? {
    if (metadata == null) return null
    val hasAnything = metadata.width > 0 ||
        metadata.height > 0 ||
        metadata.mimeType != null ||
        metadata.codecString != null
    if (!hasAnything) return null
    return VideoTrackInfo(
        videoMime = metadata.mimeType,
        width = metadata.width.takeIf { it > 0 },
        height = metadata.height.takeIf { it > 0 },
        frameRate = metadata.frameRate?.takeIf { it > 0f },
        bitrateBps = metadata.bitrateBps?.takeIf { it > 0 },
        codecsString = metadata.codecString,
    )
}
