package com.guanlan.compare.feature.home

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
import com.guanlan.compare.feature.compare.UndoPlaceholderSlot
import com.guanlan.compare.feature.compare.WorkspaceLayout
import com.guanlan.compare.ui.theme.TopLevelSnackbarHost
import com.guanlan.compare.ui.theme.ThemeMode
import com.guanlan.compare.session.ComparisonSession
import com.guanlan.compare.media.VideoThumbnailReader
import com.guanlan.compare.session.SessionPresentation
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onSelectVideos: () -> Unit,
    sessions: List<ComparisonSession>,
    onRestoreRecentSession: (ComparisonSession) -> Unit,
    /**
     * 行菜单点「删除」：**只请求**，宿主先让该行进入 3.5 秒行内撤销占位，到点才真正落地。
     * 本页不再有确认弹窗——撤销入口就是那一行原位收成的矮条。
     */
    onRequestSessionDelete: (ComparisonSession) -> Unit,
    /** 该行已进入撤销占位、尚未落地（宿主暂存态的原样）；窗口内行**留在原位**且不可点 */
    pendingSessionDeleteIds: Set<String>,
    /** 行内矮条「撤销」：恢复到原样，不触发删除落地 */
    onUndoSessionDelete: (ComparisonSession) -> Unit,
    onRenameSession: (ComparisonSession, String) -> Unit,
    /** 视频表面手势开关（设置页「手势」分组）；不可给默认值：漏传必须编译失败 */
    statusMessage: String?,
    onDismissStatus: () -> Unit,
    /** 设置整屏页由 MainActivity 顶层覆盖层渲染；本页只把入口接到同一个开关。 */
    onOpenSettings: () -> Unit,
) {
    val layout = WorkspaceLayout.forWidth(LocalConfiguration.current.screenWidthDp)
    val snackbarHostState = remember { SnackbarHostState() }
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
            ProjectBrandTopBar(onSettings = onOpenSettings)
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
                            // 占位期行数、行序、行高都不变：列表数据从未改动（落地要等窗口走满），
                            // 变的只是这一行的渲染形态——原行淡出、矮条叠在同一槽位里。
                            pendingDelete = session.id in pendingSessionDeleteIds,
                            onOpen = { onRestoreRecentSession(session) },
                            onRequestDelete = { onRequestSessionDelete(session) },
                            onUndoDelete = { onUndoSessionDelete(session) },
                            onRename = { name -> onRenameSession(session, name) },
                        )
                    }
                }
            }
        }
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
            Text("新建对比", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text("导入 2~4 路视频并确认角色", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.76f))
        }
    }
}

@Composable
private fun SessionsHeading() {
    Text(
        "最近项目",
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.fillMaxWidth().padding(top = 32.dp, bottom = 12.dp),
    )
}

@Composable
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
private fun ProjectRow(
    session: ComparisonSession,
    /** 已进入撤销占位：本行收成矮条，且整行不可点（打开 / 长按菜单 / 改名一并关掉） */
    pendingDelete: Boolean,
    onOpen: () -> Unit,
    onRequestDelete: () -> Unit,
    onUndoDelete: () -> Unit,
    onRename: (String) -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var renameVisible by remember { mutableStateOf(false) }
    var name by remember(session.id, session.name) { mutableStateOf(session.name) }
    // 行内撤销占位槽位：高度恒 48dp，删除时原行只原地平移+淡出、矮条叠进同一槽位，上下行逐像素不动。
    // 删除**不再有确认弹窗**（`deleteVisible` 已删）：点「删除」只请求，撤销入口就是这一行原位收成的矮条。
    UndoPlaceholderSlot(
        deleted = pendingDelete,
        placeholderText = "已删除会话",
        onUndo = onUndoDelete,
    ) { interactable ->
        Column(
            Modifier.fillMaxWidth().combinedClickable(
                enabled = interactable,
                onClick = onOpen,
                onLongClick = { menuExpanded = true },
            ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ProjectThumbnail(session)
                Column(Modifier.weight(1f)) {
                    Text(
                        session.name,
                        // 行内强调位用 titleSmall（14sp/Medium），不给正文打 Bold
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        // 「路数」= **活跃路数**（总槽数减已删除槽）：删除不压缩 videoUris，
                        // 直接显示 videoUris.size 会让删掉一路后项目页路数不变（用户报障）。
                        // 隐藏是临时态、不入档，故不计入。
                        "${session.activeVideoCount} 路 · ${session.markers.size} 个标记 · ${SessionPresentation.lastOpenedAt(session.updatedAtMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(Icons.Default.PlayArrow, "打开会话", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
        }
    }
    if (menuExpanded) {
        ModalBottomSheet(onDismissRequest = { menuExpanded = false }) {
            Text("会话操作", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(24.dp, 8.dp))
            TextButton(onClick = { menuExpanded = false; renameVisible = true }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { Text("重命名", modifier = Modifier.fillMaxWidth()) }
            TextButton(onClick = { menuExpanded = false; onRequestDelete() }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { Text("删除", modifier = Modifier.fillMaxWidth()) }
            Spacer(Modifier.height(24.dp))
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
