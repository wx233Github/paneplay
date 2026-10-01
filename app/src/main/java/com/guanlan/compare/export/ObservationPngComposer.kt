package com.guanlan.compare.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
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

    /**
     * 复合证据 PNG：头部文案 + REF/CMP 双帧 + 可选差异图。
     *
     * 原 `roi: RectF?` 参数、ROI 局部放大区（`roiHeight`）与帧上 ROI 描边已删（2026-10-01）：
     * ROI 框选入口随检查页收窄移除，这里永远收到空框；留着等于每次导出都多一条不可达分支，
     * 还会让「导出高度」这个几何契约多一个恒零变量（原 `outputHeight` 的 ROI 参数同因删除）。
     */
    fun compose(
        reference: Bitmap,
        compare: Bitmap,
        metadata: String,
        difference: Bitmap? = null,
    ): Bitmap? = runCatching {
        require(reference.width == compare.width && reference.height == compare.height)
        val width = reference.width + compare.width
        val metadataLines = metadata.lines()
        val headerHeight = max(180, metadataLines.size * 32 + 24)
        val outputHeight = outputHeight(headerHeight, reference.height, difference?.height)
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
        }
    }.getOrNull()

    /** 合成图总高 = 头部 + 双帧 + （可选差异图及其 24px 间距）。 */
    internal fun outputHeight(
        headerHeight: Int,
        frameHeight: Int,
        differenceHeight: Int?,
    ): Int = headerHeight + frameHeight +
        (differenceHeight?.let { it + 24 } ?: 0)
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
