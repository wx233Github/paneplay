package com.example.videocompare.feature.compare

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkspaceLayoutTest {
    @Test
    fun compactWidthUsesMobileLayout() {
        assertEquals(WorkspaceLayout.MOBILE, WorkspaceLayout.forWidth(599))
    }

    @Test
    fun expandedWidthUsesDesktopLayout() {
        assertEquals(WorkspaceLayout.DESKTOP, WorkspaceLayout.forWidth(600))
    }
}
