package com.example.videocompare.navigation

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun WorkspaceNavigationBar(
    current: AppDestination,
    hasWorkspace: Boolean,
    onNavigate: (AppDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationBar(modifier = modifier) {
        WorkspaceNavigationItem(
            selected = current == AppDestination.PROJECTS,
            enabled = true,
            label = "项目",
            icon = Icons.Default.FolderOpen,
            onClick = { onNavigate(AppDestination.PROJECTS) },
        )
        WorkspaceNavigationItem(
            selected = current == AppDestination.COMPARE,
            enabled = hasWorkspace,
            label = "对比",
            icon = Icons.Default.Compare,
            onClick = { onNavigate(AppDestination.COMPARE) },
        )
        WorkspaceNavigationItem(
            selected = current == AppDestination.INSPECT,
            enabled = hasWorkspace,
            label = "检查",
            icon = Icons.Default.Visibility,
            onClick = { onNavigate(AppDestination.INSPECT) },
        )
    }
}

@Composable
fun WorkspaceNavigationRail(
    current: AppDestination,
    hasWorkspace: Boolean,
    onNavigate: (AppDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationRail(modifier = modifier) {
        WorkspaceNavigationRailItem(
            selected = current == AppDestination.PROJECTS,
            enabled = true,
            label = "项目",
            icon = Icons.Default.FolderOpen,
            onClick = { onNavigate(AppDestination.PROJECTS) },
        )
        WorkspaceNavigationRailItem(
            selected = current == AppDestination.COMPARE,
            enabled = hasWorkspace,
            label = "对比",
            icon = Icons.Default.Compare,
            onClick = { onNavigate(AppDestination.COMPARE) },
        )
        WorkspaceNavigationRailItem(
            selected = current == AppDestination.INSPECT,
            enabled = hasWorkspace,
            label = "检查",
            icon = Icons.Default.Visibility,
            onClick = { onNavigate(AppDestination.INSPECT) },
        )
    }
}

@Composable
private fun RowScope.WorkspaceNavigationItem(
    selected: Boolean,
    enabled: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        icon = { Icon(icon, contentDescription = label) },
        label = { Text(label) },
    )
}

@Composable
private fun WorkspaceNavigationRailItem(
    selected: Boolean,
    enabled: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    NavigationRailItem(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        icon = { Icon(icon, contentDescription = label) },
        label = { Text(label) },
    )
}
