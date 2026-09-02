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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import com.example.videocompare.feature.compare.WorkspaceLayout
import com.example.videocompare.ui.theme.AppPalette
import com.example.videocompare.ui.theme.PaletteSwatchGrid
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
    palette: AppPalette,
    onPaletteChange: (AppPalette) -> Unit,
    decoderMode: com.example.videocompare.playback.DecoderMode,
    onDecoderModeChange: (com.example.videocompare.playback.DecoderMode) -> Unit,
    statusMessage: String?,
    onDismissStatus: () -> Unit,
) {
    val layout = WorkspaceLayout.forWidth(LocalConfiguration.current.screenWidthDp)
    val snackbarHostState = remember { SnackbarHostState() }
    var showThemeSheet by remember { mutableStateOf(false) }
    var licenseVisible by remember { mutableStateOf(false) }
    val sortedSessions = remember(sessions) {
        sessions.sortedByDescending { it.updatedAtMs }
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
        bottomBar = {},
        topBar = {
            ProjectBrandTopBar(onSettings = { showThemeSheet = true })
        },
    ) { insets ->
        Row(Modifier.fillMaxSize().padding(insets)) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentPadding = pagePadding,
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
            item { ProjectPageHeader() }
            item { NewProjectEntry(onSelectVideos = onSelectVideos) }
            item { SessionsHeading() }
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
    if (licenseVisible) {
        AlertDialog(
            onDismissRequest = { licenseVisible = false },
            title = { Text("开源许可") },
            text = { Text("本应用基于以下开源库：\n\n· AndroidX Media3 (ExoPlayer)\n· Jetpack Compose\n· Material 3\n\nMedia3 采用 Apache License 2.0。") },
            confirmButton = { TextButton(onClick = { licenseVisible = false }) { Text("关闭") } },
        )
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
                    Text("设置", fontSize = 20.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    SettingsSectionTitle("播放")
                    Text("解码方式", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        com.example.videocompare.playback.DecoderMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = mode == decoderMode,
                                onClick = { onDecoderModeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = com.example.videocompare.playback.DecoderMode.entries.size),
                            ) { Text(mode.label) }
                        }
                    }
                    Text(
                        decoderMode.description,
                        modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                    )
                    SettingsSectionTitle("外观")
                    Text("明暗模式", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = mode == themeMode,
                                onClick = { onThemeModeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = ThemeMode.entries.size),
                            ) { Text(mode.label) }
                        }
                    }
                    Text("配色方案", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
                    PaletteSwatchGrid(palette) { onPaletteChange(it) }
                    SettingsSectionTitle("诊断")
                    SettingsActionRow(if (crashReportAvailable) "崩溃报告 · 最近 1 条" else "崩溃报告") {
                        CompactSettingsButton("导出", enabled = crashReportAvailable, onClick = onExportCrashReport)
                    }
                    SettingsSectionTitle("关于")
                    SettingsActionRow("版本") {
                        Text("0.1.0 · arm64", fontSize = 10.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                    }
                    SettingsActionRow("开源许可") {
                        CompactSettingsButton("查看") { licenseVisible = true }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.End) {
                        CompactSettingsButton("完成", primary = true) { showThemeSheet = false }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProjectBrandTopBar(onSettings: () -> Unit) {
    TopAppBar(
        title = { Text("项目库") },
        navigationIcon = {
            Box(
                Modifier.padding(start = 8.dp).size(30.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Compare, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(17.dp))
            }
        },
        actions = {
            IconButton(onClick = onSettings) {
                Icon(Icons.Default.Settings, "设置", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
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
private fun CompactSettingsButton(label: String, primary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    if (primary) {
        Button(onClick = onClick, enabled = enabled) { Text(label) }
    } else {
        OutlinedButton(onClick = onClick, enabled = enabled) { Text(label) }
    }
}

@Composable
private fun ProjectPageHeader() {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp)) {
        Text(
            "创建或继续本地多路视频观察会话。",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            .heightIn(min = 68.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onSelectVideos)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("新建对比", fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text("导入 2~4 路视频并确认角色", fontSize = 11.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.76f))
        }
    }
}

@Composable
private fun SessionsHeading() {
    Text(
        "最近项目",
        fontSize = 16.sp,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
        modifier = Modifier.fillMaxWidth().padding(top = 32.dp, bottom = 12.dp),
    )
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
                Text(
                    "${session.videoUris.size} 路 · ${session.markers.size} 个标记 · ${SessionPresentation.lastOpenedAt(session.updatedAtMs)}",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.Default.PlayArrow, "打开会话", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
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
            Text("还没有会话", style = MaterialTheme.typography.titleMedium)
            Text("新建对比后，最近的项目会显示在这里。", style = MaterialTheme.typography.bodyMedium)
        }
    }
}
