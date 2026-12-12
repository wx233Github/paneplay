package com.paneplay.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import com.paneplay.media.library.DurationBackfill
import com.paneplay.media.library.LibraryFolderPath
import com.paneplay.media.library.LibraryVideo
import com.paneplay.media.library.ResolutionBackfill
import com.paneplay.ui.format.DisplayFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 列表行的副标题 = 按**用户开的显示项**拼出来的那串小字。
 *
 * 纯函数（可门）：不碰 Compose、不查库；帧率由调用方读好传进来（播放进度不在这里，见
 * [thumbnailProgressFraction] 与 `LibraryVideoThumbnail` 的进度条）。
 *
 * 拼接顺序固定（不随集合的迭代顺序变），否则同一设置在不同机型上会排出不同的副标题 ——
 * `Set` 的迭代顺序是插入序，而插入序取决于用户点开关的先后。
 *
 * 全为空（用户把副标题相关的项全关了）时返回 `null`，调用方据此**整行不画**，
 * 而不是画一行空的 `Text`（空 Text 会占一行高度，行高忽高忽低）。
 *
 * @param frameRate 帧率；`null` = 读不到，此时 [LibraryDisplayField.FRAME_RATE] 不出一项
 *   （与「播放进度」同一口径：拿不到的数据不出空位）。
 *
 * 「播放进度」不再进副标题（2026-11-02 用户拍板）：它改画在缩略图里的进度条上
 * （见 [thumbnailProgressFraction] 与 `LibraryVideoThumbnail`）。网格格本来不画副标题，
 * 写成文字时这一项在网格布局下等于失效。
 */
internal fun libraryRowSubtitle(
    video: LibraryVideo,
    fields: Set<LibraryDisplayField>,
    frameRate: Float? = null,
    resolution: Pair<Int, Int>? = null,
): String? =
    libraryRowSubtitleItems(video, fields, frameRate, resolution)
        .takeIf { it.isNotEmpty() }
        ?.joinToString(" ") { it.text }

/** 副标题里的一项：字段 + 文案。图标排版（方案 H）要用字段选图标，故不能只给字符串。 */
internal data class LibrarySubtitleItem(
    val field: LibraryDisplayField,
    val text: String
)

/**
 * 副标题的全部条目，**按枚举声明顺序**（大小 / 日期 / 帧率 / 分辨率 / 路径）。
 *
 * 三套排版（紧凑、分组、图标）都从这一份数据渲染，保证「同一组开关在三套里信息量一致」——
 * 各写一遍迟早漂移。分隔符由调用方决定（现在一律空格，用户 2026-12-13 去掉 `·`）。
 */
internal fun libraryRowSubtitleItems(
    video: LibraryVideo,
    fields: Set<LibraryDisplayField>,
    frameRate: Float? = null,
    resolution: Pair<Int, Int>? = null,
): List<LibrarySubtitleItem> = buildList {
    if (LibraryDisplayField.SIZE in fields) {
        DisplayFormat.size(video.sizeBytes)?.let { add(LibrarySubtitleItem(LibraryDisplayField.SIZE, it)) }
    }
    if (LibraryDisplayField.DATE in fields) {
        DisplayFormat.date(video.dateModifiedMs)?.let { add(LibrarySubtitleItem(LibraryDisplayField.DATE, it)) }
    }
    // 帧率紧跟日期：用户给的示例就是「292.3MB 2026/9/25 24fps」
    if (LibraryDisplayField.FRAME_RATE in fields) {
        frameRateText(frameRate)?.let { add(LibrarySubtitleItem(LibraryDisplayField.FRAME_RATE, it)) }
    }
    if (LibraryDisplayField.RESOLUTION in fields) {
        val w = resolution?.first ?: video.width
        val h = resolution?.second ?: video.height
        if (w > 0 && h > 0) add(LibrarySubtitleItem(LibraryDisplayField.RESOLUTION, "$w×$h"))
    }
    if (LibraryDisplayField.PATH in fields) {
        add(
            LibrarySubtitleItem(
                LibraryDisplayField.PATH,
                video.folderPath.ifEmpty { LibraryFolderPath.ROOT_NAME },
            ),
        )
    }
}

/** 分组排版（方案 E）第二行：**文件信息**（大小 / 日期 / 路径）。 */
internal fun libraryRowSubtitleFile(
    video: LibraryVideo,
    fields: Set<LibraryDisplayField>,
): List<String> = libraryRowSubtitleItems(video, fields)
    .filter { it.field in GroupedFileFields }
    .map { it.text }

/** 分组排版（方案 E）第一行：**技术参数**（分辨率 / 帧率）。 */
internal fun libraryRowSubtitleTech(
    fields: Set<LibraryDisplayField>,
    frameRate: Float?,
    resolution: Pair<Int, Int>?,
    video: LibraryVideo,
): List<String> = libraryRowSubtitleItems(video, fields, frameRate, resolution)
    .filter { it.field in GroupedTechFields }
    .map { it.text }

