package com.guanlan.compare.feature.compare

import com.guanlan.compare.analysis.AlignmentMode
import com.guanlan.compare.analysis.NormalizedRoi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InspectionSessionStateTest {
    @Test
    fun analysisUsesReferenceAndOnlyTheSelectedCompareSource() {
        val state = InspectionSessionState(
            referenceSource = "video-0",
            analysisTargetSource = "video-2",
        )

        assertEquals(listOf("video-0", "video-2"), state.sourcesForAnalysis())
    }

    @Test
    fun selectingReferenceAsTargetIsRejected() {
        val state = InspectionSessionState("video-0", "video-1")

        val updated = state.selectTarget("video-0", listOf("video-0", "video-1", "video-2"))

        assertEquals("video-1", updated.analysisTargetSource)
    }

    @Test
    fun clearingInspectionRemovesRoiAndAdvancedMetricsExpansion() {
        val state = InspectionSessionState(
            referenceSource = "video-0",
            analysisTargetSource = "video-1",
            roi = NormalizedRoi(0.1f, 0.1f, 0.5f, 0.5f),
            advancedMetricsExpanded = true,
            alignmentMode = AlignmentMode.AUTOMATIC,
        )

        val cleared = state.clearInspection()

        assertFalse(cleared.advancedMetricsExpanded)
        assertTrue(cleared.roi == null)
        assertEquals(InspectionMode.SPLIT, cleared.mode)
        assertEquals(AlignmentMode.STRICT, cleared.alignmentMode)
    }
}
