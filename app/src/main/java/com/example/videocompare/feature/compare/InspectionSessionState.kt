package com.example.videocompare.feature.compare

import com.example.videocompare.analysis.AlignmentMode
import com.example.videocompare.analysis.NormalizedRoi

data class InspectionSessionState(
    val referenceSource: String,
    val analysisTargetSource: String?,
    val roi: NormalizedRoi? = null,
    val mode: InspectionMode = InspectionMode.SPLIT,
    val alignmentMode: AlignmentMode = AlignmentMode.STRICT,
    val advancedMetricsExpanded: Boolean = false,
    val blinkIntervalMs: Long = 500L,
) {
    fun sourcesForAnalysis(): List<String> = listOfNotNull(referenceSource, analysisTargetSource)

    fun selectTarget(sourceId: String, availableSources: List<String>): InspectionSessionState {
        val canSelect = sourceId != referenceSource && sourceId in availableSources
        return if (canSelect) copy(analysisTargetSource = sourceId) else this
    }

    fun clearInspection(): InspectionSessionState = copy(
        roi = null,
        mode = InspectionMode.SPLIT,
        alignmentMode = AlignmentMode.STRICT,
        advancedMetricsExpanded = false,
    )
}
