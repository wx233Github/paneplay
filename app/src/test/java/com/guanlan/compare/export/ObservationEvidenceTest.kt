package com.guanlan.compare.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ObservationEvidenceTest {
    /** 反态：两帧同尺寸 → 头部如实写「同为 W×H 未缩放」，且指标确实已移出证据。 */
    @Test
    fun sameSizeFramesAreStatedAsUnscaledInsteadOfPublishingMetrics() {
        val metadata = ObservationEvidenceMetadata.summary(
            positionMs = 1_250L,
            referenceLabel = "REF",
            compareLabel = "CMP",
            mode = "分屏",
            resampleNote = null,
            frameWidth = 3_840,
            frameHeight = 2_160,
        )

        assertTrue(metadata.contains("两帧同为 3840×2160，未缩放"))
        // 指标不得再出现在证据里：连「未计算」占位都不许有
        assertFalse(metadata.contains("PSNR"))
        assertFalse(metadata.contains("SSIM"))
    }

    /** 正态度：重采样过 → 头部照抄 resampleNote（含方向、尺寸与滤波器名）。 */
    @Test
    fun resampledFramesCarryTheirResampleNote() {
        val note = "目标帧 1920×1080 → 3840×2160（双线性升采样）"
        val metadata = ObservationEvidenceMetadata.summary(
            positionMs = 1_250L,
            referenceLabel = "REF",
            compareLabel = "CMP",
            mode = "分屏",
            resampleNote = note,
            frameWidth = 3_840,
            frameHeight = 2_160,
        )

        assertTrue(metadata.contains(note))
        assertFalse(metadata.contains("两帧同为"))
    }

    @Test
    fun decoderLabelIsIncludedWhenProvided() {
        val metadata = ObservationEvidenceMetadata.summary(
            positionMs = 1_250L,
            referenceLabel = "REF",
            compareLabel = "CMP",
            mode = "分屏",
            resampleNote = null,
            frameWidth = 1_920,
            frameHeight = 1_080,
            decoderLabel = "硬解",
        )

        assertTrue(metadata.contains("解码：硬解"))
    }

    @Test
    fun decoderLabelIsOmittedByDefault() {
        val metadata = ObservationEvidenceMetadata.summary(
            positionMs = 1_250L,
            referenceLabel = "REF",
            compareLabel = "CMP",
            mode = "分屏",
            resampleNote = null,
            frameWidth = 1_920,
            frameHeight = 1_080,
        )

        assertEquals(false, metadata.contains("解码："))
    }

    /** 反态：证据头部不得再出现 ROI 行（框选入口已移除，ROI 与证据已解耦）。 */
    @Test
    fun evidenceHeaderCarriesNoRoiLine() {
        val metadata = ObservationEvidenceMetadata.summary(
            positionMs = 1_250L,
            referenceLabel = "REF",
            compareLabel = "CMP",
            mode = "分屏",
            resampleNote = null,
            frameWidth = 1_920,
            frameHeight = 1_080,
        )

        assertFalse(metadata.contains("ROI"))
    }
}
