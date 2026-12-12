package com.paneplay.media.library

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.paneplay.diagnostics.RuntimeLog
import com.paneplay.media.VideoContainerMime
import java.io.File

/**
 * 视频库的排序**字段**。方向是独立的一维（[VideoSort.ascending]），两者组合成 [VideoSort]。
 *
 * 为什么从「6 个内置档」改成「字段 × 方向」：参考实现（only_player 的 `Sort.by` × `Sort.order`）
 * 就是这两维；内置方向时每加一维就得翻倍枚举，面板上也没法表达「大小 + 小→大」。
 *
 * 比参考实现多一个 [DATE]：它的四字段是标题/时长/位置/大小，而**日期是本库的现行默认**
 * （最近改动的排前面），去掉它会让默认排序被迫换成别的，整个列表观感都变。
 *
 * 「名称」档一律用 `String.CASE_INSENSITIVE_ORDER`，且都带**名称作次级键**——只按日期/体积排序时
 * 同值项的先后由系统游标顺序决定，每次查询都可能不同，列表会「自己跳」。次级键把顺序钉死。
 *
 * 按枚举 `name` 持久化（键 `library_sort_field`）：改枚举名会让老设置静默回落 [DEFAULT]。
 * 展示文案放这里与 `VideoMetadataLabel`（`media/VideoMetadata.kt`）同一先例：媒体层已承载展示串。
 */
enum class VideoSortField(
    val label: String
) {
    DATE("日期"),
    NAME("标题"),
    DURATION("时长"),
    SIZE("大小"),
    FOLDER("位置"),
    ;

    /**
     * 方向标签**按字段变**。
     *
     * 照参考实现只写 A-Z / Z-A 的话，在「时长」「大小」上读不通（时长没有字母序）。
     */
    fun directionLabel(ascending: Boolean): String = when (this) {
        DATE -> if (ascending) "旧→新" else "新→旧"
        NAME, FOLDER -> if (ascending) "A→Z" else "Z→A"
        DURATION -> if (ascending) "短→长" else "长→短"
        SIZE -> if (ascending) "小→大" else "大→小"
    }

    companion object {
        val DEFAULT = DATE

        /** 缺省/未知值一律回落 [DEFAULT]（老存档与脏数据同一处理） */
        fun fromStoredValue(raw: String?): VideoSortField =
            entries.firstOrNull { it.name == raw } ?: DEFAULT
    }
}

/**
 * 排序 = **字段 × 方向**。缺省「日期 + 降序」—— 与重构前的 `DATE_DESC` 等价，
 * 所以老存档（旧键 `library_sort` 已废弃）回落默认时**观感不变**。
 */
data class VideoSort(
    val field: VideoSortField,
    val ascending: Boolean
) {
    /**
     * 合成标签，给无障碍与测试用（面板上是两行独立的选择器，不显示这一串）。
     *
     * 刻意写成**初始化式**而不是 `get() =` 访问器：访问器里的 `field` 是 Kotlin 的**背后字段**
     * 标识符，会遮住构造参数 `field`（编译错「Property must be initialized」）。
     */
    val label: String = "${field.label}（${field.directionLabel(ascending)}）"

    companion object {
        val DEFAULT = VideoSort(VideoSortField.DEFAULT, ascending = false)

        /** 两个键各自缺失时回落默认（互不影响：只缺方向时字段仍按存档）。 */
        fun fromStored(field: String?, ascending: Boolean?): VideoSort =
            VideoSort(VideoSortField.fromStoredValue(field), ascending ?: false)
    }
}

/**
 * 设备视频库的取数入口。
 *
 * ## 两条来源（为什么必须两条）
 * - **可见项**：`MediaStore.Video`。这是系统媒体库视图，`WHERE media_type=3`。
 * - **隐藏项**：`MediaStore.Files` 里 `media_type=0 AND mime_type LIKE 'video/%'`。
 *   隐藏目录的判定在扫描期就发生了：`ModernMediaScanner.resolveMediaTypeFromFilePath(file, mime, isHidden)`
 *   里 `if (isHidden || FileUtils.isFileHidden(file)) mediaType = MEDIA_TYPE_NONE`，
 *   所以隐藏目录里的视频**永远不会进 `MediaStore.Video` 视图**。
 *   公开 API 既没有 `QUERY_ARG_MATCH_HIDDEN` 也没有 `MediaColumns.IS_HIDDEN`（compileSdk 37 的
 *   `android.jar` 逐类核对过），换表是唯一办法。
 *
 * **真机验证点（方案里的 V1）**：`mime_type` 列对 `media_type=0` 的行是否已写入需实测；
 * 若该查询返回空表，则「隐藏文件/目录」开关需要改走受信目录扫描（SAF + 递归），不是改这里几行。
 * 因此本函数对隐藏查询**整体 `runCatching`**：取不到就退回可见项，不崩、不空列表。
 *
 * ## 纯逻辑与查询分离
 * [sort] / [search] / [groupByFolder] / [LibraryFolderPath] 全是纯函数，门 `VideoLibraryQueryTest`
 * 不依赖设备与 MediaStore 即可逐条判；[query] 是唯一碰 `ContentResolver` 的地方。
 */

/**
 * 取数结果：**「查询失败」与「确实没有视频」必须可区分**。
 *
 * 原先两者都返回空表，调用方没法分辨，于是一次 MediaStore 抖动会把整个库清空、
 * 还会把空表写进下次冷启动的播种缓存（用户看到的是「视频突然全没了」，重启也没恢复）。
 */
