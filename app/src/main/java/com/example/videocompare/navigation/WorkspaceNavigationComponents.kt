package com.example.videocompare.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    sessionName: String = "",
    sessionMeta: String = "",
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
        if (hasWorkspace && sessionName.isNotBlank()) {
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("最近打开", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(sessionName, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(sessionMeta, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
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
