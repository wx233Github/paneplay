package com.guanlan.compare.ui.videoinfo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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

    VideoInfoSheetContent(video, state, onDismiss)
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
internal fun VideoInfoSheetContent(video: LibraryVideo, state: VideoInfoState, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        InfoBody(
            header = video.displayName,
            fileRows = listOf(
                "文件名" to video.displayName,
                "位置" to (video.filePath ?: video.folderPath.ifEmpty { LibraryFolderPath.ROOT_NAME }),
                "大小" to DisplayFormat.size(video.sizeBytes),
                "时长" to DisplayFormat.duration(video.durationMs),
                "格式" to containerLabel(VideoContainerMime.fromFileName(video.displayName)),
            ),
            info = (state as? VideoInfoState.Loaded)?.info,
            averageBitrate = averageBitrateText(video),
            message = when (state) {
                VideoInfoState.Loading -> "读取中" to "…"
                VideoInfoState.Failed -> "读不到轨道信息" to "文件可能已删除或容器不受支持"
                is VideoInfoState.Loaded -> null
            },
        )
    }
}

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
    ModalBottomSheet(onDismissRequest = onDismiss) {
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
        )
    }
}

/** 面板正文：标题 + 文件段 + 轨道段（两侧共用，保证顺序与措辞只有一份）。 */
@Composable
private fun InfoBody(
    header: String,
    fileRows: List<Pair<String, String?>>,
    info: VideoTrackInfo?,
    averageBitrate: String?,
    message: Pair<String, String>?,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            header,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        InfoSection("文件") { InfoGrid(fileRows) }

        InfoSection("视频轨道") {
            when {
                message != null -> InfoRow(message.first, message.second)
                info == null -> InfoRow("读不到轨道信息", "文件可能已删除或容器不受支持")
                else -> InfoGrid(
                    listOf(
                        "编解码器" to videoCodecLabel(info.videoMime),
                        "分辨率" to info.width?.takeIf { it > 0 }?.let { w ->
                            info.height?.takeIf { it > 0 }?.let { h -> "$w × $h" }
                        },
                        "帧率" to info.frameRate?.takeIf { it > 0f }?.let { "%.3f fps".format(it) },
                        "比特率" to bitrateText(info.bitrateBps),
                        // 轨道里没写码率时给平均值，标签上写明 —— 把估算值当实测值是会误导人的
                        "平均码率" to if (info.bitrateBps == null) averageBitrate else null,
                        "码流串" to info.codecsString,
                    ),
                )
            }
        }

        // 音频轨单独一段（参考实现图六也是独立一段）。拿不到就整段不画 —— 不画空壳。
        // 「采样格式」（图六的 fltp）**不做**：那是 FFmpeg 的概念，MediaFormat 里没有对应键，
        // 编不出来就不编（本仓的不猜纪律）。
        if (info?.audioMime != null) {
            InfoSection("音频轨道") {
                InfoGrid(
                    listOf(
                        "编解码器" to videoCodecLabel(info.audioMime),
                        "采样率" to info.audioSampleRate?.takeIf { it > 0 }?.let { "$it Hz" },
                        "声道" to channelLabel(info.audioChannelCount),
                        "比特率" to bitrateText(info.audioBitrateBps),
                    ),
                )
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
@Composable
private fun InfoGrid(cells: List<Pair<String, String?>>) {
    cells.filter { !it.second.isNullOrBlank() }.chunked(2).forEach { pair ->
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            pair.forEach { (label, value) ->
                Column(Modifier.weight(1f)) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(value!!, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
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

/** 一行「标签 —— 值」。值为 null 时**整行不画**（不画「未知」占位：那会让面板看起来像没读到）。 */
@Composable
private fun InfoRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 4.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
    }
}