sealed interface LibraryQueryOutcome {
    data class Rows(
        val rows: List<LibraryVideo>
    ) : LibraryQueryOutcome

    /** 查询本身失败（无权限、provider 抛异常）。**不代表库里没有视频**。 */
    data object Failed : LibraryQueryOutcome
}

object VideoLibraryQuery {
    /** 单个 `IN (...)` 查询的最大 ID 数：远低于 SQLite 变量上限 999，分批避免爆参数（评审 P1-2）。 */
    private const val IDS_PER_QUERY = 500

    /** 当前版本需要申请的读视频权限：33+ 用 `READ_MEDIA_VIDEO`，29~32 用 `READ_EXTERNAL_STORAGE` */

    /**
     * 权限态**三态**。
     *
     * Android 14+（`UPSIDE_DOWN_CAKE`）引入了「部分授权」：用户在权限弹窗里选「选择照片和视频…」
     * 之后，`READ_MEDIA_VIDEO` **不算已授权**，但 `READ_MEDIA_VISUAL_USER_SELECTED` 已授权，
     * 且 MediaStore 会正常返回**被选中的那些**视频。
     *
     * 只按「全量 / 无」两态判的后果：首页误报「需要授予权限」并只给授权引导 —— 功能其实可用，
     * 用户看到的是「明明给了权限却什么都没有」。
     */
    enum class MediaAccess { FULL, PARTIAL, NONE }

    /** 读视频的「全量」权限：33+ 是细分的 `READ_MEDIA_VIDEO`，29~32 只有旧的 `READ_EXTERNAL_STORAGE`。 */
    fun fullPermission(sdkInt: Int): String =
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    /**
     * 要申请的权限（**复数**）。
     *
     * 34+ 必须**同时**申请 `READ_MEDIA_VISUAL_USER_SELECTED`：只申请全量那一条时，
     * 系统弹窗根本不会给出「选择照片和视频…」这个选项，部分授权这条路径压根不会出现
     * （只申请全量反而更「干净」，但那不是这里的取舍 —— 我们要的是用户能少给点权限也照常用）。
     */
    fun readPermissions(sdkInt: Int = Build.VERSION.SDK_INT): Array<String> = when {
        sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
            arrayOf(fullPermission(sdkInt), Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)

        else -> arrayOf(fullPermission(sdkInt))
    }

    /**
     * 权限态判定（**纯函数**：`isGranted` 与 `sdkInt` 都注入，故三态能在纯 JVM 门里逐条判）。
     */
    fun accessState(isGranted: (String) -> Boolean, sdkInt: Int): MediaAccess = when {
        isGranted(fullPermission(sdkInt)) -> MediaAccess.FULL
        sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            isGranted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> MediaAccess.PARTIAL

        else -> MediaAccess.NONE
    }

    fun accessState(context: Context): MediaAccess = accessState(
        isGranted = { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED },
        sdkInt = Build.VERSION.SDK_INT,
    )

    /** 能不能读（**全量与部分都算能读**）：查询与「要不要显示授权引导」都按它判。 */
    fun hasReadPermission(context: Context): Boolean = accessState(context) != MediaAccess.NONE

