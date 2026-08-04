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

        val c1 = 6.5025
        val c2 = 58.5225
        return ((2 * referenceMean * targetMean + c1) * (2 * covariance + c2)) /
            ((referenceMean * referenceMean + targetMean * targetMean + c1) * (referenceVariance + targetVariance + c2))
    }
}
