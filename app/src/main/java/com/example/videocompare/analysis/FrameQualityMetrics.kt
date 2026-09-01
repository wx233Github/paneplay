package com.example.videocompare.analysis

object FrameQualityMetrics {
    fun ssim(referencePixels: IntArray, targetPixels: IntArray): Double =
        SsimAnalyzer.calculateInt(referencePixels, targetPixels)
}
