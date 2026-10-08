package com.guanlan.compare.ui.videoinfo

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.guanlan.compare.media.VideoContainerMime
import com.guanlan.compare.media.VideoMetadata
import com.guanlan.compare.media.VideoTrackInfo
import com.guanlan.compare.media.VideoTrackInfoReader
import com.guanlan.compare.media.containerLabel
import com.guanlan.compare.media.library.LibraryFolderPath
import com.guanlan.compare.media.library.LibraryVideo
import com.guanlan.compare.media.videoCodecLabel
import com.guanlan.compare.ui.format.DisplayFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 面板的三种态。**必须有失败态**：读不出来时画空白会让用户以为「这个文件没问题」。 */
internal sealed interface VideoInfoState {
    data object Loading : VideoInfoState
    data object Failed : VideoInfoState
    data class Loaded(val info: VideoTrackInfo) : VideoInfoState
}

/**
 * 视频信息面板（参考实现长按视频后那张详情卡）——**列表侧**入口。
 *
 * ## 入口与范围
 * 从**选择态顶栏**的「视频信息」进入，且只在**恰好选中 1 个**时可用（多选时「这条视频的信息」
 * 指代不明）。参考实现是长按直接弹，而我们的长按已经定义成「进选择态」（R11）—— 用顶栏那枚键
 * 把它接在选择态之后，两个交互就不打架了。
 *
 * ## 数据来源
 * 轨道读数走 `media3-inspector` 的 `MediaExtractorCompat`（同步 getTrackFormat），
 * 文件名/位置/大小/时长来自列表项本身。**读不到就是读不到**，不猜：轨道里没写码率时
 * 只有「平均码率」= 文件大小 / 时长，标签上写明是平均值。
 *
 * 播放页那侧见 [PlayerVideoInfoSheetContent]（数据来自 live 播放器，不是文件读取）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoInfoSheet(video: LibraryVideo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val state by produceState<VideoInfoState>(VideoInfoState.Loading, video.uri) {
        value = withContext(Dispatchers.IO) {
            VideoTrackInfoReader.read(context, video.uri, video.filePath)
                ?.let { VideoInfoState.Loaded(it) }
                ?: VideoInfoState.Failed
        }
    }

    var detail by remember { mutableStateOf(false) }
    if (detail) {
        VideoInfoDetailPage(
            header = video.displayName,
            fileRows = libraryVideoFileRows(video),
            info = (state as? VideoInfoState.Loaded)?.info,
            averageBitrate = averageBitrateText(video),
            message = videoInfoMessage(state),
            // 用户要求：返回**连关两层** —— 直接关掉整个视频信息面板，而不是退回面板那一层
            onClose = {
                detail = false
                onDismiss()
            },
        )
    } else {
        VideoInfoSheetContent(video, state, onDismiss, onOpenDetail = { detail = true })
    }
}

/** 列表侧的文件段字段（面板与独立页共用一份，免得加字段时漏一处）。 */
internal fun libraryVideoFileRows(video: LibraryVideo): List<Pair<String, String?>> = listOf(
    "文件名" to video.displayName,
    "位置" to (video.filePath ?: video.folderPath.ifEmpty { LibraryFolderPath.ROOT_NAME }),
    "大小" to DisplayFormat.size(video.sizeBytes),
    "时长" to DisplayFormat.duration(video.durationMs),
    "格式" to containerLabel(VideoContainerMime.fromFileName(video.displayName)),
)

/** 列表侧的读取态文案。 */
internal fun videoInfoMessage(state: VideoInfoState): Pair<String, String>? = when (state) {
    VideoInfoState.Loading -> "读取中" to "…"
    VideoInfoState.Failed -> "读不到轨道信息" to "文件可能已删除或容器不受支持"
    is VideoInfoState.Loaded -> null
}

