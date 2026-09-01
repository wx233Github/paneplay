package com.example.videocompare.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri

object VideoThumbnailReader {
    private const val MAX_THUMB_WIDTH = 512

    fun read(context: Context, uri: Uri): Bitmap? = runCatching {
        MediaMetadataRetriever().use { retriever ->
            retriever.setDataSource(context, uri)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            if (width == null || height == null || width <= 0 || height <= 0) {
                // 元数据缺失时退回原尺寸帧（仅做兜底，避免生成整幅大图失败）
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } else {
                val scale = kotlin.math.min(1f, MAX_THUMB_WIDTH.toFloat() / width)
                val scaledWidth = (width * scale).toInt().coerceAtLeast(1)
                val scaledHeight = (height * scale).toInt().coerceAtLeast(1)
                retriever.getScaledFrameAtTime(
                    0L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    scaledWidth,
                    scaledHeight,
                )
            }
        }
    }.getOrNull()
}
