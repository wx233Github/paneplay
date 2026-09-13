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
import com.example.videocompare.ui.theme.SettingsDialogContent
import com.example.videocompare.ui.theme.TopLevelSnackbarHost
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
    onExportRuntimeLog: () -> Unit,
    exportFeedback: String?,
    onDismissExportFeedback: () -> Unit,
    onRestoreRecentSession: (ComparisonSession) -> Unit,
    onDeleteSession: (ComparisonSession) -> Unit,
    onRenameSession: (ComparisonSession, String) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    palette: AppPalette,
    onPaletteChange: (AppPalette) -> Unit,
    screenOrientation: Int,
    onScreenOrientationChange: (Int) -> Unit,
    /** 视频表面手势开关（设置页「手势」分组）；不可给默认值：漏传必须编译失败 */
    gestureSettings: com.example.videocompare.playback.GestureSettings,
    onGestureSettingsChange: (com.example.videocompare.playback.GestureSettings) -> Unit,
    decoderMode: com.example.videocompare.playback.DecoderMode,
    onDecoderModeChange: (com.example.videocompare.playback.DecoderMode) -> Unit,
    resumeLastState: Boolean = false,
    onResumeLastStateChange: (Boolean) -> Unit = {},
    predictiveBackEnabled: Boolean = false,
    onPredictiveBackEnabledChange: (Boolean) -> Unit = {},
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
    Box(Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {},
        topBar = {
            ProjectBrandTopBar(onSettings = { showThemeSheet = true })
        },
    ) { insets ->
        // 横屏内容限宽居中，消除右侧大片空缺；定宽 min(屏宽-32, 640)，
        // 竖屏不足 640 自然回退原宽；weight(fill=false) 对 LazyColumn 的约束传递不可靠
        Row(Modifier.fillMaxSize().padding(insets), horizontalArrangement = Arrangement.Center) {
            LazyColumn(
                modifier = Modifier.fillMaxHeight()
                    .width((LocalConfiguration.current.screenWidthDp - 32).dp.coerceAtMost(640.dp)),
                contentPadding = pagePadding,
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
            item { ProjectPageHeader() }
            item {
                // 基准宽屏 project-actions 两列；窄屏单列
                // 桌面分支去掉右列空占位（用户拍板右侧空缺不合理），统一满宽
                NewProjectEntry(onSelectVideos = onSelectVideos)
            }
            item { SessionsHeading() }
            if (sortedSessions.isEmpty()) {
                item { EmptyProjects() }
            } else {
                items(sortedSessions, key = { it.id }) { session ->
                    Box(Modifier.animateItem()) {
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
    }
    if (licenseVisible) {
        AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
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
            SettingsDialogContent(
                decoderMode = decoderMode,
                onDecoderModeChange = onDecoderModeChange,
                resumeLastState = resumeLastState,
                onResumeLastStateChange = onResumeLastStateChange,
                predictiveBackEnabled = predictiveBackEnabled,
                onPredictiveBackEnabledChange = onPredictiveBackEnabledChange,
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange,
                palette = palette,
                onPaletteChange = onPaletteChange,
                screenOrientation = screenOrientation,
                onScreenOrientationChange = onScreenOrientationChange,
                gestureSettings = gestureSettings,
                onGestureSettingsChange = onGestureSettingsChange,
                crashReportAvailable = crashReportAvailable,
                onExportCrashReport = onExportCrashReport,
                onExportRuntimeLog = onExportRuntimeLog,
                exportFeedback = exportFeedback,
                onDismissExportFeedback = onDismissExportFeedback,
                onOpenLicenses = { licenseVisible = true },
                onDismiss = { showThemeSheet = false },
            )
        }
    }
    // UI-21：窗口级顶层通知，浮在弹窗之上（基准 z-index 40）
    TopLevelSnackbarHost(snackbarHostState)
}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProjectBrandTopBar(onSettings: () -> Unit) {
    TopAppBar(
        title = { Text("项目库") },
        actions = {
            IconButton(onClick = onSettings) {
                Icon(Icons.Default.Settings, "设置", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

@Composable
private fun ProjectPageHeader() {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp)) {
        Text(
            "创建或继续本地多路视频观察会话。",
            style = MaterialTheme.typography.bodyMedium,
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
            Text("新建对比", style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text("导入 2~4 路视频并确认角色", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.76f))
        }
    }
}

@Composable
private fun SessionsHeading() {
    Text(
        "最近项目",
        style = MaterialTheme.typography.titleMedium,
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
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${session.videoUris.size} 路 · ${session.markers.size} 个标记 · ${SessionPresentation.lastOpenedAt(session.updatedAtMs)}",
                    style = MaterialTheme.typography.labelSmall,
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
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            onDismissRequest = { renameVisible = false },
            title = { Text("重命名会话") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { onRename(name); renameVisible = false }) { Text("保存") } },
            dismissButton = { TextButton(onClick = { renameVisible = false }) { Text("取消") } },
        )
    }
    if (deleteVisible) {
        AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            onDismissRequest = { deleteVisible = false },
            title = { Text("删除会话？") },
            text = { Text("此操作会删除该会话的本地配置，原始视频不会被删除。") },
            confirmButton = { TextButton(onClick = { onDelete(); deleteVisible = false }) { Text("删除") } },
            dismissButton = { TextButton(onClick = { deleteVisible = false }) { Text("取消") } },
        )
    }
}

/** 进程级缩略图缓存：返回首页不重读 MediaStore（键 = 首个视频 URI，换源自动换键） */
/**
 * 首页缩略图缓存。提成具名 object 是为了让诊断心跳能读到它的占用
 * （原来是个文件私有 val，内存归因读数看不到它，只能靠猜）。
 */
internal object ThumbnailCache : android.util.LruCache<String, android.graphics.Bitmap>(64) {
    fun byteCount(): Long {
        var total = 0L
        for (key in snapshot().keys) total += get(key)?.allocationByteCount?.toLong() ?: 0L
        return total
    }
}

private val thumbnailCache = ThumbnailCache

@Composable
private fun ProjectThumbnail(session: ComparisonSession) {
    val context = LocalContext.current
    val cacheKey = session.videoUris.firstOrNull().orEmpty()
    val thumbnail by produceState<android.graphics.Bitmap?>(initialValue = thumbnailCache.get(cacheKey), session.id) {
        if (value == null && cacheKey.isNotEmpty()) {
            value = withContext(Dispatchers.IO) { VideoThumbnailReader.read(context, Uri.parse(cacheKey)) }
                ?.also { thumbnailCache.put(cacheKey, it) }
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
        // `thumbnail` 是 produceState 的值：同一帧内它可能从 null 变成非空，
        // 用 `!!` 会在重组竞态下崩在组合里（这里是首页列表，路径很短）。
        val thumbnailBitmap = thumbnail
        if (thumbnailBitmap != null) {
            Image(
                bitmap = thumbnailBitmap.asImageBitmap(),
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
