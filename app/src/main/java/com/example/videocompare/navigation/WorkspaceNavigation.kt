package com.example.videocompare.navigation

enum class WorkspaceDestination {
    HOME,
    SYSTEM,
}

object WorkspaceNavigation {
    fun onSystemBack(isWorkspaceOpen: Boolean): WorkspaceDestination =
        if (isWorkspaceOpen) WorkspaceDestination.HOME else WorkspaceDestination.SYSTEM
}
