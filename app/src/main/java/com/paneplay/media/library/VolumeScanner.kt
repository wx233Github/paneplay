package com.paneplay.media.library

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.util.Log
import com.paneplay.diagnostics.RuntimeLog
import java.io.File
import kotlin.math.abs

/**
 * 「忽略 `.nomedia` / 隐藏目录」的**目录剪枝判据**（纯函数，两条参考实现的口径合并）。
 *
 * 为什么要合并两个口径：mpvEx 只认「目录名以 `.` 开头」，only_player 只认「任一层父目录里有 `.nomedia`」，
 * 而 AOSP 的隐藏判定（`FileUtils.isDirectoryHidden`）是**两个都算**。我们用系统那套，
 * 免得「同一条路径在系统媒体库里是隐藏、在我们列表里不是」。
 */
internal object AllFilesScanPolicy {
    /**
     * 是否跳过这个目录（不下钻）。
     *
     * 两个判据**彼此独立**（2026-10-07 拆开，此前合成一个「隐藏文件/目录」开关）：
     * - `.` 开头的目录属「隐藏」，由 [indexHidden] 决定收不收（AOSP `isDirectoryHidden` 的目录名口径）；
     * - `.nomedia` 目录由 [ignoreNoMedia] 决定，**默认不忽略**（对齐 only_player 的
     *   `shouldIgnoreNoMediaFiles = false`）。
     *
     * [indexHidden] **缺省 true = 默认收录**（2026-11-17 用户反转语义：界面开关叫「隐藏文件/目录」，
     * 打开 = 隐藏 = 这里传 false）；`.nomedia` 一路缺省仍是不忽略。
     *
     * @param containsNoMedia 该目录里直接存在 `.nomedia` 文件
     */
    fun shouldSkipDirectory(
        name: String,
        containsNoMedia: Boolean,
        ignoreNoMedia: Boolean,
        indexHidden: Boolean,
    ): Boolean {
        // 系统回收站目录（HyperOS/MIUI 的 `.MediaTrash`、部分 ROM 的 `.Trash`/`.recycle`）：
        // 用户「删除」的视频被移到这里、文件仍在，扩展名仍是视频；任何档位都不该收录。
        if (name == ".MediaTrash" || name == ".Trash" || name == ".recycle") return true
        if (!indexHidden && name.startsWith(".")) return true
        if (ignoreNoMedia && containsNoMedia) return true
        return false
    }

    /**
     * 系统不允许第三方遍历的目录（即使有「所有文件访问」也读不到，进去只会白费时间）。
     * 按**路径段**判，而不是只判名字：`Android` 本身可以进，`Android/data`、`Android/obb` 不行。
     */
    fun shouldSkipSystemPath(path: String): Boolean {
        val marker = "/Android/data/"
        val obb = "/Android/obb/"
        return path.endsWith("/Android/data") ||
            path.contains(marker) ||
            path.endsWith("/Android/obb") ||
            path.contains(obb)
    }
}

/**
 * 卷根文件系统扫描：MediaStore 之外的第二条取数路径（两个参考播放器都这么做）。
 *
 * ## 为什么不走 MediaStore
 *
 * 隐藏目录里的视频在扫描期就被写成 `media_type=0`，只落在 `files` 表且真机实测第三方查询取不到；
 * `.nomedia` 目录整棵不扫。只有直接遍历文件系统才能看见它们。
 *
 * ## 前提
 *
 * 必须有「所有文件访问」（见 [AllFilesAccess]）。没这条权限时遍历 `/storage/emulated/0` 只会得到空目录，
 * 故调用方必须先判权限，别把空结果当成「设备上没有视频」。
 */
object VolumeScanner {
    /** 单次扫描的结果行数上限：只作**防爆**用（畸形目录树/循环挂载），正常设备远到不了。 */
    const val MAX_FILES = 20_000

