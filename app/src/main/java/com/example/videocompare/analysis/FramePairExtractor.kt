package com.example.videocompare.analysis

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri

data class FramePair(val reference: Bitmap, val target: Bitmap)

object FramePairExtractor {
    fun extract(
        context: Context,
        referenceUri: Uri,
        targetUri: Uri,
        positionMs: Long,
        alignmentMode: AlignmentMode,
    ): FramePair? {
        val reference = extractFrame(context, referenceUri, positionMs) ?: return null
        val rawTarget = extractFrame(context, targetUri, positionMs) ?: return null
        val target = when {
            reference.width == rawTarget.width && reference.height == rawTarget.height -> rawTarget
            alignmentMode.allowsResize -> Bitmap.createScaledBitmap(rawTarget, reference.width, reference.height, true)
            else -> return null
        }
        return FramePair(reference, target)
    }

    private fun extractFrame(context: Context, uri: Uri, positionMs: Long): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.getFrameAtTime(FrameCapture.timestampUs(positionMs), MediaMetadataRetriever.OPTION_CLOSEST)
        } catch (_: RuntimeException) {
            null
        } finally {
            retriever.release()
        }
    }
}
