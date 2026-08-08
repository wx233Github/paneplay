package com.example.videocompare.feature.home

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.videocompare.navigation.AppDestination
import com.example.videocompare.navigation.WorkspaceNavigationBar
import com.example.videocompare.navigation.WorkspaceNavigationRail
import com.example.videocompare.feature.compare.WorkspaceLayout
import com.example.videocompare.ui.theme.ThemeMode
import com.example.videocompare.session.ComparisonSession
import com.example.videocompare.media.VideoThumbnailReader
import com.example.videocompare.session.SessionPresentation
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onSelectVideos: () -> Unit,
    sessions: List<ComparisonSession>,
    crashReportAvailable: Boolean,
    onExportCrashReport: () -> Unit,
    onRestoreRecentSession: (ComparisonSession) -> Unit,
    onDeleteSession: (ComparisonSession) -> Unit,
    onRenameSession: (ComparisonSession, String) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    decoderMode: com.example.videocompare.playback.DecoderMode,
    onDecoderModeChange: (com.example.videocompare.playback.DecoderMode) -> Unit,
    statusMessage: String?,
    onDismissStatus: () -> Unit,
    showWorkspaceNavigation: Boolean = false,
    hasWorkspace: Boolean = false,
    onNavigate: (AppDestination) -> Unit = {},
) {
    val layout = WorkspaceLayout.forWidth(LocalConfiguration.current.screenWidthDp)
    val snackbarHostState = remember { SnackbarHostState() }
    var showThemeSheet by remember { mutableStateOf(false) }
    var sessionSort by remember { mutableStateOf(SessionSort.RECENT) }
    val sortedSessions = remember(sessions, sessionSort) {
        when (sessionSort) {
            SessionSort.RECENT -> sessions.sortedByDescending { it.updatedAtMs }
            SessionSort.NAME -> sessions.sortedBy { it.name.lowercase() }
        }
    }
    val pagePadding = if (layout == WorkspaceLayout.MOBILE) {
        PaddingValues(horizontal = 12.dp, vertical = 18.dp)
    } else {
        PaddingValues(horizontal = 32.dp, vertical = 26.dp)
    }
    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            onDismissStatus()
        }
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(snackbarHostState) { snackbarData ->
                androidx.compose.material3.Snackbar(
                    snackbarData = snackbarData,
                    shape = MaterialTheme.shapes.extraLarge,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    actionColor = MaterialTheme.colorScheme.primary,
                )
            }
        },
        bottomBar = {
            if (showWorkspaceNavigation && layout == WorkspaceLayout.MOBILE) {
                WorkspaceNavigationBar(
                    current = AppDestination.PROJECTS,
                    hasWorkspace = hasWorkspace,
                    onNavigate = onNavigate,
                )
            }
        },
        topBar = {
            ProjectBrandTopBar(onSettings = { showThemeSheet = true })
        },
    ) { insets ->
        Row(Modifier.fillMaxSize().padding(insets)) {
            if (showWorkspaceNavigation && layout == WorkspaceLayout.DESKTOP) {
                WorkspaceNavigationRail(
                    current = AppDestination.PROJECTS,
                    hasWorkspace = hasWorkspace,
                    onNavigate = onNavigate,
                    sessionName = sessions.firstOrNull()?.name.orEmpty(),
                    sessionMeta = sessions.firstOrNull()?.let {
                        "${it.videoUris.size} 路 · 本地文件"
                    }.orEmpty(),
                )
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentPadding = pagePadding,
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
            item { ProjectPageHeader() }
            item {
                if (layout == WorkspaceLayout.MOBILE) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        NewProjectEntry(onSelectVideos = onSelectVideos)
                        sortedSessions.firstOrNull()?.let { session ->
                            ContinueProjectEntry(session, onOpen = { onRestoreRecentSession(session) })
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NewProjectEntry(Modifier.weight(1f), onSelectVideos)
                        sortedSessions.firstOrNull()?.let { session ->
                            ContinueProjectEntry(session, Modifier.weight(1f), onOpen = { onRestoreRecentSession(session) })
                        }
                    }
                }
            }
            if (crashReportAvailable) {
                item {
                    TextButton(onClick = onExportCrashReport, modifier = Modifier.padding(top = 8.dp)) {
                        Text("导出上次崩溃报告")
                    }
                }
            }
            item { SessionsHeading(sessionSort, onSortChange = { sessionSort = it }) }
            if (sortedSessions.isEmpty()) {
                item { EmptyProjects() }
            } else {
                items(sortedSessions, key = { it.id }) { session ->
                    ProjectRow(
                        session,
                        onOpen = { onRestoreRecentSession(session) },
                        onDelete = { onDeleteSession(session) },
                        onRename = { name -> onRenameSession(session, name) },
                    )
                }
            }
        }
    }
    }
    if (showThemeSheet) {
        Dialog(
            onDismissRequest = { showThemeSheet = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 650.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 18.dp,
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(17.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("设置", fontSize = 20.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Text(
                                "影响整个 VideoCompare 工作区的显示和播放偏好。",
                                modifier = Modifier.padding(top = 6.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                            )
                        }
                        CompactSettingsIcon("关闭设置") { showThemeSheet = false }
                    }
                    SettingsSectionTitle("播放")
                    SettingsChoiceRow("解码方式") {
                        com.example.videocompare.playback.DecoderMode.entries.forEach { mode ->
                            CompactSettingsChoice(mode.label, mode == decoderMode) { onDecoderModeChange(mode) }
                        }
                    }
                    SettingsChoiceRow("主题") {
                        ThemeMode.entries.forEach { mode ->
                            CompactSettingsChoice(mode.label, mode == themeMode) { onThemeModeChange(mode) }
                        }
                    }
                    Text(
                        "切换后下次打开视频时生效；软解更省硬件，但高码率/4K 可能卡顿。",
                        modifier = Modifier.padding(top = 2.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                    )
                    SettingsSectionTitle("诊断")
                    SettingsActionRow("本地崩溃报告") {
                        CompactSettingsButton("导出", enabled = crashReportAvailable, onClick = onExportCrashReport)
                    }
                    SettingsActionRow("应用版本") {
                        Text("0.1.0 · arm64", fontSize = 10.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.End) {
                        CompactSettingsButton("完成", primary = true) { showThemeSheet = false }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectBrandTopBar(onSettings: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().statusBarsPadding(),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 0.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Compare, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(17.dp))
            }
            Text("VideoCompare", Modifier.padding(start = 9.dp), fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(9.dp)).clickable(onClick = onSettings),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Settings, "设置", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun SettingsSectionTitle(title: String) {
    Text(
        title,
        modifier = Modifier.padding(top = 17.dp, bottom = 6.dp),
        color = MaterialTheme.colorScheme.primary,
        fontSize = 12.sp,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
    )
}

@Composable
private fun SettingsChoiceRow(label: String, content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 36.dp).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) { content() }
    }
}

@Composable
private fun SettingsActionRow(label: String, content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 36.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        content()
    }
}

@Composable
private fun CompactSettingsChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(36.dp).clickable(onClick = onClick).padding(vertical = 3.dp).clip(RoundedCornerShape(999.dp)).background(
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        ).border(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp)).padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 10.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CompactSettingsButton(label: String, primary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.height(36.dp).clickable(enabled = enabled, onClick = onClick).padding(vertical = 2.dp).clip(RoundedCornerShape(9.dp)).background(
            when {
                primary -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.surface
            },
        ).border(1.dp, if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(9.dp)).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = when {
            primary -> MaterialTheme.colorScheme.onPrimary
            enabled -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        })
    }
}

