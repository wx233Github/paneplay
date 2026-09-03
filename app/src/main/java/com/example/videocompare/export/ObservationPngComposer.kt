package com.example.videocompare.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.provider.MediaStore
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

object ObservationPngComposer {
    /** 导出降采样：长边超过 maxDimension 时等比缩小，避免 4K 双帧+差异区合成 OOM。 */
    fun downscale(bitmap: Bitmap, maxDimension: Int = 1920): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxDimension) return bitmap
        val scale = maxDimension.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true,
        )
    }

    fun compose(
        reference: Bitmap,
        compare: Bitmap,
        roi: RectF?,
        metadata: String,
        difference: Bitmap? = null,
    ): Bitmap? = runCatching {
        require(reference.width == compare.width && reference.height == compare.height)
        val width = reference.width + compare.width
        val metadataLines = metadata.lines()
        val headerHeight = max(180, metadataLines.size * 32 + 24)
        val roiHeight = roi?.let { (reference.height * it.height()).toInt().coerceAtLeast(1) } ?: 0
        val diffHeight = difference?.height ?: 0
        val outputHeight = outputHeight(headerHeight, reference.height, difference?.height, roiHeight)
        Bitmap.createBitmap(width, outputHeight, Bitmap.Config.ARGB_8888).also { output ->
            val canvas = Canvas(output)
            canvas.drawColor(0xFFF9F7FF.toInt())
            val metadataPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF1D1B20.toInt()
                textSize = 32f
            }
            metadataLines.forEachIndexed { index, line ->
                canvas.drawText(line, 24f, 42f + index * 32f, metadataPaint)
            }
            val frameTop = headerHeight.toFloat()
            canvas.drawBitmap(reference, 0f, frameTop, null)
            canvas.drawBitmap(compare, reference.width.toFloat(), frameTop, null)
            if (difference != null) {
                val diffTop = frameTop + reference.height + 24f
                canvas.drawText("差异（REF vs CMP）", 24f, diffTop - 8f, metadataPaint)
                canvas.drawBitmap(difference, 0f, diffTop, null)
            }
            roi?.let { region ->
                val source = Rect(
                    (region.left * reference.width).toInt().coerceIn(0, reference.width - 1),
                    (region.top * reference.height).toInt().coerceIn(0, reference.height - 1),
                    (region.right * reference.width).toInt().coerceIn(1, reference.width),
                    (region.bottom * reference.height).toInt().coerceIn(1, reference.height),
                )
                val detailTop = headerHeight + reference.height +
                    (difference?.let { diffHeight + 48 } ?: 24)
                val detailBottom = detailTop + roiHeight
                canvas.drawBitmap(reference, source, Rect(0, detailTop, reference.width, detailBottom), null)
                canvas.drawBitmap(compare, source, Rect(reference.width, detailTop, width, detailBottom), null)
                Paint().also { paint ->
                    paint.color = 0xFFFFC107.toInt()
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 6f
                    canvas.drawRect(
                        region.left * reference.width,
                        frameTop + region.top * reference.height,
                        region.right * reference.width,
                        frameTop + region.bottom * reference.height,
                        paint,
                    )
                }
            }
        }
    }.getOrNull()

    internal fun outputHeight(
        headerHeight: Int,
        frameHeight: Int,
        differenceHeight: Int?,
        roiHeight: Int?,
    ): Int = headerHeight + frameHeight +
        (differenceHeight?.let { it + 24 } ?: 0) +
        (roiHeight?.let { it + 24 } ?: 0)
    fun save(context: Context, bitmap: Bitmap, positionMs: Long, displayName: String? = null): Boolean {
        // 文件名带参考视频名与时间戳，便于归档管理；非法字符替换、超长截断
        val base = displayName
            ?.replace(Regex("""[\\/:*?"<>|\s]+"""), "_")
            ?.take(40)
            ?.ifBlank { "video_observation" }
            ?: "video_observation"
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "${base}_${positionMs.coerceAtLeast(0L)}ms_$stamp.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/VideoCompare")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        return try {
            val saved = context.contentResolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: false
            if (!saved) context.contentResolver.delete(uri, null, null)
            saved
        } catch (_: IOException) {
            context.contentResolver.delete(uri, null, null)
            false
        }
    }
}
