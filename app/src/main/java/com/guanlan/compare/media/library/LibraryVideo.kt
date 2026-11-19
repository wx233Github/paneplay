package com.guanlan.compare.media.library

import android.net.Uri

/**
 * 视频库列表项：**一行 = 设备上的一个视频文件**（不是会话）。
 *
 * 字段全部来自一次 `MediaStore` 游标（`docs/rules-playback.md` 的「数据与实现纪律」要求列表页
 * 不得逐项跑 `MediaExtractor`）：时长/体积/日期/宽高都是系统已索引值，读它们零解码开销。
 *
 * **唯一例外是 [frameRate]**：系统索引里通常没有，只在用户打开「帧率」显示项时由**可见行**懒读一次
 * （判据与挡法见该字段的 KDoc）。其余字段仍必须来自游标。
 */
data class LibraryVideo(
    /** `MediaStore.Files` 的 `_ID`。两个查询同源同 ID 空间，故可用它去重。 */
    val id: Long,
    val uri: Uri,
    val displayName: String,
    /** 时长（毫秒）；系统读不出时为 0 */
    val durationMs: Long,
    val sizeBytes: Long,
    /** `DATE_MODIFIED`（毫秒） */
    val dateModifiedMs: Long,
    /**
     * 分组键：优先取 `RELATIVE_PATH`（去掉首尾斜杠的相对路径，如 `Movies/子目录`），
     * 取不到时回落**绝对**父目录（以 `/` 开头）。空串 = 存储根目录。
     *
     * 两种形态靠「是否以 `/` 开头」区分，不会互相碰撞。
     */
    val folderPath: String,
    val width: Int,
    val height: Int,
    /** 该行来自隐藏目录或隐藏文件名（仅在「隐藏文件/目录」开关打开时可能出现） */
    val fromHiddenDir: Boolean = false,
    /**
     * 绝对路径（`File.absolutePath`；MediaStore 行取 `_data`，取不到时为 null）。
     *
     * 唯一用途是**合流去重**：文件系统扫描与 MediaStore 会命中同一批文件，必须靠路径把它们收成一行
     * （`_ID` 在两个来源里不是同一个空间，不能用来比对）。
     */
    val filePath: String? = null,
    /**
     * 帧率（fps）。`null` = 还不知道。
     *
     * 两个来源（决策与代价见 `docs/design-log.md` 的「帧率」条）：
     * ① 查询时白拿 `MediaStore.MediaColumns.CAPTURE_FRAMERATE`（API 30+）—— 但**通常只有相机录像才有**；
     * ② 取不到时由列表行对**可见行**懒读容器头 `MediaFormat.KEY_FRAME_RATE`（`loadLibraryFrameRate`，
     *    结果进 `LibraryFrameRateCache`，同一 URI 只付一次）。这是「列表页不得逐项跑 `MediaExtractor`」
     *    的**唯一例外**，且只在用户打开「帧率」显示项时发生。
     *
     * 它**不落盘**（不在 `LibraryVideoCodec` 里）：缓存播种那一瞬不显示帧率无妨，查询回来就有；
     * 为一次查询就能补回的字段改缓存格式不划算。
     */
    val frameRate: Float? = null,
) {
    /** 竖屏视频（高 > 宽）：播放页据此决定进竖屏还是横屏，判据只此一处 */
    val isPortrait: Boolean get() = height > width
}

/**
 * 视频库的文件夹聚合项（文件夹模式的行）。
 *
 * [path] 与 [LibraryVideo.folderPath] 同一取值空间，是进入文件夹的唯一标识。
 */
data class LibraryFolder(
    val path: String,
    val name: String,
    val videoCount: Int,
    /** 组内最新一条的 `DATE_MODIFIED`，用于「日期」排序与行内展示 */
    val newestMs: Long,
    /**
     * 组内**合计**体积（`LibraryVideo.sizeBytes` 之和）。
     *
     * 2026-11-17 用户定：文件夹模式的排序按「合计值」比，不按组内某一条的代表值 ——
     * 代表值（最大/最新那条）在界面上看不出来，用户点了「大小」却看到顺序与格子里的数字无关。
     */
    val totalSizeBytes: Long = 0L,
    /**
     * 组内**合计**时长（`LibraryVideo.durationMs` 之和）。
     *
     * 未知时长按 0 计入合计（不跳过）：跳过会让「合计」变成一个界面上无法解释的偏小值。
     */
    val totalDurationMs: Long = 0L,
)

/**
 * 文件夹路径的派生规则。**全部是纯函数**（无 Android 依赖），门 `VideoLibraryQueryTest` 直接判。
 *
 * 为什么把规则收在一处：`RELATIVE_PATH` 与 `_data` 两条来源的形态不同（相对 vs 绝对），
 * 若各调用点自己 `substringBeforeLast('/')`，某个来源为空时就会把整库塌进同一个「根目录」组。
 */
object LibraryFolderPath {
    /** 根目录显示名（`RELATIVE_PATH` 为空 = 文件直接放在存储根下） */
    const val ROOT_NAME = "内部存储"

    /** 由 `RELATIVE_PATH` 与 `_data` 派生分组键；两者都拿不到时返回空串（根目录）。 */
    fun of(relativePath: String?, dataPath: String?): String {
        val relative = relativePath.orEmpty().trim().trim('/')
        if (relative.isNotEmpty()) return relative
        val data = dataPath.orEmpty().trim()
        val slash = data.lastIndexOf('/')
        // 保留开头的 `/`：绝对父目录与相对路径分属两个取值空间，去掉会与「名字字面等于相对路径」撞车
        return if (slash > 0) data.substring(0, slash) else ""
    }

    /** 文件夹显示名 = 末段；空/根目录回落 [ROOT_NAME]。 */
    fun nameOf(folderPath: String): String {
        val trimmed = folderPath.trimEnd('/')
        if (trimmed.isEmpty()) return ROOT_NAME
        return trimmed.substringAfterLast('/').ifEmpty { ROOT_NAME }
    }

    /**
     * 是否属于隐藏项：文件名以 `.` 开头，**或**路径任一段以 `.` 开头。
     *
     * 与 AOSP 扫描器的判定对齐（`FileUtils.isDirectoryHidden` 看目录名首字符、`isFileHidden` 看文件名），
     * 但 `.nomedia` 目录是另一回事 —— 那类目录被 `SKIP_SUBTREE` 完全跳过、系统库里没有任何记录，
     * 任何 API 都取不到（设置项文案必须说明，不得承诺）。
     */
    fun isHidden(folderPath: String, displayName: String): Boolean {
        if (displayName.startsWith(".")) return true
        return folderPath.split('/').any { it.isNotEmpty() && it.startsWith(".") }
    }
}
