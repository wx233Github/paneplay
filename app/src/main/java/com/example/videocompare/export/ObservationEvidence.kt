package com.example.videocompare.export

data class ObservationMetricSnapshot(
    val positionMs: Long,
    val referenceSource: String,
    val compareSource: String,
    val roi: String?,
    val psnrDb: Double,
    val ssim: Double,
    val alignmentMode: String = "STRICT",
) {
    fun forObservation(
        positionMs: Long,
        referenceSource: String,
        compareSource: String,
        roi: String?,
        alignmentMode: String = "STRICT",
    ): ObservationMetricSnapshot? = takeIf {
        it.positionMs == positionMs &&
            it.referenceSource == referenceSource &&
            it.compareSource == compareSource &&
            it.roi == roi &&
            it.alignmentMode == alignmentMode
    }
}

object ObservationEvidenceMetadata {
    fun summary(
        positionMs: Long,
        referenceLabel: String,
        compareLabel: String,
        mode: String,
        roiLabel: String?,
        metrics: ObservationMetricSnapshot?,
        performanceLabel: String? = null,
        decoderLabel: String? = null,
    ): String = buildString {
        append("REF：$referenceLabel\n")
        append("CMP：$compareLabel\n")
        append("时间：${positionMs}ms\n")
        append("检查：$mode\n")
        decoderLabel?.let { append("解码：$it\n") }
        roiLabel?.let { append("ROI：$it\n") }
        performanceLabel?.let { append("性能：$it\n") }
        if (metrics == null) {
            append("PSNR/SSIM：未计算")
        } else {
            val psnr = if (metrics.psnrDb.isInfinite()) "∞" else "%.2f dB".format(metrics.psnrDb)
            append("PSNR：$psnr\nSSIM：%.4f".format(metrics.ssim))
        }
    }
}
