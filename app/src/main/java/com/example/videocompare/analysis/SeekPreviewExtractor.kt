package com.example.videocompare.analysis

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

data class SeekPreviewFrame(
    val uri: String,
    val label: String,
    val bitmap: Bitmap,
)

/** 拖动进度条时按当前路数提取的多路预览帧集合（2~4 路） */
data class SeekPreviewFrames(
    val frames: List<SeekPreviewFrame>,
)

object SeekPreviewExtractor {
    fun extract(
        context: Context,
        uris: List<Uri>,
        labels: List<String>,
        positionMs: Long,
        maxWidth: Int = 320,
    ): SeekPreviewFrames? {
        if (uris.isEmpty()) return null
        val frames = uris.mapIndexed { index, uri ->
            extractFrame(context, uri, positionMs, maxWidth)
                ?.let { SeekPreviewFrame(uri.toString(), labels.getOrElse(index) { "视频 ${index + 1}" }, it) }
        }
        if (frames.any { it == null }) return null
        @Suppress("UNCHECKED_CAST")
        return SeekPreviewFrames(frames as List<SeekPreviewFrame>)
    }

    class Session(
        private val context: Context,
        private val uris: List<Uri>,
        private val labels: List<String>,
        private val maxWidth: Int = 320,
    ) : AutoCloseable {
        private val retrievers = uris.map { uri ->
            MediaMetadataRetriever().apply { setDataSource(context, uri) }
        }

        @Synchronized
        private fun extractFrames(positionMs: Long): SeekPreviewFrames? = runCatching {
            if (retrievers.isEmpty()) return null
            val frames = retrievers.mapIndexed { index, retriever ->
                val frame = scaledFrame(retriever, positionMs) ?: return null
                SeekPreviewFrame(uris[index].toString(), labels.getOrElse(index) { "视频 ${index + 1}" }, frame)
            }
            SeekPreviewFrames(frames)
        }.getOrNull()

        suspend fun extract(positionMs: Long): SeekPreviewFrames? = runCatching {
            coroutineScope {
                async(Dispatchers.IO) { extractFrames(positionMs) }.await()
            }
        }.getOrNull()

        override fun close() {
            retrievers.forEach { runCatching { it.release() } }
        }

        private fun scaledFrame(retriever: MediaMetadataRetriever, positionMs: Long): Bitmap? {
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: return null
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: return null
            val scale = min(1f, maxWidth.toFloat() / width)
            return retriever.getScaledFrameAtTime(
                FrameCapture.timestampUs(positionMs),
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                (width * scale).roundToInt().coerceAtLeast(1),
                (height * scale).roundToInt().coerceAtLeast(1),
            )
        }
    }

    private fun extractFrame(
        context: Context,
        uri: Uri,
        positionMs: Long,
        maxWidth: Int,
    ): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val sourceWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val sourceHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            if (sourceWidth != null && sourceHeight != null && sourceWidth > 0 && sourceHeight > 0) {
                val scale = min(1f, maxWidth.toFloat() / sourceWidth.toFloat())
                retriever.getScaledFrameAtTime(
                    FrameCapture.timestampUs(positionMs),
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    (sourceWidth * scale).roundToInt().coerceAtLeast(1),
                    (sourceHeight * scale).roundToInt().coerceAtLeast(1),
                )
            } else {
                retriever.getFrameAtTime(FrameCapture.timestampUs(positionMs), MediaMetadataRetriever.OPTION_CLOSEST)
            }
        } catch (_: RuntimeException) {
            null
        } finally {
            retriever.release()
        }
    }
}