    /**
     * 查询设备视频。
     *
     * @param ignoreNoMedia 「忽略 .nomedia 目录」开关，**默认关 = 不忽略**（对齐 only_player 的
     *   `shouldIgnoreNoMediaFiles = false`）。
     * @param indexHidden 是否**包含**隐藏项（`.` 开头的目录与文件），**默认 true = 默认显示**
     *   （2026-11-17 用户反转语义：界面开关现在叫「隐藏文件/目录」，打开 = 隐藏 = 这里传 false）。
     *   两者彼此独立，不共用一条开关（合成一条时用户没法「只忽略 .nomedia 但仍索引点目录」）。
     * @return 未排序的原始结果。**权限不足或查询失败时返回空表**，由调用方按
     *   [hasReadPermission] 区分「没授权」与「真的没有视频」，不要用空表反推权限态。
     */
    fun query(
        context: Context,
        ignoreNoMedia: Boolean = false,
        indexHidden: Boolean = true,
        includeFilesystemScan: Boolean = true,
        verifyByContentUri: Boolean = false,
    ): LibraryQueryOutcome {
        if (!hasReadPermission(context)) return LibraryQueryOutcome.Failed

        val startedAt = System.currentTimeMillis()
        val visibleAttempt = runCatching { queryVisible(context) }
            .onFailure { RuntimeLog.log("lib:visible-fail ex=${it.javaClass.simpleName} msg=${it.message}") }
        val visible = visibleAttempt.getOrDefault(emptyList())

        val hiddenAttempt = if (indexHidden) {
            runCatching { queryHidden(context) }
                .onFailure { RuntimeLog.log("lib:hidden-fail ex=${it.javaClass.simpleName} msg=${it.message}") }
        } else {
            null
        }
        val hidden = hiddenAttempt?.getOrDefault(emptyList()) ?: emptyList()
        // 两路 MediaStore 查询**都**失败才算「查询失败」：只挂一路时按拿到的部分出结果
        // （少几行好过整库消失，且日志里已有 `lib:*-fail`）。
        if (visibleAttempt.isFailure && (hiddenAttempt?.isFailure ?: false)) {
            RuntimeLog.log("lib:query failed (both paths) indexHidden=$indexHidden")
            return LibraryQueryOutcome.Failed
        }

        // 两个查询同源同 _ID 空间，按 id 去重且**可见项优先**（同一文件不可能同时在两边，
        // 但供应商实现一旦重叠，可见项带完整媒体列、信息更全）
        val merged = if (hidden.isEmpty()) {
            visible
        } else {
            val visibleIds = visible.mapTo(HashSet()) { it.id }
            visible + hidden.filterNot { it.id in visibleIds }
        }

        // 第二条取数路径：文件系统扫描。只有拿到「所有文件访问」才有效 —— 没这条权限时遍历卷根
        // 只会得到空目录，那时**不要把空结果当成「设备上没有视频」**（授权引导在库页那枚提示条上）。
        // 它补的是 MediaStore 结构上看不到的那些：隐藏目录里的、以及系统还没索引的（参考实现同款做法）。
        val scanned = if (includeFilesystemScan && AllFilesAccess.isGranted(context)) {
            runCatching { VolumeScanner.scan(context, ignoreNoMedia, indexHidden) }
                .onFailure { RuntimeLog.log("lib:scan-fail ex=${it.javaClass.simpleName} msg=${it.message}") }
                .getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val combined = mergeFilesystem(merged, scanned)

        val refined = refineCandidates(context, combined, verifyByContentUri)
        val verified = refined.rows
        RuntimeLog.log(
            "lib:query visible=${visible.size} hidden=${hidden.size} scanned=${scanned.size} " +
                "merged=${combined.size} live=${verified.size} dropped=${combined.size - verified.size} " +
                "tsDropped=${refined.beforeContainerCheck - verified.size} " +
                "ignoreNoMedia=$ignoreNoMedia indexHidden=$indexHidden " +
                "allFiles=${AllFilesAccess.isGranted(context)} cost=${System.currentTimeMillis() - startedAt}ms",
        )
        return LibraryQueryOutcome.Rows(verified)
    }

    /**
     * 只重查**指定的若干个视频 ID**（增量刷新用）。
     *
     * 外部增删/改名时，ContentObserver 给的是变更行 URI，取 `_ID` 后只查这几行，
     * 不再整表重查（对齐 only_player 的 `syncMediaStoreItem(id)`）。某个 ID 查不到 = 该行已被删除。
     *
     * 与 [query] 共用同一套过滤：回收站/写入中剔除、隐藏项容器后缀判定、文件存在性校验。
     * @return 这些 ID 中**当前仍存在且合格**的行（删掉的不会出现在结果里）。
     */
    fun queryByIds(
        context: Context,
        ids: Collection<Long>,
        indexHidden: Boolean = true,
    ): LibraryQueryOutcome {
        if (ids.isEmpty() || !hasReadPermission(context)) {
            return LibraryQueryOutcome.Rows(emptyList())
        }
        val idList = ids.distinct().filter { it > 0L }
        if (idList.isEmpty()) return LibraryQueryOutcome.Rows(emptyList())

        val visible = ArrayList<LibraryVideo>(idList.size)
        val hidden = ArrayList<LibraryVideo>()
        // 分片：单个 IN 子句的占位符数量受 SQLite 变量上限（传统 999）约束。一次性拷入很多视频时
        // ContentObserver 会带回成百上千个 ID，不分片会直接抛 SQLiteException —— 而异常若被当成
        // 「空结果」，调用方会把这几百行当成「已删除」从列表里抹掉（评审 P1-2）。故按 IDS_PER_QUERY 分批。
        for (chunk in idList.chunked(IDS_PER_QUERY)) {
            val placeholders = chunk.joinToString(separator = ",") { "?" }
            val args = chunk.map { it.toString() }.toTypedArray()

            val chunkVisible = runCatching {
                readVideos(
                    context = context,
                    collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    selection = "(${trashAndPendingSelection()}) AND ${MediaStore.MediaColumns._ID} IN ($placeholders)",
                    selectionArgs = args,
                    requireHidden = false,
                )
            }.getOrElse { return LibraryQueryOutcome.Failed } // 查询失败 ≠ 这些行被删；交给调用方放弃本次增量
            visible += chunkVisible

            if (indexHidden) {
                val chunkHidden = runCatching {
                    readVideos(
                        context = context,
                        collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
                        selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE}=? AND (" +
                            "${MediaStore.MediaColumns.MIME_TYPE} LIKE ? OR " +
                            "${MediaStore.MediaColumns.MIME_TYPE} IS NULL) AND " +
                            trashAndPendingSelection() + " AND " +
                            "${MediaStore.MediaColumns._ID} IN ($placeholders)",
                        selectionArgs = arrayOf(
                            MediaStore.Files.FileColumns.MEDIA_TYPE_NONE.toString(),
                            "video/%",
                        ) + args,
                        requireHidden = true,
                    ).filter { VideoContainerMime.fromFileName(it.displayName) != null }
                }.getOrElse { return LibraryQueryOutcome.Failed }
                hidden += chunkHidden
            }
        }

        val merged = if (hidden.isEmpty()) {
            visible
        } else {
            val visibleIds = visible.mapTo(HashSet()) { it.id }
            visible + hidden.filterNot { it.id in visibleIds }
        }
        val verified = refineCandidates(context, merged).rows
        RuntimeLog.log("lib:queryByIds ids=${idList.size} visible=${visible.size} hidden=${hidden.size} live=${verified.size}")
        return LibraryQueryOutcome.Rows(verified)
    }

    /**
     * 合并后的候选行 → 可展示行：全量查询与增量查询**共用这一条**。
     *
     * 三道判据的顺序有依赖：先剔回收站残留，再剔「确认已删」，最后按容器内容复核（读文件头最贵）。
     * 任何一条在两条取数路径里各写一遍，都会出现「全量刷新剔掉了、增量刷新又把它塞回来」。
     */
    private fun refineCandidates(
        context: Context,
        candidates: List<LibraryVideo>,
        verifyByContentUri: Boolean = false,
    ): Refined {
        // 回收站残留 / 被外部删除后 MediaStore 尚未重扫的陈旧行
        val trashFree = candidates.filterNot { isTrashArtifact(it) }
        // 「所有文件访问」不在手时不用 File.exists 校验：裸 File.exists 一律 false，会把整库误清空。
        // 只剔「确认已删」的行（父目录可读但文件没了）；父目录都读不到时（外接盘卸载、SAF/代理
        // provider）无法判定，保留 —— 否则会把整类来源误清空（评审 P2-5）。
        // 手动刷新（verifyByContentUri=true）且无 All-Files 时，额外用「内容 URI 能否打开」剔陈旧行：
        // 文件被别的 App 移走后旧行指向已不存在的路径、打开抛 FileNotFoundException —— 这样手动刷新
        // 立刻能摘掉幽灵行，不再只能干等系统自动刷新（用户 2026-12 报「手动刷新没用」）。
        val live = when {
            AllFilesAccess.isGranted(context) -> trashFree.filterNot { isConfirmedGoneByFile(it) }
            verifyByContentUri -> trashFree.filterNot { isContentUriGone(context, it) }
            else -> trashFree
        }
        // TS 家族按容器内容复核（扩展名不可信）；读不到文件头不代表不是视频，保留。
        val containerChecked = if (AllFilesAccess.isGranted(context)) {
            live.filter { looksLikeRealVideoContainer(it) }
        } else {
            live
        }
        // 媒体信息全无的行（时长与宽高都为 0）再做一次内容复核：这类行多半是「扩展名像视频、
        // 内容其实是别的格式 / 已损坏」——点开不能播（用户 2026-12-12 报）。
        // 只对这一小撮行开文件，正常行一行都不多花（有媒体信息的行系统已经替我们验过）。
        val verified = if (AllFilesAccess.isGranted(context)) {
            containerChecked.filter { row ->
                if (row.durationMs > 0L || row.width > 0 || row.height > 0) return@filter true
                val path = row.filePath ?: return@filter true
                VideoPlayabilityProbe.isPlayable(File(path))
            }
        } else {
            containerChecked
        }
        return Refined(verified, live.size)
    }

    /** [refineCandidates] 的结果：行 + 容器复核前的条数（运行日志要报「TS 剔了几条」）。 */
    private class Refined(
        val rows: List<LibraryVideo>,
        val beforeContainerCheck: Int
    )

    /**
     * 文件是否**确实已被删除**（而不是「读不到」）。
     * 只有父目录存在且可读、而文件本身不存在时才算已删；外接盘卸载 / SAF / 代理 provider
     * 这类父目录都不可见的情况一律判定「未删」保留，否则有 AllFilesAccess 时会把整类来源误清空（评审 P2-5）。
     */
    private fun isConfirmedGoneByFile(video: LibraryVideo): Boolean {
        val path = video.filePath ?: return false
        val file = File(path)
        if (file.exists()) return false
        val parent = file.parentFile ?: return false
        return parent.exists() && parent.canRead()
    }

    /**
     * 「所有文件访问」不在手时判陈旧：内容 URI 打开抛 [java.io.FileNotFoundException] 才算文件真的没了
     * （被别的 App 移走 / 删除）。**只认 FileNotFoundException**：SecurityException（部分授权下未选中的）、
     * IO 抖动一律保留，避免把「暂时读不到」误清空。
     */
    private fun isContentUriGone(context: Context, video: LibraryVideo): Boolean = runCatching {
        context.contentResolver.openAssetFileDescriptor(video.uri, "r")?.use { }
    }.exceptionOrNull() is java.io.FileNotFoundException

    /**
     * 是否回收站/写入残留：文件名以 `.trashed-`/`.pending-` 开头，或位于 `.MediaTrash`/`.Trash`/`.recycle` 目录。
     * 这类文件扩展名仍是视频、文件也还在，靠 [File.exists] 判不出来，必须按形态判掉。
     */
    internal fun isTrashArtifact(video: LibraryVideo): Boolean =
        VideoAdmission.isTrashArtifact(video.displayName, video.filePath)

    /**
     * `.ts/.m2ts/.mts` 只看扩展名会把 TypeScript 源码/文本误当视频（用户 2026-11-19 再报「还是能扫描到 ts」）。
     * MediaStore 隐藏项那一路（`Files` + `media_type=0`）也按扩展名收录，文件系统扫描同理，故在这里统一按
     * **容器内容**复核：TS 家族必须前几个包边界都是 0x47 才保留。
     * 无绝对路径、或读不到文件（权限不足）时无法校验，此时**宁可保留**，不能因为读不到就把真 TS 也删了。
     */
    internal fun looksLikeRealVideoContainer(video: LibraryVideo): Boolean =
        VideoAdmission.isRealContainer(video.displayName, video.filePath)

    /**
     * MediaStore 行与文件系统行合流（纯函数，门直接判）。
     *
     * 去重先按**绝对路径**（两个来源都有：MediaStore 取 `_data`，扫描取 `File.absolutePath`）；
     * MediaStore 的 `_data` 取不到时（真机上隐藏行可能如此）退回「文件名 + 体积」这一对 ——
     * 同名同体积视作同一文件。**MediaStore 行优先**：它带完整的媒体列（时长/宽高），扫描行没有。
     */
    fun mergeFilesystem(
        mediaStoreRows: List<LibraryVideo>,
        scannedRows: List<LibraryVideo>,
    ): List<LibraryVideo> {
        if (scannedRows.isEmpty()) return mediaStoreRows
        val knownPaths = mediaStoreRows.mapNotNullTo(HashSet()) { it.filePath }
        val knownNames = mediaStoreRows.filter { it.filePath == null }.mapTo(HashSet()) { nameKey(it) }
        val extra = scannedRows.filterNot { row ->
            val path = row.filePath
            (path != null && path in knownPaths) || nameKey(row) in knownNames
        }
        return mediaStoreRows + extra
    }

    /**
     * 增量合并：把一次「按 ID 重查」的结果并进上一次的列表（纯函数，门可直接判）。
     *
     * - [changedIds] 对应的旧行先移除（它们要么被改写、要么已删除）；
     * - 保留行里若有与 [currentRows]**同路径**的（之前来自文件系统扫描、现在被 MediaStore 收录），
     *   让位给新行，避免同一文件出现两行；
     * - 按 id、路径去重，[currentRows] 内部重复也只留第一条。
     *
     * 顺序不作保证（保留行在前、变更行在后）；列表页展示前会再 [sort]。
     */
    fun applyChangedRows(
        previous: List<LibraryVideo>,
        changedIds: Set<Long>,
        currentRows: List<LibraryVideo>,
    ): List<LibraryVideo> {
        if (changedIds.isEmpty()) return previous
        val foundPaths = currentRows.mapNotNullTo(HashSet()) { it.filePath }
        val seenIds = HashSet<Long>(previous.size + currentRows.size)
        val seenPaths = HashSet<String>()
        val out = ArrayList<LibraryVideo>(previous.size + currentRows.size)
        for (row in previous) {
            if (row.id in changedIds) continue
            val path = row.filePath
            if (path != null && path in foundPaths) continue
            if (!seenIds.add(row.id)) continue
            if (path != null && !seenPaths.add(path)) continue
            out += row
        }
        for (row in currentRows) {
            if (!seenIds.add(row.id)) continue
            val path = row.filePath
            if (path != null && !seenPaths.add(path)) continue
            out += row
        }
        return out
    }

    /** `_data` 缺失时的兜底去重键：同名同体积。 */
    private fun nameKey(video: LibraryVideo): String = "${video.displayName}|${video.sizeBytes}"

    /**
     * 按「字段 × 方向」排序。纯函数，不改入参。
     *
     * 比较器全部**显式构造**、不用 `compareBy(comparator, selector)` 重载：该重载的 `T`
     * 由 lambda 参数反推，在 `sortedWith` 位置推断不出来（编译期 `CANNOT_INFER_PARAMETER_TYPE`）。
     *
     * 「标题」档自己就是名称比较器，不再套次级键（套了是同一个比较器、白做一层）。
     */
    fun sort(videos: List<LibraryVideo>, sort: VideoSort): List<LibraryVideo> {
        val primary = when (sort.field) {
            VideoSortField.DATE ->
                orderBy({ it.dateModifiedMs }, descending = !sort.ascending)

            VideoSortField.NAME ->
                if (sort.ascending) NAME_ORDER else NAME_ORDER.reversed()

            VideoSortField.DURATION ->
                orderBy({ it.durationMs }, descending = !sort.ascending)

            VideoSortField.SIZE ->
                orderBy({ it.sizeBytes }, descending = !sort.ascending)

            VideoSortField.FOLDER ->
                if (sort.ascending) FOLDER_ORDER else FOLDER_ORDER.reversed()
        }
        // 最后一级一律补 **id**：名字/日期/体积同值的项（真实库里很常见：同目录同名的连拍、
        // 同一天导入的一批）如果只到名称这一级，它们的相对顺序就由底层顺序决定 ——
        // 而底层顺序在「MediaStore + 文件系统扫描」合流时并不保证跨进程稳定，表现出来就是
        // 「每次启动列表里的几项自己换个位置」。补 id 后是全序，输入顺序不再影响输出。
        return if (sort.field == VideoSortField.NAME) {
            videos.sortedWith(withIdTieBreak(primary))
        } else {
            videos.sortedWith(withIdTieBreak(withNameTieBreak(primary)))
        }
    }

    /**
     * 这次重查里**新出现**的视频 URI（空集 = 没有新增）。
     *
     * 只服务「新增行高亮」（方案 D）：反馈落在真正变了的那几行上，整块内容的透明度不再动。
     *
     * `previous` 为空时**一律**返回空集：那是首次查询（缓存没播种的首次安装），此刻屏上还没有
     * 任何一行可比，把首查结果全标成「新增」就是整屏亮一遍 —— 与要消掉的那个观感同一个东西。
     * 内容没变时也提前返回：省掉几万条时的差集计算，也就不会有「没变却亮了几行」。
     */
    fun addedUris(previous: List<LibraryVideo>, current: List<LibraryVideo>): Set<String> {
        if (previous.isEmpty()) return emptySet()
        if (previous.size == current.size && sameContent(previous, current)) return emptySet()
        val known = previous.mapTo(HashSet(previous.size)) { it.id }
        return current.asSequence()
            .filterNot { it.id in known }
            .mapTo(HashSet()) { it.uri.toString() }
    }

    /**
     * 内容是否相同（**与顺序无关**）。
     *
     * 判据从「列表相等」升级成「按 id 对齐后逐字段相等」：
     * 缓存播种的那份与本次查询结果只要**是同一批视频**就算没变，顺序抖动不该被当成内容变化 ——
     * 否则每次冷启动都会因为顺序不同而播一次刷新反馈（用户看到「刷新完闪一下」）。
     */
    fun sameContent(a: List<LibraryVideo>, b: List<LibraryVideo>): Boolean {
        if (a === b) return true
        if (a.size != b.size) return false
        val byId = b.associateBy { it.id }
        // 有重复 id 时这张表会丢行，退化成有序比较（宁可多亮一次新增行，也不要漏判成"没变"）
        if (byId.size != b.size) return a.map { it.stableForDiff() } == b.map { it.stableForDiff() }
        return a.all { row -> byId[row.id]?.stableForDiff() == row.stableForDiff() }
    }

    /**
     * 参与「内容是否变化」判定的字段集合：**排除不落盘的派生字段**。
     *
     * [LibraryVideo.frameRate] 不进 `LibraryVideoCodec`（查询白拿的 `CAPTURE_FRAMERATE` 只是一部分来源，
     * 主体是列表行懒读容器头的回填）。因此：
     * ① 冷启动时缓存的 173 条全为 `null`、查询结果里相机录像带值 → 逐字段比较必然不等 →
     *    `changed=true` → 整层内容淡入一次 = 真机报的「每次启动闪一下」（该淡入已按方案 D 撤掉）（2026-10-26 日志实证：
     *    `changed=true prev=173 rows=173 sameSet=true`）；
     * ② 懒读回填补上帧率时同样会判成「变了」，再白闪一次。
     * 它也不参与任何排序键，排除它不影响顺序。**将来再加派生字段，一并加到这里。**
     */
    private fun LibraryVideo.stableForDiff(): LibraryVideo = copy(frameRate = null)

    /** 名称升序（大小写不敏感）。同值档的**次级键**：没有它，先后由游标顺序决定，列表会自己跳。 */
    private val NAME_ORDER: Comparator<LibraryVideo> =
        Comparator { a, b -> String.CASE_INSENSITIVE_ORDER.compare(a.displayName, b.displayName) }

    /**
     * 所在目录升序（大小写不敏感）。
     *
     * 与参考实现的 `By.PATH` 同义：同目录的项聚成一段，平铺模式下也能看出目录边界。
     */
    private val FOLDER_ORDER: Comparator<LibraryVideo> =
        Comparator { a, b -> String.CASE_INSENSITIVE_ORDER.compare(a.folderPath, b.folderPath) }

    private fun <R : Comparable<R>> orderBy(
        selector: (LibraryVideo) -> R,
        descending: Boolean = false,
    ): Comparator<LibraryVideo> = Comparator { a, b ->
        val result = selector(a).compareTo(selector(b))
        if (descending) -result else result
    }

    /**
     * 主键相同再按名称比。
     *
     * 手写而不用 `thenComparator`：该扩展在 `sortedWith` 位置的参数类型解析结果与预期不符
     * （被解析成函数类型，编译期 `ARGUMENT_TYPE_MISMATCH`）。比较器组合只用到 `compare`，
     * 自己写反而不依赖任何 stdlib 扩展。
     */
    private fun withNameTieBreak(primary: Comparator<LibraryVideo>): Comparator<LibraryVideo> =
        Comparator { a, b -> primary.compare(a, b).takeIf { it != 0 } ?: NAME_ORDER.compare(a, b) }

    /** 最后一级按 id：`_ID` 唯一，补上它比较器就成为**全序**，`sortedWith` 的输出与输入顺序无关。 */
    private fun withIdTieBreak(primary: Comparator<LibraryVideo>): Comparator<LibraryVideo> =
        Comparator { a, b -> primary.compare(a, b).takeIf { it != 0 } ?: a.id.compareTo(b.id) }

    /**
     * 文件名/文件夹名子串匹配（不区分大小写，不做拼音——不引第三方依赖）。
     *
     * @param matchFolderName 文件夹模式下同时匹配文件夹名；搜索结果本身跨文件夹平铺，故默认开。
     * @return 关键词为空时原样返回，界面上「清空搜索」不会把列表变成空表。
     */
    fun search(
        videos: List<LibraryVideo>,
        keyword: String,
        matchFolderName: Boolean = true,
    ): List<LibraryVideo> {
        val query = keyword.trim()
        if (query.isEmpty()) return videos
        return videos.filter { video ->
            video.displayName.contains(query, ignoreCase = true) ||
                (matchFolderName && LibraryFolderPath.nameOf(video.folderPath).contains(query, ignoreCase = true))
        }
    }

    /**
     * 按文件夹聚合，**按 [sort] 档排序**。纯函数。
     *
     * 2026-11-17 用户报「文件夹模式的排序没效果」，根因是这里原先**写死**按名字升序：
     * 用户选的档位在文件夹总览这一层被整层覆盖（文件夹内部那一层用的是已排好的 `sorted`，一直是对的）。
     *
     * 排序取**合计值**（用户 2026-11-17 定）：`totalSizeBytes` / `totalDurationMs`。
     * 用组内代表值（最新那条、最大那条）排序的话，格子里的数字与顺序对不上，用户无法验证。
     *
     * 同值一律用**名字**兜底（用户明确同意）：文件夹不像视频有 `id` 可以补全序，
     * 而 `groupBy` 的 Map 迭代顺序在不同 JVM/不同输入顺序下并不稳定 —— 没有兜底键时
     * 「两个 100MB 的文件夹」每次刷新都可能换位置。
     */
    fun groupByFolder(videos: List<LibraryVideo>, sort: VideoSort = VideoSort.DEFAULT): List<LibraryFolder> {
        val folders = videos.groupBy { it.folderPath }
            .map { (path, group) ->
                LibraryFolder(
                    path = path,
                    name = LibraryFolderPath.nameOf(path),
                    videoCount = group.size,
                    newestMs = group.maxOf { it.dateModifiedMs },
                    totalSizeBytes = group.sumOf { it.sizeBytes },
                    totalDurationMs = group.sumOf { it.durationMs },
                )
            }
        // 显式标类型：`compareBy(comparator) { … }` 的 `T` 无处推断（没有声明类型时编译器报
        // 「Cannot infer type for type parameter 'T'」）。
        val byName: Comparator<LibraryFolder> = compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        // 主键按档位取，方向由 `ascending` 定；`descending = !ascending` 与 [sort] 里视频那条同构。
        val primary: Comparator<LibraryFolder> = when (sort.field) {
            VideoSortField.DATE -> if (sort.ascending) {
                compareBy { it.newestMs }
            } else {
                compareByDescending { it.newestMs }
            }

            // 名字档的方向也要跟 `ascending` 走（其余档位靠 compareBy/compareByDescending 表达方向，
            // 名字这条是现成 comparator，方向得自己翻）。
            VideoSortField.NAME -> if (sort.ascending) byName else byName.reversed()

            VideoSortField.DURATION -> if (sort.ascending) {
                compareBy { it.totalDurationMs }
            } else {
                compareByDescending { it.totalDurationMs }
            }

            VideoSortField.SIZE -> if (sort.ascending) {
                compareBy { it.totalSizeBytes }
            } else {
                compareByDescending { it.totalSizeBytes }
            }

            // 「位置」档对文件夹这一层没有意义（每个文件夹自己就是一个位置）：退化成名字序，
            // 与「按位置排视频」时组内文件名的相对顺序在观感上一致。
            VideoSortField.FOLDER -> if (sort.ascending) byName else byName.reversed()
        }
        return folders.sortedWith(if (sort.field == VideoSortField.NAME) primary else primary.then(byName))
    }

    // ── 以下碰 ContentResolver ────────────────────────────────────────────────

    private fun queryVisible(context: Context): List<LibraryVideo> = readVideos(
        context = context,
        collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        selection = trashAndPendingSelection(),
        selectionArgs = null,
        requireHidden = false,
    )

    /**
     * Android 回收站（IS_TRASHED）与写入中（IS_PENDING）的行不算「库里的视频」：
     * 用户删除后到系统彻底清理之间，这些行仍留在 MediaStore，不过滤就会一直显示（用户报
     * 「树形目录不会清理不存在的视频」）。minSdk 29：IS_PENDING 自 Q 起有，IS_TRASHED 自 R 起有。
     */
    private fun trashAndPendingSelection(): String {
        val parts = ArrayList<String>(2)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            parts += "${MediaStore.MediaColumns.IS_TRASHED}=0"
        }
        parts += "${MediaStore.MediaColumns.IS_PENDING}=0"
        return parts.joinToString(" AND ")
    }

