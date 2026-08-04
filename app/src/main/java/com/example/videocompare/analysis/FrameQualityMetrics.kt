package com.example.videocompare.analysis

object FrameQualityMetrics {
    fun ssim(referencePixels: IntArray, targetPixels: IntArray): Double {
        require(referencePixels.size == targetPixels.size) { "Strict analysis requires equal pixel counts." }
        val referenceLuma = DoubleArray(referencePixels.size) { index -> luma(referencePixels[index]) }
        val targetLuma = DoubleArray(targetPixels.size) { index -> luma(targetPixels[index]) }
        return SsimAnalyzer.calculate(referenceLuma, targetLuma)
    }

    private fun luma(pixel: Int): Double {
        val red = (pixel shr 16) and 0xFF
        val green = (pixel shr 8) and 0xFF
        val blue = pixel and 0xFF
        return red * 0.299 + green * 0.587 + blue * 0.114
    }
}
