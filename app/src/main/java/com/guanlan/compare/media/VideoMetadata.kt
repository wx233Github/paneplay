package com.guanlan.compare.media

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import com.guanlan.compare.diagnostics.RuntimeLog
import com.guanlan.compare.playback.VideoDynamicRange
import com.guanlan.compare.playback.VideoDynamicRangeDetector

data class VideoPlaybackProfile(
    val width: Int,
    val height: Int,
    val dynamicRange: VideoDynamicRange,
    val decoderAvailable: Boolean = true,
)

data class VideoMetadata(
    val width: Int,
    val height: Int,
    val mimeType: String?,
    val codecString: String? = null,
    val frameRate: Float? = null,
    val displayName: String? = null,
    val dynamicRange: VideoDynamicRange = VideoDynamicRange.SDR,
    val decoderAvailable: Boolean = true,
    val bitrateBps: Long? = null,
    /** KEY_COLOR_TRANSFER 原始值：SDR 判定、检查页范围一致性比对用 */
    val colorTransfer: Int? = null,
    /** KEY_COLOR_STANDARD 原始值：BT.2020 广色域判定用 */
    val colorStandard: Int? = null,
    /** KEY_COLOR_RANGE 原始值：limited/full */
    val colorRange: Int? = null,
)

object VideoMetadataLabel {
    fun format(
        width: Int,
        height: Int,
        mimeType: String?,
        frameRate: Float? = null,
        bitrateBps: Long? = null,
    ): String {
        val resolution = if (width > 0 && height > 0) "${width}×${height}" else null
        val codec = when (mimeType) {
            "video/avc" -> "H.264"
            "video/hevc" -> "HEVC"
            "video/x-vnd.on2.vp9" -> "VP9"
            "video/av01" -> "AV1"
            else -> null
        }
        val rate = frameRate?.takeIf { it > 0f }?.let { "${kotlin.math.round(it).toInt()}fps" }
        val bitrate = bitrateBps?.takeIf { it > 0L }?.let(::formatBitrate)
        return listOfNotNull(resolution, codec, rate, bitrate).joinToString(" · ")
    }

    fun formatBitrate(bps: Long): String = when {
        bps >= 1_000_000L -> "%.1fMbps".format(bps / 1_000_000.0)
        else -> "${bps / 1_000}kbps"
    }
}

