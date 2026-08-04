package com.example.videocompare.analysis

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri

data class FrameQualityResult(
    val psnrDb: Double,
    val ssim: Double,
    val width: Int,
    val height: Int,
    val alignmentMode: AlignmentMode,
)

object FrameQualityAnalysis {
    fun analyze(
        context: Context,
        referenceUri: Uri,
        targetUri: Uri,
        positionMs: Long,
        alignmentMode: AlignmentMode,
        roi: NormalizedRoi? = null,
    ): FrameQualityResult? {
        val referenceFrame = extractFrame(context, referenceUri, positionMs) ?: return null
        val rawTargetFrame = extractFrame(context, targetUri, positionMs) ?: return null
        val targetFrame = when {
            referenceFrame.width == rawTargetFrame.width && referenceFrame.height == rawTargetFrame.height -> rawTargetFrame
            alignmentMode.allowsResize -> Bitmap.createScaledBitmap(rawTargetFrame, referenceFrame.width, referenceFrame.height, true)
            else -> return null
        }

        val region = roi?.toPixels(referenceFrame.width, referenceFrame.height)
        val width = region?.width ?: referenceFrame.width
        val height = region?.height ?: referenceFrame.height
        val left = region?.left ?: 0
        val top = region?.top ?: 0
        val referencePixels = IntArray(width * height)
        val targetPixels = IntArray(width * height)
        referenceFrame.getPixels(referencePixels, 0, width, left, top, width, height)
        targetFrame.getPixels(targetPixels, 0, width, left, top, width, height)
        return FrameQualityResult(
            psnrDb = PsnrAnalyzer.calculate(referencePixels, targetPixels),
            ssim = FrameQualityMetrics.ssim(referencePixels, targetPixels),
            width = width,
            height = height,
            alignmentMode = alignmentMode,
        )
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
