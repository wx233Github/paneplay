package com.guanlan.compare.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class AlignmentModeTest {
    @Test
    fun strictModeRejectsDifferentDimensions() {
        assertEquals(false, AlignmentMode.STRICT.allowsResize)
    }

    @Test
    fun automaticModeResizesTheTargetToReferenceDimensions() {
        assertEquals(true, AlignmentMode.AUTOMATIC.allowsResize)
    }
}
