package com.example.videocompare.feature.compare

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkspaceLayoutTest {
    @Test
    fun compactWidthUsesMobileLayout() {
        assertEquals(WorkspaceLayout.MOBILE, WorkspaceLayout.forWidth(599))
    }

    @Test
    fun resolvesShortLandscapeByHeight() {
        assertEquals(WorkspaceLayout.SHORT_LANDSCAPE, WorkspaceLayout.resolve(800, 600))
        assertEquals(WorkspaceLayout.DESKTOP, WorkspaceLayout.resolve(1024, 601))
        assertEquals(WorkspaceLayout.MOBILE, WorkspaceLayout.resolve(390, 844))
    }
}
