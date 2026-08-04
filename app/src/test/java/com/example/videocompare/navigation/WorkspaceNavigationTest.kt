package com.example.videocompare.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkspaceNavigationTest {
    @Test
    fun backFromWorkspaceReturnsToHome() {
        assertEquals(WorkspaceDestination.HOME, WorkspaceNavigation.onSystemBack(isWorkspaceOpen = true))
    }

    @Test
    fun backFromHomeDefersToTheSystem() {
        assertEquals(WorkspaceDestination.SYSTEM, WorkspaceNavigation.onSystemBack(isWorkspaceOpen = false))
    }
}