    private fun queryHidden(context: Context): List<LibraryVideo> {
        val rows = readVideos(
            context = context,
            collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
            // MEDIA_TYPE_NONE(0)：扫描期被判为隐藏的文件都落在这一档。
            //
            // mime **不能只认 `LIKE 'video/%'`**：被标成隐藏项的扫描路径不保证把 mime 写进去，
            // 漏掉 NULL 会把这类行整批丢掉 —— 真机报障「隐藏文件/目录打开没作用」的候选成因之一。
            // 放宽到 NULL 之后再在 Kotlin 侧按**容器后缀**过滤，避免把非视频的隐藏文件也收进来。
            selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE}=? AND (" +
                "${MediaStore.MediaColumns.MIME_TYPE} LIKE ? OR " +
                "${MediaStore.MediaColumns.MIME_TYPE} IS NULL) AND " +
                trashAndPendingSelection(),
            selectionArgs = arrayOf(
                MediaStore.Files.FileColumns.MEDIA_TYPE_NONE.toString(),
                "video/%",
            ),
            requireHidden = true,
        )
        val videos = rows.filter { VideoContainerMime.fromFileName(it.displayName) != null }
        RuntimeLog.log("lib:hidden rows=${rows.size} videos=${videos.size}")
        return videos
    }

