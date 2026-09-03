package com.example.videocompare.analysis

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import java.io.IOException

object DifferenceFrameCapture {
    fun fileName(positionMs: Long): String = "video_difference_${positionMs.coerceAtLeast(0L)}ms.png"

    fun saveDifference(
        context: Context,
        referenceUri: Uri,
        targetUri: Uri,
        positionMs: Long,
        alignmentMode: AlignmentMode,
        roi: NormalizedRoi? = null,
    ): Boolean {
        val reference = extractFrame(context, referenceUri, positionMs) ?: return false
        val rawTarget = extractFrame(context, targetUri, positionMs) ?: return false
        val target = when {
            reference.width == rawTarget.width && reference.height == rawTarget.height -> rawTarget
            alignmentMode.allowsResize -> Bitmap.createScaledBitmap(rawTarget, reference.width, reference.height, true)
            else -> return false
        }

        val region = roi?.toPixels(reference.width, reference.height)
        val outputWidth = region?.width ?: reference.width
        val outputHeight = region?.height ?: reference.height
        val left = region?.left ?: 0
        val top = region?.top ?: 0
        val pixelCount = outputWidth * outputHeight
        val referencePixels = IntArray(pixelCount)
        val targetPixels = IntArray(pixelCount)
        val outputPixels = IntArray(pixelCount)
        reference.getPixels(referencePixels, 0, outputWidth, left, top, outputWidth, outputHeight)
        target.getPixels(targetPixels, 0, outputWidth, left, top, outputWidth, outputHeight)
        referencePixels.indices.forEach { index ->
            outputPixels[index] = DifferenceImageGenerator.absoluteDifference(referencePixels[index], targetPixels[index])
        }
        val output = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
        output.setPixels(outputPixels, 0, outputWidth, 0, 0, outputWidth, outputHeight)
        return saveBitmap(context, output, positionMs)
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

    private fun saveBitmap(context: Context, bitmap: Bitmap, positionMs: Long): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName(positionMs))
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/VideoCompare")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        return try {
            val saved = context.contentResolver.openOutputStream(uri)?.use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            } ?: false
            if (!saved) context.contentResolver.delete(uri, null, null)
            saved
        } catch (_: IOException) {
            context.contentResolver.delete(uri, null, null)
            false
        }
    }
}
