package com.guanlan.compare.export

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 复合 PNG 的几何单测（原寄居在 `DifferenceFrameCaptureTest`；单张差异图导出删除后迁到本文件）。
 */
class ObservationPngComposerTest {
    /** 正态度：带差异图 → 头部 + 双帧 + 差异图 + 24px 间距。 */
    @Test
    fun outputHeightIncludesDifferenceSectionWhenPresent() {
        assertEquals(
            100 + 720 + (360 + 24),
            ObservationPngComposer.outputHeight(100, 720, 360),
        )
    }

    /** 反态：不带差异图 → 只算头部 + 双帧，不得多出间距。 */
    @Test
    fun outputHeightOmitsDifferenceSectionWhenAbsent() {
        assertEquals(100 + 720, ObservationPngComposer.outputHeight(100, 720, null))
    }
}
