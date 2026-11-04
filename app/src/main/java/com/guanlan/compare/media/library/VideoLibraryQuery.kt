package com.guanlan.compare.media.library

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.guanlan.compare.diagnostics.RuntimeLog
import com.guanlan.compare.media.VideoContainerMime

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
enum class VideoSortField(val label: String) {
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
data class VideoSort(val field: VideoSortField, val ascending: Boolean) {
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
object VideoLibraryQuery {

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
     * @param indexHidden 「隐藏文件/目录」开关，**默认关**；只管 `.` 开头的目录与文件。
     *   两者彼此独立，不共用一条开关（合成一条时用户没法「只忽略 .nomedia 但仍不索引点目录」）。
     * @return 未排序的原始结果。**权限不足或查询失败时返回空表**，由调用方按
     *   [hasReadPermission] 区分「没授权」与「真的没有视频」，不要用空表反推权限态。
     */
    fun query(
        context: Context,
        ignoreNoMedia: Boolean = false,
        indexHidden: Boolean = false,
    ): List<LibraryVideo> {
        if (!hasReadPermission(context)) return emptyList()

        val startedAt = System.currentTimeMillis()
        val visible = runCatching { queryVisible(context) }
            .onFailure { RuntimeLog.log("lib:visible-fail ex=${it.javaClass.simpleName} msg=${it.message}") }
            .getOrDefault(emptyList())

        val hidden = if (indexHidden) {
            runCatching { queryHidden(context) }
                .onFailure { RuntimeLog.log("lib:hidden-fail ex=${it.javaClass.simpleName} msg=${it.message}") }
                .getOrDefault(emptyList())
        } else {
            emptyList()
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
        val scanned = if (AllFilesAccess.isGranted(context)) {
            runCatching { VolumeScanner.scan(context, ignoreNoMedia, indexHidden) }
                .onFailure { RuntimeLog.log("lib:scan-fail ex=${it.javaClass.simpleName} msg=${it.message}") }
                .getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val combined = mergeFilesystem(merged, scanned)

        RuntimeLog.log(
            "lib:query visible=${visible.size} hidden=${hidden.size} scanned=${scanned.size} " +
                "merged=${combined.size} ignoreNoMedia=$ignoreNoMedia indexHidden=$indexHidden " +
                "allFiles=${AllFilesAccess.isGranted(context)} cost=${System.currentTimeMillis() - startedAt}ms",
        )
        return combined
    }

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

    /** 按文件夹聚合，文件夹名升序。纯函数。 */
    fun groupByFolder(videos: List<LibraryVideo>): List<LibraryFolder> =
        videos.groupBy { it.folderPath }
            .map { (path, group) ->
                LibraryFolder(
                    path = path,
                    name = LibraryFolderPath.nameOf(path),
                    videoCount = group.size,
                    newestMs = group.maxOf { it.dateModifiedMs },
                )
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })

    // ── 以下碰 ContentResolver ────────────────────────────────────────────────

    private fun queryVisible(context: Context): List<LibraryVideo> = readVideos(
        context = context,
        collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        selection = null,
        selectionArgs = null,
        requireHidden = false,
    )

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
                "${MediaStore.MediaColumns.MIME_TYPE} IS NULL)",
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
                //（见本文件顶部注释与 `ModernMediaScanner.resolveMediaTypeFromFilePath`）。
                // 用 `relative_path`/`_data` 反推只会**丢行**：这两个列在某些设备的隐藏行上取不到，
                // `LibraryFolderPath.of(null, null)` 得到空串 → `isHidden("")` 判假 → 整批被丢掉，
                // 而失败是静默的（列表只是「打开开关没反应」），真机上就是这么表现的。
                // 非视频的隐藏文件由上面的容器后缀过滤挡掉，不需要第二道判据。
                //
                // 行 URI 必须挂在**自己那条来源集合**上：可见行是 `…/video/media/<id>`，
                // 隐藏行是 `…/file/<id>`（它不在 video 视图里，拼成 video 集合会查不到行）。
                // 缩略图与播放都吃这个 URI。
                val uri = ContentUris.withAppendedId(collection, id)
                result += LibraryVideo(
                    id = id,
                    uri = uri,
                    displayName = displayName,
                    // DATE_MODIFIED 是**秒**（MediaStore 约定），统一换成毫秒再往上走
                    dateModifiedMs = (if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L) * 1_000L,
                    durationMs = if (durationIdx >= 0) cursor.getLong(durationIdx) else 0L,
                    sizeBytes = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L,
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
