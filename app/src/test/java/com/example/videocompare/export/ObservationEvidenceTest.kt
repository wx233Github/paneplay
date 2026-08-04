package com.example.videocompare.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ObservationEvidenceTest {
    @Test
    fun missingMetricsAreLabeledUncomputed() {
        val metadata = ObservationEvidenceMetadata.summary(
            positionMs = 1_250L,
            referenceLabel = "REF",
            compareLabel = "CMP",
            mode = "分屏",
            roiLabel = null,
            metrics = null,
        )

        assertTrue(metadata.contains("PSNR/SSIM：未计算"))
    }

    @Test
    fun decoderLabelIsIncludedWhenProvided() {
        val metadata = ObservationEvidenceMetadata.summary(
            positionMs = 1_250L,
            referenceLabel = "REF",
            compareLabel = "CMP",
            mode = "分屏",
            roiLabel = null,
            metrics = null,
            decoderLabel = "硬解优先",
        )

        assertTrue(metadata.contains("解码：硬解优先"))
    }

    @Test
    fun decoderLabelIsOmittedByDefault() {
        val metadata = ObservationEvidenceMetadata.summary(
            positionMs = 1_250L,
            referenceLabel = "REF",
            compareLabel = "CMP",
            mode = "分屏",
            roiLabel = null,
            metrics = null,
        )

        assertEquals(false, metadata.contains("解码："))
    }

    @Test
    fun staleMetricsAreRejectedWhenIdentityChanges() {
        val result = ObservationMetricSnapshot(
            positionMs = 1_000L,
            referenceSource = "video-0",
            compareSource = "video-1",
            roi = "0.1,0.1,0.5,0.5",
            psnrDb = 42.0,
            ssim = 0.99,
        )

        assertEquals(null, result.forObservation(1_100L, "video-0", "video-1", "0.1,0.1,0.5,0.5"))
        assertEquals(null, result.forObservation(1_000L, "video-0", "video-2", "0.1,0.1,0.5,0.5"))
        assertEquals(null, result.forObservation(1_000L, "video-0", "video-1", null))
        assertEquals(result, result.forObservation(1_000L, "video-0", "video-1", "0.1,0.1,0.5,0.5"))
    }
}