@Composable
private fun CompactSettingsIcon(contentDescription: String, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text("×", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ProjectPageHeader() {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp)) {
        Text("项目库", fontSize = 24.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        Text(
            "继续最近的观察，或创建新的多路视频对比项目。",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun NewProjectEntry(
    modifier: Modifier = Modifier,
    onSelectVideos: () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 74.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primary)
            .clickable(onClick = onSelectVideos)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(38.dp).border(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.36f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text("新建对比", fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
            Text("导入 2~4 路视频并确认角色", fontSize = 10.sp, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.76f))
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, "新建对比", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun ContinueProjectEntry(
    session: ComparisonSession,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 74.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.PlayArrow, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text("继续观察", fontSize = 10.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(session.name, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${session.videoUris.size} 路 · ${SessionPresentation.lastOpenedAt(session.updatedAtMs)} · ${session.markers.size} 个标记",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, "继续观察", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
    }
}

enum class SessionSort {
    RECENT,
    NAME,
}

@Composable
private fun SessionsHeading(sort: SessionSort, onSortChange: (SessionSort) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 32.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.History, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Text("最近会话", fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, modifier = Modifier.weight(1f))
        Box(
            Modifier.height(36.dp).clickable { onSortChange(if (sort == SessionSort.RECENT) SessionSort.NAME else SessionSort.RECENT) },
            contentAlignment = Alignment.Center,
        ) {
            Text(if (sort == SessionSort.RECENT) "最近更新 ▾" else "名称 ▾", fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
private fun ProjectRow(
    session: ComparisonSession,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onRename: (String) -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var renameVisible by remember { mutableStateOf(false) }
    var deleteVisible by remember { mutableStateOf(false) }
    var name by remember(session.id, session.name) { mutableStateOf(session.name) }
    Column(Modifier.fillMaxWidth().combinedClickable(onClick = onOpen, onLongClick = { menuExpanded = true })) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ProjectThumbnail(session)
            Column(Modifier.weight(1f)) {
                Text(
                    session.name,
                    fontSize = 13.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${session.videoUris.size} 路",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(
                        Icons.Default.History,
                        contentDescription = "上次打开",
                        modifier = Modifier.size(18.dp).padding(start = 6.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        SessionPresentation.lastOpenedAt(session.updatedAtMs),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, "打开会话", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
        if (menuExpanded) {
            ModalBottomSheet(onDismissRequest = { menuExpanded = false }) {
                Text("会话操作", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(24.dp, 8.dp))
                TextButton(onClick = { menuExpanded = false; renameVisible = true }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { Text("重命名", modifier = Modifier.fillMaxWidth()) }
                TextButton(onClick = { menuExpanded = false; deleteVisible = true }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { Text("删除", modifier = Modifier.fillMaxWidth()) }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    if (renameVisible) {
        AlertDialog(
            onDismissRequest = { renameVisible = false },
            title = { Text("重命名会话") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { onRename(name); renameVisible = false }) { Text("保存") } },
            dismissButton = { TextButton(onClick = { renameVisible = false }) { Text("取消") } },
        )
    }
    if (deleteVisible) {
        AlertDialog(
            onDismissRequest = { deleteVisible = false },
            title = { Text("删除会话？") },
            text = { Text("此操作会删除该会话的本地配置，原始视频不会被删除。") },
            confirmButton = { TextButton(onClick = { onDelete(); deleteVisible = false }) { Text("删除") } },
            dismissButton = { TextButton(onClick = { deleteVisible = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun ProjectThumbnail(session: ComparisonSession) {
    val context = LocalContext.current
    val thumbnail by produceState<android.graphics.Bitmap?>(initialValue = null, session.id) {
        value = session.videoUris.firstOrNull()?.let { uri ->
            withContext(Dispatchers.IO) { VideoThumbnailReader.read(context, Uri.parse(uri)) }
        }
    }
    val colors = if (session.videoUris.size > 2) {
        listOf(Color(0xFFC6874D), Color(0xFF4B2819), Color(0xFFE8C58B))
    } else {
        listOf(Color(0xFF6F968C), Color(0xFF1A2A2B), Color(0xFFA9AA7C))
    }
    val thumbnailSize = if (LocalConfiguration.current.screenWidthDp >= 600) 86.dp to 52.dp else 68.dp to 46.dp
    Box(
        Modifier.size(thumbnailSize.first, thumbnailSize.second).clip(MaterialTheme.shapes.medium).background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center,
    ) {
        if (thumbnail != null) {
            Image(
                bitmap = thumbnail!!.asImageBitmap(),
                contentDescription = "会话视频缩略图",
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        } else {
            Icon(Icons.Default.History, null, tint = Color.White, modifier = Modifier.size(30.dp))
        }
    }
}

@Composable
private fun EmptyProjects() {
    Row(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(Icons.Default.FolderOpen, null, tint = MaterialTheme.colorScheme.primary)
        Column {
            Text("还没有对比项目", style = MaterialTheme.typography.titleMedium)
            Text("选择视频后会在这里显示项目", style = MaterialTheme.typography.bodyMedium)
        }
    }
}