    @Suppress("DEPRECATION") // RELATIVE_PATH 之外的兜底来源：_data 仍可读，只是不允许写
    private fun readVideos(
        context: Context,
        collection: Uri,
        selection: String?,
        selectionArgs: Array<String>?,
        requireHidden: Boolean,
    ): List<LibraryVideo> {
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.DURATION)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.RELATIVE_PATH)
            add(MediaStore.MediaColumns.DATA)
            add(MediaStore.MediaColumns.WIDTH)
            add(MediaStore.MediaColumns.HEIGHT)
            // CAPTURE_FRAMERATE 是 API 30 才有的列（本项目 minSdk 29）：低版本查它会让整次查询
            // 因「未知列」直接失败。它白拿，但**通常只有相机录像才有**，取不到由列表行懒读补。
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.MediaColumns.CAPTURE_FRAMERATE)
            }
        }.toTypedArray()
        val order = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
        val result = ArrayList<LibraryVideo>()
        context.contentResolver.query(collection, projection, selection, selectionArgs, order)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
            val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val durationIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DURATION)
            val sizeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
            val dateIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
            val dateAddedIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
            val relativeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
            val dataIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
            val widthIdx = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
            val heightIdx = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
            val frameRateIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.MediaColumns.CAPTURE_FRAMERATE)
            } else {
                -1
            }
            if (idIdx < 0) return emptyList()

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val dataPath = if (dataIdx >= 0) cursor.getString(dataIdx) else null
                val displayName = (if (nameIdx >= 0) cursor.getString(nameIdx) else null)
                    ?.takeIf { it.isNotBlank() }
                    ?: dataPath?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                    ?: "未知视频"
                val folderPath = LibraryFolderPath.of(
                    relativePath = if (relativeIdx >= 0) cursor.getString(relativeIdx) else null,
                    dataPath = dataPath,
                )
                // 这里**不得**再按「路径里有没有 `.` 开头的一段」二次判定隐藏。
                //
                // 判据已经在 selection 里：调用方查的是 `media_type=0` 那一档，而
                // `MEDIA_TYPE_NONE` 正是扫描器给隐藏文件/隐藏目录打上的标记
                // （见本文件顶部注释与 `ModernMediaScanner.resolveMediaTypeFromFilePath`）。
                // 用 `relative_path`/`_data` 反推只会**丢行**：这两个列在某些设备的隐藏行上取不到，
                // `LibraryFolderPath.of(null, null)` 得到空串 → `isHidden("")` 判假 → 整批被丢掉，
                // 而失败是静默的（列表只是「打开开关没反应」），真机上就是这么表现的。
                // 非视频的隐藏文件由上面的容器后缀过滤挡掉，不需要第二道判据。
                //
                // 行 URI 必须挂在**自己那条来源集合**上：可见行是 `…/video/media/<id>`，
                // 隐藏行是 `…/file/<id>`（它不在 video 视图里，拼成 video 集合会查不到行）。
                // 缩略图与播放都吃这个 URI。
                val uri = ContentUris.withAppendedId(collection, id)
                // 隐藏行（MediaStore.Files，media_type=NONE）常常没有 DURATION / DATE_MODIFIED / SIZE
                // 这几列值；不补的话列表行只剩「体积」一项（用户 2026-11-22 报「隐藏文件夹的视频只能
                // 显示体积」）。这里用文件系统兜底：日期取 lastModified、体积取 length；时长仍留 0，
                // 由列表层的 DurationBackfill 懒读（MMR）。
                val backingFile = dataPath?.let { File(it) }
                val rawDateMs = (if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L) * 1_000L
                val rawDateAddedMs = (if (dateAddedIdx >= 0) cursor.getLong(dateAddedIdx) else 0L) * 1_000L
                val rawSize = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                val resolvedDateMs = rawDateMs.takeIf { it > 0L }
                    ?: rawDateAddedMs.takeIf { it > 0L }
                    ?: backingFile?.lastModified()?.takeIf { it > 0L } ?: 0L
                // 诊断（用户 2026-11-23「隐藏文件夹视频还是只显示体积」）：隐藏行若日期仍为 0，
                // 打一条原始列值，判断是 provider 全不给、还是仅 DATE_MODIFIED 缺失。
                if (requireHidden && resolvedDateMs <= 0L) {
                    com.paneplay.diagnostics.RuntimeLog.log(
                        "lib:hidden-nodate id=$id name=$displayName data=${dataPath != null} " +
                            "mod=${rawDateMs / 1_000L} added=${rawDateAddedMs / 1_000L} " +
                            "fileMod=${backingFile?.lastModified() ?: -1L}",
                    )
                }
                result += LibraryVideo(
                    id = id,
                    uri = uri,
                    displayName = displayName,
                    dateModifiedMs = resolvedDateMs,
                    durationMs = if (durationIdx >= 0) cursor.getLong(durationIdx) else 0L,
                    sizeBytes = rawSize.takeIf { it > 0L }
                        ?: backingFile?.length()?.takeIf { it > 0L } ?: 0L,
                    folderPath = folderPath,
                    filePath = dataPath,
                    width = if (widthIdx >= 0) cursor.getInt(widthIdx) else 0,
                    height = if (heightIdx >= 0) cursor.getInt(heightIdx) else 0,
                    fromHiddenDir = requireHidden,
                    // 列不存在或该行没值时 `getFloat` 给 0 → 统一成 null（「没有」比「0fps」诚实）
                    frameRate = if (frameRateIdx >= 0) cursor.getFloat(frameRateIdx).takeIf { it > 0f } else null,
                )
            }
        }
        return result
    }
}