private val GroupedTechFields = setOf(LibraryDisplayField.RESOLUTION, LibraryDisplayField.FRAME_RATE)
private val GroupedFileFields = setOf(LibraryDisplayField.SIZE, LibraryDisplayField.DATE, LibraryDisplayField.PATH)

/**
 * 行的**标题**：默认只显示文件名（去掉扩展名），开了「扩展名」显示项才在后面直接接上 `.MKV`。
 *
 * 为什么扩展名从副标题搬到标题后面（用户 2026-12-12）：副标题那一串是体积/日期/分辨率，
 * 扩展名混在里面既不像同一类信息、也离文件名太远；它本来就是文件名的组成部分。
 *
 * 为什么默认去掉扩展名：以前标题带 `.mkv`、副标题再显示一次 `MKV`，同一件事出现两遍；
 * 而且绝大多数文件扩展名对使用者没有信息量。
 */
internal fun libraryRowTitle(video: LibraryVideo, fields: Set<LibraryDisplayField>): AnnotatedString {
    val name = video.displayName
    val extension = extensionOf(name)
    val base = if (extension != null && name.lastIndexOf('.') > 0) {
        name.substring(0, name.lastIndexOf('.'))
    } else {
        name
    }
    return buildAnnotatedString {
        append(base)
        // 扩展名**不做任何特殊处理**（用户 2026-12-13）：与标题同字体、同字号、同颜色，只空一格。
        if (LibraryDisplayField.EXTENSION in fields && extension != null) append(".$extension")
    }
}

/**
 * 缩略图进度条的比例（0..1）；没看过或时长不可用返回 `null` → 不画条。
 *
 * 口径与旧的「已看 mm:ss / mm:ss」一致：`progressMs` 为 `null`/≤0 表示没看过；
 * `durationMs` 读不到（≤0）时无从算比例，也不画（而不是画一条满格骗人）。
 */
internal fun thumbnailProgressFraction(progressMs: Long?, durationMs: Long): Float? {
    if (progressMs == null || progressMs <= 0L || durationMs <= 0L) return null
    return (progressMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
}

/**
 * 帧率文案：`24fps` / `29.97fps` / `23.98fps`。读不到（null、≤0、非有限值）返回 null → 不出这一项。
 *
 * 判据：保留两位小数，**只去掉末尾的 0**（24.000 → `24fps`、29.970 → `29.97fps`、
 * 23.976 → `23.98fps`）。刻意**不把 23.976 抹成 24**：补帧/超分判读时「这片是不是整 24」
 * 本身是信息，抹平了就分不出 23.976 与 24.000 两条路。小数点固定用 `.`（不随系统区域变逗号）。
 */
internal fun frameRateText(frameRate: Float?): String? {
    if (frameRate == null || !frameRate.isFinite() || frameRate <= 0f) return null
    val text = String.format(java.util.Locale.US, "%.2f", frameRate).trimEnd('0').trimEnd('.')
    return "${text}fps"
}

/** 扩展名大写（`movie.mp4` → `MP4`）。无扩展名（没有点、或以点结尾）时返回 null。 */
internal fun extensionOf(displayName: String): String? {
    val dot = displayName.lastIndexOf('.')
    if (dot <= 0 || dot == displayName.lastIndex) return null
    return displayName.substring(dot + 1).uppercase()
}

/**
 * 行的**有效时长**：MediaStore 有就用它，没有就补一次兜底读数（见 [DurationBackfill]）。
 *
 * 为什么放组合里：兜底只对「读不到」的那几行发生，正常视频一行分支都不多花；
 * 读到的值写进 [remember] 的状态，角标与进度条同一次重组里一起出现。
 */
@Composable
internal fun rememberEffectiveDurationMs(video: LibraryVideo): Long {
    if (video.durationMs > 0L) return video.durationMs
    val context = LocalContext.current
    val key = video.uri.toString()
    var value by remember(key) { mutableLongStateOf(DurationBackfill.peek(key)) }
    LaunchedEffect(key) {
        if (value <= 0L) {
            val read = withContext(Dispatchers.IO) { DurationBackfill.read(context, video.uri, video.filePath) }
            if (read > 0L) value = read
        }
    }
    return value
}

/**
 * 分辨率兜底：隐藏目录行（MediaStore.Files）常缺 WIDTH/HEIGHT 列，副标题就只剩体积。
 * 这里用 [ResolutionBackfill] 按 filePath 直读一次，与媒体信息页口径一致（用户 2026-11-23 要求隐藏目录与普通目录一致）。
 */
@Composable
internal fun rememberEffectiveResolution(video: LibraryVideo): Pair<Int, Int>? {
    if (video.width > 0 && video.height > 0) return video.width to video.height
    val context = LocalContext.current
    val key = video.uri.toString()
    var value by remember(key) { mutableStateOf(ResolutionBackfill.peek(key)) }
    LaunchedEffect(key) {
        if (value == null) {
            val read = withContext(Dispatchers.IO) { ResolutionBackfill.read(context, video.uri, video.filePath) }
            if (read != null) value = read
        }
    }
    return value
}
