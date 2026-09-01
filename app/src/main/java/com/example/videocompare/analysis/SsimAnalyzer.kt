package com.example.videocompare.analysis

object SsimAnalyzer {
    fun calculate(reference: DoubleArray, target: DoubleArray): Double {
        require(reference.size == target.size) { "Strict analysis requires equal sample counts." }
        if (reference.isEmpty()) return 1.0
        val referenceMean = reference.average()
        val targetMean = target.average()
        var referenceVariance = 0.0
        var targetVariance = 0.0
        var covariance = 0.0
        reference.indices.forEach { index ->
            val referenceDelta = reference[index] - referenceMean
            val targetDelta = target[index] - targetMean
            referenceVariance += referenceDelta * referenceDelta
            targetVariance += targetDelta * targetDelta
            covariance += referenceDelta * targetDelta
        }
        val divisor = reference.size.toDouble()
        referenceVariance /= divisor
        targetVariance /= divisor
        covariance /= divisor
        return evaluate(referenceMean, targetMean, referenceVariance, targetVariance, covariance)
    }

    /** 直接接收 ARGB 像素数组，就地算亮度，避免先构建两颗大 DoubleArray 的空闲内存开销。 */
    fun calculateInt(reference: IntArray, target: IntArray): Double {
        require(reference.size == target.size) { "Strict analysis requires equal pixel counts." }
        if (reference.isEmpty()) return 1.0
        val count = reference.size.toDouble()
        var referenceSum = 0.0
        var targetSum = 0.0
        for (index in reference.indices) {
            referenceSum += luma(reference[index])
            targetSum += luma(target[index])
        }
        val referenceMean = referenceSum / count
        val targetMean = targetSum / count
        var referenceVariance = 0.0
        var targetVariance = 0.0
        var covariance = 0.0
        for (index in reference.indices) {
            val referenceDelta = luma(reference[index]) - referenceMean
            val targetDelta = luma(target[index]) - targetMean
            referenceVariance += referenceDelta * referenceDelta
            targetVariance += targetDelta * targetDelta
            covariance += referenceDelta * targetDelta
        }
        referenceVariance /= count
        targetVariance /= count
        covariance /= count
        return evaluate(referenceMean, targetMean, referenceVariance, targetVariance, covariance)
    }

    private fun evaluate(
        referenceMean: Double,
        targetMean: Double,
        referenceVariance: Double,
        targetVariance: Double,
        covariance: Double,
    ): Double {
        val c1 = 6.5025
        val c2 = 58.5225
        return ((2 * referenceMean * targetMean + c1) * (2 * covariance + c2)) /
            ((referenceMean * referenceMean + targetMean * targetMean + c1) * (referenceVariance + targetVariance + c2))
    }

    private fun luma(pixel: Int): Double {
        val red = (pixel shr 16) and 0xFF
        val green = (pixel shr 8) and 0xFF
        val blue = pixel and 0xFF
        return red * 0.299 + green * 0.587 + blue * 0.114
    }
}
