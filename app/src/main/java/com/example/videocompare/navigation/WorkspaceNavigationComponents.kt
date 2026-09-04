package com.example.videocompare.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** HTML v4.2 的手机底栏：视觉高度紧凑，触控区域仍保持可用尺寸。 */
@Composable
fun WorkspaceNavigationBar(
    current: AppDestination,
    hasWorkspace: Boolean,
    onNavigate: (AppDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .padding(bottom = 8.dp)
            .navigationBarsPadding(),
        shape = RoundedCornerShape(15.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 3.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            WorkspaceNavigationItem(
                modifier = Modifier.weight(1f),
                selected = current == AppDestination.PROJECTS,
                enabled = true,
                label = "项目",
                icon = Icons.Default.FolderOpen,
                onClick = { onNavigate(AppDestination.PROJECTS) },
            )
            WorkspaceNavigationItem(
                modifier = Modifier.weight(1f),
                selected = current == AppDestination.COMPARE,
                enabled = hasWorkspace,
                label = "对比",
                icon = Icons.Default.Compare,
                onClick = { onNavigate(AppDestination.COMPARE) },
            )
            WorkspaceNavigationItem(
                modifier = Modifier.weight(1f),
                selected = current == AppDestination.INSPECT,
                enabled = hasWorkspace,
                label = "检查",
                icon = Icons.Default.Visibility,
                onClick = { onNavigate(AppDestination.INSPECT) },
            )
        }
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
    Surface(
        modifier = modifier.width(224.dp).fillMaxHeight(),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxHeight().padding(horizontal = 13.dp, vertical = 22.dp),
        ) {
            Text(
                "工作区",
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.2.sp,
            )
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
            Spacer(Modifier.weight(1f))
            if (hasWorkspace && sessionName.isNotBlank()) {
                androidx.compose.material3.HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 17.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Text(
                    "当前项目",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 0.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.2.sp,
                )
                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("最近打开", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        Text(
                            sessionName,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            sessionMeta,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceNavigationItem(
    modifier: Modifier,
    selected: Boolean,
    enabled: Boolean,
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .then(
                if (selected) Modifier else Modifier,
            )
            .backgroundIf(selected, MaterialTheme.colorScheme.primaryContainer),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp), tint = contentColor)
        Text(label, color = contentColor, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun WorkspaceNavigationRailItem(
    selected: Boolean,
    enabled: Boolean,
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .backgroundIf(selected, MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(17.dp), tint = contentColor)
        Text(label, color = contentColor, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
    }
}

private fun Modifier.backgroundIf(condition: Boolean, color: androidx.compose.ui.graphics.Color): Modifier =
    if (condition) background(color) else this