    /**
     * 遍历给定的根，收集视频文件。
     *
     * 纯文件系统操作（不碰 MediaStore / ContentResolver），故可在测试里喂临时目录直接判行为。
     * 逐目录 `canRead()` + `runCatching`：遍历途中任何一层抛异常（权限、I/O、畸形名字）
     * 只丢那一层，不整批放弃 —— 用户要的是「尽量看到」，不是「全有或全无」。
     */
    fun scanRoots(
        roots: List<File>,
        ignoreNoMedia: Boolean = false,
        indexHidden: Boolean = true,
        /**
         * 内容复核（是否真的读得出视频轨）。抽成形参是为了让扫描规则的测试不依赖
         * `MediaMetadataRetriever`：Robolectric 下它读不了临时目录里的假文件，会一律判死。
         * 生产路径一律用默认值 [VideoPlayabilityProbe.isPlayable]。
         */
        isPlayable: (File) -> Boolean = VideoPlayabilityProbe::isPlayable,
    ): List<LibraryVideo> {
        val result = ArrayList<LibraryVideo>()
        val seenPaths = HashSet<String>()
        var skippedByLimit = false
        var droppedUnplayable = 0

        for (root in roots) {
            if (result.size >= MAX_FILES) {
                skippedByLimit = true
                break
            }
            if (!root.isDirectory || !root.canRead()) continue
            // 显式栈而不是递归/`walkTopDown`：目录深度不可预期，且要能在下钻前剪枝
            val pending = ArrayDeque<File>()
            pending.addLast(root)
            while (pending.isNotEmpty()) {
                val dir = pending.removeLast()
                val children = runCatching { dir.listFiles() }.getOrNull() ?: continue
                val containsNoMedia = children.any { it.isFile && it.name == ".nomedia" }
                for (child in children) {
                    if (result.size >= MAX_FILES) {
                        skippedByLimit = true
                        break
                    }
                    if (child.isDirectory) {
                        if (AllFilesScanPolicy.shouldSkipSystemPath(child.absolutePath)) continue
                        if (AllFilesScanPolicy.shouldSkipDirectory(child.name, false, ignoreNoMedia, indexHidden)) continue
                        // 子目录自己的 .nomedia 在它被当作 dir 处理时各自判（见上面的 containsNoMedia 同款逻辑）
                        if (ignoreNoMedia && File(child, ".nomedia").exists()) continue
                        pending.addLast(child)
                    } else {
                        val name = child.name
                        // 文件名以 `.` 开头视为隐藏文件（AOSP `isFileHidden` 同款）
                        if (!indexHidden && name.startsWith(".")) continue
                        // 视频准入（回收站残留 / 已知容器 / `.ts` 家族内容复核）统一在 VideoAdmission 判定，
                        // 规则只此一处（评审候选 8）。
                        if (!VideoAdmission.admits(name, child.absolutePath)) continue
                        // 内容复核：扩展名像视频、但容器损坏或没有视频轨的文件不进库
                        // （用户 2026-12-12 报：这类文件在库里点开不能播、媒体信息也读不到）。
                        if (!isPlayable(child)) {
                            droppedUnplayable++
                            continue
                        }
                        val path = child.absolutePath
                        if (!seenPaths.add(path)) continue
                        result += rowFor(child, path, root)
                    }
                }
            }
        }

        if (skippedByLimit) {
            RuntimeLog.log("lib:scan limit=$MAX_FILES reached（目录树过大，先给出前 $MAX_FILES 条）")
        }
        if (droppedUnplayable > 0) {
            RuntimeLog.log("lib:scan dropped=$droppedUnplayable（扩展名像视频但读不出视频轨）")
        }
        return result
    }

    /**
     * 设备上可遍历的卷根。
     *
     * API 30+ 走 `StorageManager.storageVolumes`（含 SD 卡）；API 29 用应用外部目录往上推四级
     * （`…/Android/data/<pkg>/files` → 卷根），这样可插拔卷也能被覆盖到。
     */
    fun deviceRoots(context: Context): List<File> {
        val roots = LinkedHashSet<File>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val manager = context.getSystemService(StorageManager::class.java)
            manager?.storageVolumes?.forEach { volume ->
                runCatching { volume.directory }.getOrNull()?.let { roots += it }
            }
        }
        @Suppress("DEPRECATION")
        Environment.getExternalStorageDirectory()?.let { roots += it }
        context.getExternalFilesDirs(null).forEach { dir ->
            var cursor: File? = dir
            repeat(4) { cursor = cursor?.parentFile }
            cursor?.let { roots += it }
        }
        return roots.filter { it.isDirectory && it.canRead() && !AllFilesScanPolicy.shouldSkipSystemPath(it.absolutePath) }
    }

    /** 设备扫描（调用方须先确认 [AllFilesAccess.isGranted]）。 */
    fun scan(
        context: Context,
        ignoreNoMedia: Boolean = false,
        indexHidden: Boolean = true,
    ): List<LibraryVideo> {
        val startedAt = System.currentTimeMillis()
        val roots = deviceRoots(context)
        val rows = runCatching { scanRoots(roots, ignoreNoMedia, indexHidden) }
            .onFailure { Log.w("VolumeScanner", "scan failed", it) }
            .getOrDefault(emptyList())
        RuntimeLog.log(
            "lib:scan roots=${roots.size} rows=${rows.size} " +
                "ignoreNoMedia=$ignoreNoMedia indexHidden=$indexHidden " +
                "cost=${System.currentTimeMillis() - startedAt}ms",
        )
        return rows
    }

    /**
     * 一行文件系统结果。
     *
     * - `id` 用**路径哈希**（非负）：文件系统里没有 MediaStore 那种稳定行号，而 `id` 只用于列表键与
     *   去重哨兵，路径相同即同一行 —— 这正是我们要的语义（同一文件不要出现两次）。
     * - `durationMs = 0`：不为了一个时长读数去跑 `MediaMetadataRetriever`（每个文件几百毫秒）。
     *   `0` 在界面上的呈现是「不显示时长角标」，比编一个值诚实。
     */
    private fun rowFor(file: File, path: String, root: File): LibraryVideo {
        // 分组键必须与 MediaStore 的 `RELATIVE_PATH` **同形态**（相对路径，空串 = 存储根）：
        // 用绝对父目录会让同一个文件夹在「文件夹模式」里分裂成两行（`Movies` 与
        // `/storage/emulated/0/Movies`），而这两行其实是同一批文件。
        // 不能写 `substringBeforeLast('/')`：卷根下的文件算出来的相对路径里没有斜杠，
        // 那个调用会**原样返回文件名**（把文件当成自己的文件夹）。自己取目录部分。
        val relative = path.removePrefix(root.absolutePath).trimStart('/')
        val lastSlash = relative.lastIndexOf('/')
        val folderPath = if (lastSlash >= 0) relative.substring(0, lastSlash) else ""
        return LibraryVideo(
            id = abs(path.hashCode()).toLong(),
            uri = Uri.fromFile(file),
            displayName = file.name,
            durationMs = 0L,
            sizeBytes = file.length(),
            dateModifiedMs = file.lastModified(),
            folderPath = folderPath,
            width = 0,
            height = 0,
            fromHiddenDir = LibraryFolderPath.isHidden(folderPath, file.name),
            filePath = path,
        )
    }
}
