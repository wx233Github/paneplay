package com.example.videocompare.media

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.MediaCodecList
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import com.example.videocompare.playback.VideoDynamicRange
import com.example.videocompare.playback.VideoDynamicRangeDetector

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
    fun read(context: Context, uri: Uri): VideoMetadata? = runCatching {
        val extractor = MediaExtractor()
        val descriptor = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")
        }.getOrNull()
        try {
            if (descriptor != null) {
                if (descriptor.startOffset > 0L || descriptor.length >= 0L) {
                    extractor.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
                } else {
                    extractor.setDataSource(descriptor.fileDescriptor)
                }
            } else {
                extractor.setDataSource(context, uri, null)
            }
            (0 until extractor.trackCount)
                .map { extractor.getTrackFormat(it) }
                .firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }
                ?.let { format ->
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
    }.getOrNull()

    fun maxConcurrentHardwareDecoders(): Int {
        val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
        return codecList.codecInfos.count { !it.isSoftwareOnly && !it.isEncoder }
    }

    fun countHardwareDecodersForMime(mimeType: String): Int {
        val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
        return codecList.codecInfos.count { info ->
            !info.isSoftwareOnly && !info.isEncoder &&
                info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) }
        }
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
            dolbyVisionProfile = format.getIntegerOrNull(MediaFormat.KEY_PROFILE)?.let(::isDolbyVisionProfile) == true,
        )
    }

    private fun isDolbyVisionProfile(profile: Int): Boolean = profile in setOf(
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvav110,
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvavPen,
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvavPer,
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvavSe,
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheDen,
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheDer,
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheDtb,
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheDth,
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheDtr,
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheSt,
        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheStn,
    )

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
