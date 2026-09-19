package com.guanlan.compare.analysis

object FrameQualityMetrics {
    fun ssim(referencePixels: IntArray, targetPixels: IntArray): Double =
        SsimAnalyzer.calculateInt(referencePixels, targetPixels)
}