/**
 * 纯展示层：状态由调用方给。
 *
 * 拆出来的理由：读取跑在 `Dispatchers.IO`（真后台线程），而 Compose 测试的 `waitUntil` 走**墙钟** ——
 * 全量跑时机器负载高，等终态会偶发超时（实测踩到）。「失败态不许空白」这条判据**不该依赖后台线程的时序**，
 * 所以门改成直接喂 [VideoInfoState.Failed]。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoInfoSheetContent(
    video: LibraryVideo,
    state: VideoInfoState,
    onDismiss: () -> Unit,
    onOpenDetail: (() -> Unit)? = null,
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // **整页**（用户多次要求：不要底部弹层；参考实现的「视频信息/快捷设置」也是整页路由）。
        // 用全屏 Dialog 承载：只有这样才盖得住首页的顶栏与底栏，且返回由窗口 + BackHandler 接管。
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                TopAppBar(
                    // 顶栏写**页面名**、正文留文件名：两处都写文件名会在 200% 字阶下重复两大行
                    title = { Text("视频信息") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "返回",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                )
                Box(Modifier.fillMaxSize()) {
        InfoBody(
            header = video.displayName,
            fileRows = libraryVideoFileRows(video),
            info = (state as? VideoInfoState.Loaded)?.info,
            averageBitrate = averageBitrateText(video),
            message = videoInfoMessage(state),
            onOpenDetail = onOpenDetail,
        )
    
            }
        }
    }
}}

/**
 * 视频信息面板——**播放页那侧**（参考实现把它放在「更多」菜单里，我们也一样）。
 *
 * 与列表侧**共用同一套渲染**（[InfoBody]），差别只在数据来源：这里读的是 live 播放器
 * （`Player.currentTracks` 经 `videoTrackInfoFromPlayerTracks`），不是重新打开文件读一遍 ——
 * 正在播的那条流的真实轨道（含自适应切换后的当前档）才是用户想问的。
 *
 * [info] 为 null 时由调用方兜底（开播时读到的 `metadata`）；两者都拿不到才画失败态文案。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerVideoInfoSheetContent(
    videoTitle: String,
    metadata: VideoMetadata?,
    info: VideoTrackInfo?,
    onDismiss: () -> Unit,
) {
    var detail by remember { mutableStateOf(false) }
    if (detail) {
        VideoInfoDetailPage(
            header = videoTitle,
            fileRows = listOf(
                "文件名" to videoTitle,
                "格式" to containerLabel(VideoContainerMime.fromFileName(videoTitle)),
            ),
            info = info,
            averageBitrate = null,
            message = if (info == null) {
                "读不到轨道信息" to "播放器还没有给出轨道信息"
            } else {
                null
            },
            // 播放页那侧同样连关两层
            onClose = {
                detail = false
                onDismiss()
            },
        )
        return
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // **整页**（用户多次要求：不要底部弹层；参考实现的「视频信息/快捷设置」也是整页路由）。
        // 用全屏 Dialog 承载：只有这样才盖得住首页的顶栏与底栏，且返回由窗口 + BackHandler 接管。
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text("视频信息") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "返回",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                )
                Box(Modifier.fillMaxSize()) {
        InfoBody(
            header = videoTitle,
            fileRows = listOf(
                "文件名" to videoTitle,
                "格式" to containerLabel(VideoContainerMime.fromFileName(videoTitle)),
            ),
            info = info,
            averageBitrate = null,
            message = if (info == null) {
                // 播放页读不到的常见原因是「播放器还没给出轨道」，与「文件没了」不是一回事，
                // 文案必须分开 —— 否则用户会以为文件被删了。
                "读不到轨道信息" to "播放器还没有给出轨道信息"
            } else {
                null
            },
            onOpenDetail = { detail = true },
        )
    
            }
        }
    }
}}

/** 面板正文：标题 + 文件段 + 轨道段（两侧共用，保证顺序与措辞只有一份）。 */
@Composable
private fun InfoBody(
    header: String,
    fileRows: List<Pair<String, String?>>,
    info: VideoTrackInfo?,
    averageBitrate: String?,
    message: Pair<String, String>?,
    /** 右上角「更多信息」的入口；为 null 时不画那枚图标（纯展示层不自己决定去哪）。 */
    onOpenDetail: (() -> Unit)? = null,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                header,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onOpenDetail != null) {
                IconButton(onClick = onOpenDetail) {
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = "更多信息",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        videoInfoSections(fileRows, info, averageBitrate, message).forEach { (title, rows) ->
            InfoSection(title) { InfoGrid(rows) }
        }
    }
}

/**
 * 面板与独立页共用的内容：段落标题 → 字段列表。
 *
 * 抽出来的理由：独立页的「复制」要把**同一份**内容序列化成文本，
 * 字段若在渲染与复制两处各写一遍，加一个字段就会漏掉一处。
 */
internal fun videoInfoSections(
    fileRows: List<Pair<String, String?>>,
    info: VideoTrackInfo?,
    averageBitrate: String?,
    message: Pair<String, String>?,
): List<Pair<String, List<Pair<String, String?>>>> = buildList {
    add("文件" to fileRows)
    add(
        "视频轨道" to when {
            message != null -> listOf(message.first to message.second)
            info == null -> listOf("读不到轨道信息" to "文件可能已删除或容器不受支持")
            else -> listOf(
                "编解码器" to videoCodecLabel(info.videoMime),
                "分辨率" to info.width?.takeIf { it > 0 }?.let { w ->
                    info.height?.takeIf { it > 0 }?.let { h -> "$w × $h" }
                },
                "帧率" to info.frameRate?.takeIf { it > 0f }?.let { "%.3f fps".format(it) },
                "比特率" to bitrateText(info.bitrateBps),
                // 轨道里没写码率时给平均值，标签上写明 —— 把估算值当实测值是会误导人的
                "平均码率" to if (info.bitrateBps == null) averageBitrate else null,
                "码流串" to info.codecsString,
            )
        },
    )
    // 音频轨单独一段（参考实现图六也是独立一段）。拿不到就整段不画 —— 不画空壳。
    // 「采样格式」（图六的 fltp）**不做**：那是 FFmpeg 的概念，MediaFormat 里没有对应键，
    // 编不出来就不编（本仓的不猜纪律）。
    if (info?.audioMime != null) {
        add(
            "音频轨道" to listOf(
                "编解码器" to videoCodecLabel(info.audioMime),
                "采样率" to info.audioSampleRate?.takeIf { it > 0 }?.let { "$it Hz" },
                "声道" to channelLabel(info.audioChannelCount),
                "比特率" to bitrateText(info.audioBitrateBps),
            ),
        )
    }
}

