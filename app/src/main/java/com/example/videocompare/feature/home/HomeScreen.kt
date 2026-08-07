package com.example.videocompare.feature.home

import android.content.res.Configuration
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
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
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Compare,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            "VideoCompare",
                            modifier = Modifier.padding(start = 8.dp),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        )
                    }
                },
                actions = { IconButton(onClick = { showThemeSheet = true }) { Icon(Icons.Default.Settings, "设置") } },
            )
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
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 38.dp),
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
        ModalBottomSheet(onDismissRequest = { showThemeSheet = false }) {
            Text("设置", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(24.dp, 8.dp))
            Text("解码方式", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(24.dp, 20.dp, 24.dp, 4.dp))
            Text("切换后下次打开视频时生效；软解更省硬件，但高码率/4K 可能卡顿",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            com.example.videocompare.playback.DecoderMode.entries.forEach { mode ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        onDecoderModeChange(mode)
                        showThemeSheet = false
                    }.padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                        Text(mode.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (mode == decoderMode) Text("已选", color = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("主题模式", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(24.dp, 12.dp, 24.dp, 4.dp))
            ThemeMode.entries.forEach { mode ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        onThemeModeChange(mode)
                        showThemeSheet = false
                    }.padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(mode.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    if (mode == themeMode) Text("已选", color = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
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
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onSelectVideos)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text("新建对比", fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Text("导入 2~4 路视频并确认角色", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, "新建对比", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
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
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.History, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text("继续观察", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(session.name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${session.videoUris.size} 路 · ${SessionPresentation.lastOpenedAt(session.updatedAtMs)} · ${session.markers.size} 个标记",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, "继续观察", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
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
        Text(" 最近会话", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        TextButton(onClick = { onSortChange(if (sort == SessionSort.RECENT) SessionSort.NAME else SessionSort.RECENT) }) {
            Text(
                if (sort == SessionSort.RECENT) "最近更新 ▾" else "名称 ▾",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${session.videoUris.size} 路",
                        style = MaterialTheme.typography.bodySmall,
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
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, "打开会话", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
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
    Box(
        Modifier.size(92.dp, 58.dp).clip(MaterialTheme.shapes.medium).background(Brush.linearGradient(colors)),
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
