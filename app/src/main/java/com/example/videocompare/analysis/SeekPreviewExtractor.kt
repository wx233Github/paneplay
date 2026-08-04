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

data class SeekPreviewPair(
    val reference: Bitmap,
    val compare: Bitmap,
)

object SeekPreviewExtractor {
    fun extract(
        context: Context,
        referenceUri: Uri,
        compareUri: Uri,
        positionMs: Long,
        maxWidth: Int = 320,
    ): SeekPreviewPair? {
        val reference = extractFrame(context, referenceUri, positionMs, maxWidth) ?: return null
        val compare = extractFrame(context, compareUri, positionMs, maxWidth) ?: return null
        return SeekPreviewPair(reference, compare)
    }

    class Session(
        private val context: Context,
        private val referenceUri: Uri,
        private val compareUri: Uri,
        private val maxWidth: Int = 320,
    ) : AutoCloseable {
        private val referenceRetriever = MediaMetadataRetriever()
        private val compareRetriever = MediaMetadataRetriever()

        init {
            referenceRetriever.setDataSource(context, referenceUri)
            compareRetriever.setDataSource(context, compareUri)
        }

        @Synchronized
        private fun extractFramePair(positionMs: Long): SeekPreviewPair? = runCatching {
            val referenceFrame = scaledFrame(referenceRetriever, positionMs) ?: return null
            val compareFrame = scaledFrame(compareRetriever, positionMs) ?: return null
            SeekPreviewPair(referenceFrame, compareFrame)
        }.getOrNull()

        suspend fun extract(positionMs: Long): SeekPreviewPair? = runCatching {
            coroutineScope {
                async(Dispatchers.IO) { extractFramePair(positionMs) }.await()
            }
        }.getOrNull()

        override fun close() {
            referenceRetriever.release()
            compareRetriever.release()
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
