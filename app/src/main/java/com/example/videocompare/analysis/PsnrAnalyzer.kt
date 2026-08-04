package com.example.videocompare.analysis

import kotlin.math.log10

object PsnrAnalyzer {
    fun calculate(referencePixels: IntArray, targetPixels: IntArray): Double {
        require(referencePixels.size == targetPixels.size) { "Strict analysis requires equal pixel counts." }

        var squaredError = 0.0
        referencePixels.indices.forEach { index ->
            val reference = referencePixels[index]
            val target = targetPixels[index]
            squaredError += channelError(reference shr 16, target shr 16)
            squaredError += channelError(reference shr 8, target shr 8)
            squaredError += channelError(reference, target)
        }
        val meanSquaredError = squaredError / (referencePixels.size * 3.0)
        return if (meanSquaredError == 0.0) Double.POSITIVE_INFINITY else 10.0 * log10(255.0 * 255.0 / meanSquaredError)
    }

    private fun channelError(first: Int, second: Int): Double {
        val difference = (first and 0xFF) - (second and 0xFF)
        return (difference * difference).toDouble()
    }
}
