package com.example.videocompare.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class FrameInspectionComposerTest {
    @Test
    fun overlayAtZeroUsesReferencePixels() {
        assertEquals(0xFF112233.toInt(), FrameInspectionComposer.overlay(0xFF112233.toInt(), 0xFFABCDEF.toInt(), 0f))
    }

    @Test
    fun overlayAtOneUsesTargetPixels() {
        assertEquals(0xFFABCDEF.toInt(), FrameInspectionComposer.overlay(0xFF112233.toInt(), 0xFFABCDEF.toInt(), 1f))
    }

    @Test
    fun wipeUsesTargetBeforeDividerAndReferenceAfterDivider() {
        assertEquals(true, FrameInspectionComposer.useTargetForX(49, 50, 100))
        assertEquals(false, FrameInspectionComposer.useTargetForX(50, 50, 100))
    }
}
