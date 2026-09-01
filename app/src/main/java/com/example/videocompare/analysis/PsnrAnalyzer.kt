package com.example.videocompare.analysis

import kotlin.math.log10

object PsnrAnalyzer {
    fun calculate(referencePixels: IntArray, targetPixels: IntArray): Double {
        require(referencePixels.size == targetPixels.size) { "Strict analysis requires equal pixel counts." }

        // 整数精确累加平方误差，避免每像素 Double 运算；与旧 RGB 三通道定义一致，数值不变。
        var squaredError = 0L
        referencePixels.indices.forEach { index ->
            val reference = referencePixels[index]
            val target = targetPixels[index]
            val dr = (reference shr 16 and 0xFF) - (target shr 16 and 0xFF)
            val dg = (reference shr 8 and 0xFF) - (target shr 8 and 0xFF)
            val db = (reference and 0xFF) - (target and 0xFF)
            squaredError += dr.toLong() * dr + dg.toLong() * dg + db.toLong() * db
        }
        val meanSquaredError = squaredError / (referencePixels.size * 3.0)
        return if (meanSquaredError == 0.0) Double.POSITIVE_INFINITY else 10.0 * log10(255.0 * 255.0 / meanSquaredError)
    }
}
