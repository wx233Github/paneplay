package com.guanlan.compare.feature.compare

import org.junit.Assert.assertEquals
import org.junit.Test

class InspectionModeTest {
    @Test
    fun twoVideoComparisonOffersAllInspectionModes() {
        // 原第 4 项「擦除（WIPE）」已移除，替换为「差异图（DIFF）」；老存档的 WIPE 字符串
        // 由 MainActivity 恢复会话时的 runCatching 回落 SPLIT（见 InspectionMode 的注释）。
        assertEquals(
            listOf(InspectionMode.SPLIT, InspectionMode.BLINK, InspectionMode.OVERLAY, InspectionMode.DIFF, InspectionMode.HEATMAP),
            InspectionMode.entries,
        )
    }
}
