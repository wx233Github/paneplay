package com.example.videocompare.analysis

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import java.io.IOException

object FrameCapture {
    fun timestampUs(positionMs: Long): Long = positionMs.coerceAtLeast(0L) * 1_000L

    fun saveReferenceFrame(context: Context, uri: android.net.Uri, positionMs: Long): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val frame = retriever.getFrameAtTime(timestampUs(positionMs), MediaMetadataRetriever.OPTION_CLOSEST)
                ?: return false
            saveBitmap(context, frame, positionMs)
        } catch (_: RuntimeException) {
            false
        } finally {
            retriever.release()
        }
    }

    private fun saveBitmap(context: Context, bitmap: Bitmap, positionMs: Long): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "video_compare_${positionMs}ms.png")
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