/** 复制键用的纯文本（与画面同一份字段）。 */
internal fun videoInfoPlainText(
    header: String,
    sections: List<Pair<String, List<Pair<String, String?>>>>,
): String = buildString {
    appendLine(header)
    sections.forEach { (title, rows) ->
        appendLine()
        appendLine("【$title】")
        rows.filter { !it.second.isNullOrBlank() }.forEach { (label, value) ->
            appendLine("$label：$value")
        }
    }
}

/**
 * 「更多信息」独立页（面板右上角那枚图标进来）。
 *
 * 为什么做成独立页而不是把面板拉长：面板是 `ModalBottomSheet`，长内容要滚很久才能看全；
 * 独立页有顶栏，能放**复制**键，也符合参考实现「信息聚合到一页」的做法。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoInfoDetailPage(
    header: String,
    fileRows: List<Pair<String, String?>>,
    info: VideoTrackInfo?,
    averageBitrate: String?,
    message: Pair<String, String>?,
    onClose: () -> Unit,
) {
    // 独立页是**整页 Surface**（不是弹窗/弹层），必须自己吃掉系统返回：
    // 不注册的话这一发会落到 Activity 的默认处理 → 直接回桌面（真机报障）。
    BackHandler(enabled = true) { onClose() }
    val clipboard = LocalClipboardManager.current
    val sections = videoInfoSections(fileRows, info, averageBitrate, message)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text("媒体信息", maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(videoInfoPlainText(header, sections)))
                        },
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "复制")
                    }
                },
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    header,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                sections.forEach { (title, rows) ->
                    InfoSection(title) { InfoGrid(rows) }
                }
            }
        }
    }
}

/** 轨道声明的码率。 */
internal fun bitrateText(bps: Long?): String? =
    bps?.takeIf { it > 0 }?.let { "%.1f Mbps".format(it / 1_000_000.0) }

/**
 * 平均码率 = 文件大小 / 时长。
 *
 * 只在轨道没写码率时作为替代显示，且**标签不同**（「平均码率」而不是「比特率」）：
 * 估算值与容器里声明的值是两回事，混用一个标签会让人以为读到了实测值。
 */
internal fun averageBitrateText(video: LibraryVideo): String? {
    if (video.sizeBytes <= 0L || video.durationMs <= 0L) return null
    val bps = video.sizeBytes * 8_000L / video.durationMs
    return "%.1f Mbps（按大小/时长估算）".format(bps / 1_000_000.0)
}


/**
 * 两列「标签在上、值在下」的格子（照参考实现图六）。
 *
 * 为什么不用「标签左、值右」的单行：值一长（容器名、码流串、绝对路径）就被压成一列窄条；
 * 两列并排能在同样的高度里装下双倍字段，标签与值分层后扫读也更快。
 * 值为 null / 空白的格子**整格不画**（不画「未知」占位 —— 那会让面板看起来像读到了）。
 */
/** 值长过这个字数就独占整行。 */
private const val WideCellValueLength = 12

private fun isWideCell(cell: Pair<String, String?>): Boolean =
    (cell.second?.length ?: 0) > WideCellValueLength

/**
 * 字段网格：**短的并排两列、长的独占整行**（参考实现的排法）。
 *
 * 为什么不能一律两列：像「位置」这种长值挤进半宽会被折成三四行，
 * 把整段的节奏拉散；而「时长」这种短值独占整行又浪费一半宽度。
 */
@Composable
private fun InfoGrid(cells: List<Pair<String, String?>>) {
    val visible = cells.filter { !it.second.isNullOrBlank() }
    var index = 0
    while (index < visible.size) {
        val first = visible[index]
        val second = visible.getOrNull(index + 1)
        val pairUp = second != null && !isWideCell(first) && !isWideCell(second)
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (pairUp) {
                InfoCell(first, Modifier.weight(1f))
                InfoCell(second!!, Modifier.weight(1f))
            } else {
                InfoCell(first, Modifier.fillMaxWidth())
            }
        }
        index += if (pairUp) 2 else 1
    }
}

@Composable
private fun InfoCell(cell: Pair<String, String?>, modifier: Modifier) {
    Column(modifier) {
        Text(
            cell.first,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(cell.second!!, style = MaterialTheme.typography.bodyMedium)
    }
}

/** 声道数的中文说法。1/2 有固定叫法，其余给「N 声道」。 */
internal fun channelLabel(count: Int?): String? = when {
    count == null || count <= 0 -> null
    count == 1 -> "单声道"
    count == 2 -> "立体声"
    else -> "$count 声道"
}

@Composable
private fun InfoSection(title: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(top = 12.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            content()
        }
    }
}
