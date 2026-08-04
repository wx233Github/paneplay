package com.example.videocompare.feature.compare

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkspaceLayoutTest {
    @Test
    fun compactWidthUsesBottomControls() {
        assertEquals(WorkspaceLayout.BOTTOM_CONTROLS, WorkspaceLayout.forWidth(599))
    }

    @Test
    fun expandedWidthUsesSideControls() {
        assertEquals(WorkspaceLayout.SIDE_CONTROLS, WorkspaceLayout.forWidth(600))
    }
}
