package com.guanlan.compare.feature.compare

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    /** clearInspection 收起检查态：清掉折叠态与检查方式（`roi` 字段已随 ROI 链路删除）。 */
    @Test
    fun clearingInspectionResetsModeAndAdvancedMetricsExpansion() {
        val state = InspectionSessionState(
            referenceSource = "video-0",
            analysisTargetSource = "video-1",
            advancedMetricsExpanded = true,
        )

        val cleared = state.clearInspection()

        assertFalse(cleared.advancedMetricsExpanded)
        assertEquals(InspectionMode.SPLIT, cleared.mode)
    }
}