object VideoMetadataReader {
    /**
     * 读容器轨道元数据。
     *
     * 与播放器（ExoPlayer）是**两套独立实现**：这里走系统 `MediaExtractor`，它对某些容器的
     * 特征识别不出来（真机实证：`.ts` 里的 Dolby Vision 读不出 → `dynamicRange` 缺失 →
     * 调用方按 SDR 播 → 画面偏色）。因此成功与失败两条路都必须留读数，
     * 否则「为什么读不出、读出来的是什么」只能靠猜。
     */
    fun read(context: Context, uri: Uri): VideoMetadata? {
        // 数据源形态：失败时它区分「拿不到 fd」与「fd 拿到了但解析不了」
        var source = "none"
        val outcome = runCatching {
            val extractor = MediaExtractor()
            val descriptor = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")
            }.getOrNull()
            try {
                if (descriptor != null) {
                    source = "fd(len=${descriptor.length} offset=${descriptor.startOffset})"
                    if (descriptor.startOffset > 0L || descriptor.length >= 0L) {
                        extractor.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
                    } else {
                        extractor.setDataSource(descriptor.fileDescriptor)
                    }
                } else {
                    source = "uri"
                    extractor.setDataSource(context, uri, null)
                }
                val formats = (0 until extractor.trackCount).map { extractor.getTrackFormat(it) }
                // B0.5（2026-11-16 用户报「番剧字幕白字黑底、颜色被覆盖」）：逐轨打 mime 与
                // 初始化数据（csd）长度，回答「这支文件有没有字幕轨、是不是 text/ssa」——
                // 字幕取证必须落在对的文件上（4K 那支 tracks=2 本来就只有视频+音频）。
                RuntimeLog.log(
                    "meta:tracks seg=${uri.lastPathSegment} " +
                        formats.indices.joinToString(" ") { i ->
                            val f = formats[i]
                            val csd = listOf("csd-0", "csd-1").sumOf { key ->
                                runCatching { f.getByteBuffer(key)?.remaining() }.getOrNull() ?: 0
                            }
                            "[${i}] mime=${f.getString(MediaFormat.KEY_MIME)} csd=$csd"
                        } +
                        " source=$source",
                )
                val format = formats.firstOrNull {
                    it.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
                }
                if (format == null) {
                    // 有轨道但没有视频轨：纯音频，或容器里的编码系统识别不出来
                    RuntimeLog.log(
                        "meta:novideo seg=${uri.lastPathSegment} tracks=${formats.size} source=$source",
                    )                    // 系统解析器认不出视频轨时，自己到 TS 的 PMT 里找杜比视界信令。
                    // 杜比视界在 TS 里只写在 PMT 描述符（0xB0 DOVI Video Stream Descriptor，
                    // 或 0x05 registration + "DOVI"），而 Android 的 MediaExtractor 与
                    // media3 的 TsExtractor 都不解析它们 —— 结果是 DV 被当成普通 HEVC：
                    // 解码器选错（画面偏色），表面类型与 HDR 决策也一并走错。
                    if (TsDolbyVisionProbe.probe(context, uri) != null) {
                        VideoMetadata(
                            width = 0,
                            height = 0,
                            mimeType = null,
                            dynamicRange = VideoDynamicRange.DOLBY_VISION,
                        )
                    } else {
                        null
                    }
                } else {
                    RuntimeLog.log(
                        "meta:ok seg=${uri.lastPathSegment} tracks=${formats.size} " +
                            "mime=${format.getString(MediaFormat.KEY_MIME)} " +
                            "codecs=${format.getString(MediaFormat.KEY_CODECS_STRING)} " +
                            "size=${format.getIntegerOrNull(MediaFormat.KEY_WIDTH)}" +
                            "x${format.getIntegerOrNull(MediaFormat.KEY_HEIGHT)} " +
                            "transfer=${format.getIntegerOrNull(MediaFormat.KEY_COLOR_TRANSFER)} " +
                            "source=$source",
                    )
                    VideoMetadata(
                        width = if (format.containsKey(MediaFormat.KEY_WIDTH)) format.getInteger(MediaFormat.KEY_WIDTH) else 0,
                        height = if (format.containsKey(MediaFormat.KEY_HEIGHT)) format.getInteger(MediaFormat.KEY_HEIGHT) else 0,
                        mimeType = format.getString(MediaFormat.KEY_MIME),
                        codecString = format.getString(MediaFormat.KEY_CODECS_STRING),
                        frameRate = format.getFloatOrNull(MediaFormat.KEY_FRAME_RATE),
                        displayName = context.contentResolver.query(
                            uri,
                            arrayOf(OpenableColumns.DISPLAY_NAME),
                            null,
                            null,
                            null,
                        )?.use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(0) else null
                        },
                        dynamicRange = dynamicRange(format),
                        colorTransfer = format.getIntegerOrNull(MediaFormat.KEY_COLOR_TRANSFER),
                        colorStandard = format.getIntegerOrNull(MediaFormat.KEY_COLOR_STANDARD),
                        colorRange = format.getIntegerOrNull(MediaFormat.KEY_COLOR_RANGE),
                        decoderAvailable = decoderAvailable(format),
                        bitrateBps = bitrateBps(format, descriptor),
                    )
                }
            } finally {
                extractor.release()
                descriptor?.close()
            }
        }
        outcome.exceptionOrNull()?.let { e ->
            // 失败是罕见路径，这里的两次 binder 查询不在热路径上
            val name = runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { if (it.moveToFirst()) it.getString(0) else null }
            }.getOrNull() ?: uri.lastPathSegment
            val resolverMime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            RuntimeLog.log(
                "meta:fail name=$name uri=$uri resolverMime=$resolverMime source=$source " +
                    "ex=${e.javaClass.simpleName} msg=${e.message}",
            )
        }
        return outcome.getOrNull()
    }

    fun maxConcurrentHardwareDecoders(): Int {
        val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
        return codecList.codecInfos.count { !it.isSoftwareOnly && !it.isEncoder }
    }

    private fun bitrateBps(format: MediaFormat, descriptor: AssetFileDescriptor?): Long? {
        // 优先取轨道元数据里的码率；缺失时用文件大小 / 时长估算
        format.getIntegerOrNull(MediaFormat.KEY_BIT_RATE)?.let { return it.toLong() }
        val durationUs = format.getLongOrNull(MediaFormat.KEY_DURATION) ?: return null
        val seconds = durationUs / 1_000_000L
        val sizeBytes = descriptor?.length?.takeIf { it > 0L } ?: return null
        if (seconds <= 0L) return null
        return sizeBytes * 8L / seconds
    }

    private fun dynamicRange(format: MediaFormat): VideoDynamicRange {
        val transfer = format.getIntegerOrNull(MediaFormat.KEY_COLOR_TRANSFER)
        return VideoDynamicRangeDetector.detect(
            mimeType = format.getString(MediaFormat.KEY_MIME),
            codecString = format.getString(MediaFormat.KEY_CODECS_STRING),
            hdr10Transfer = transfer == MediaFormat.COLOR_TRANSFER_ST2084,
            hlgTransfer = transfer == MediaFormat.COLOR_TRANSFER_HLG,
        )
    }


    private fun decoderAvailable(format: MediaFormat): Boolean = runCatching {
        MediaCodecList(MediaCodecList.ALL_CODECS).findDecoderForFormat(format) != null
    }.getOrDefault(false)

    private fun MediaFormat.getIntegerOrNull(key: String): Int? =
        if (containsKey(key)) getInteger(key) else null

    private fun MediaFormat.getLongOrNull(key: String): Long? =
        if (containsKey(key)) getLong(key) else null

    private fun MediaFormat.getFloatOrNull(key: String): Float? =
        if (!containsKey(key)) null else runCatching { getFloat(key) }.getOrElse { getInteger(key).toFloat() }
}
