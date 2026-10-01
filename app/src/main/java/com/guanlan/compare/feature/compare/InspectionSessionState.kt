package com.guanlan.compare.feature.compare

/**
 * 检查页的运行时状态。
 *
 * 对齐没有档位（2026-10-01 起恒为「朝高分辨率自动对齐」，见 `FrameAlignment.align`），
 * 因此这里不再有 `alignmentMode` 字段——会话存档里的同名槽位是另一回事（codec 位置槽，见
 * `ComparisonSessionCodec`）。
 *
 * 原 `roi: NormalizedRoi?` 字段已删（2026-10-01）：ROI 框选入口移除后它恒为 null，没有任何读侧。
 * 存档里的 `roi` 位置槽是**另一回事**，仍在 `ComparisonSession`/`ComparisonSessionCodec` 里保留
 * （codec 按索引读写，删槽会让其后字段整体左移）——只是读出来不再进运行时状态。
 */
data class InspectionSessionState(
    val referenceSource: String,
    val analysisTargetSource: String?,
    val mode: InspectionMode = InspectionMode.SPLIT,
    val advancedMetricsExpanded: Boolean = false,
    val blinkIntervalMs: Long = 500L,
) {
    fun sourcesForAnalysis(): List<String> = listOfNotNull(referenceSource, analysisTargetSource)

    fun selectTarget(sourceId: String, availableSources: List<String>): InspectionSessionState {
        val canSelect = sourceId != referenceSource && sourceId in availableSources
        return if (canSelect) copy(analysisTargetSource = sourceId) else this
    }

    fun clearInspection(): InspectionSessionState = copy(
        mode = InspectionMode.SPLIT,
        advancedMetricsExpanded = false,
    )
}
