package com.guanlan.compare.media.library

import android.content.Context
import android.net.Uri
import com.guanlan.compare.diagnostics.RuntimeLog
import java.io.File
import java.util.Base64

/**
 * 视频库**上一次查询结果**的落盘缓存（冷启动播种用）。
 *
 * 为什么需要：宿主每次冷启动都现场查一遍 `MediaStore`，查询跨帧返回，于是列表位置先渲染一帧
 * **空态**（「还没有找到视频」）再变出内容 —— 真机观感是「进 App 先闪一下空态」。
 * 参考实现（marlboro-advance/mpvEx 的 `VideoListViewModel` 用 `initialEntry?.videos` 播种、
 * Kindness-Kismet/only_player 以 Room 为列表真源）都是**先把上次的结果画出来**，
 * 所以它们的加载态只在首次安装时出现。
 *
 * 这里就补这一环：把上次的结果落盘，冷启动时**同步**读回来喂给 [LibraryVideo] 列表，
 * 查询回来后再覆盖（时序见宿主 `MainActivity.refreshLibrary`）。
 *
 * **为什么用私有文件而不是 `SharedPreferences`**（与 `RecentVideoStore`/`ComparisonSessionStore`
 * 的载体不同）：那两份是「用户攒的小列表」（会话几十条、最近播放上限 30），而视频库在拿到
 * 「所有文件访问」后会走 `VolumeScanner`（`MAX_FILES = 20_000`）。prefs 的首次访问要**在调用线程上
 * 解析整份 XML**，而这恰恰发生在启动最敏感的路径上 —— 用文件平铺一行一条，读取量由
 * [LibraryVideoCachePolicy.LIMIT] 封顶（上界估算约 240KB，非实测）。
 * 编解码仍是同一套纪律：`|` 分隔 + 字符串字段 Base64、**只追加不改位**、坏行丢弃。
 */
class LibraryVideoCache(context: Context) {
    private val file = File(context.filesDir, FILE_NAME)

    /**
     * 读回上次的结果。**同步读**（调用点是启动时的首帧播种，异步就又要闪一帧空态了）。
     * 文件不存在、读失败、整行解不开都只是返回更少的条目，绝不抛。
     */
    fun load(): List<LibraryVideo> = runCatching {
        if (!file.exists()) return emptyList()
        file.useLines { lines -> lines.mapNotNull(LibraryVideoCodec::decode).toList() }
    }.getOrElse {
        RuntimeLog.log("lib:cache-load-fail ex=${it.javaClass.simpleName}")
        emptyList()
    }

    /** 覆盖写。调用点必须是 IO 线程（几万条时这不是一帧能干完的活）。 */
    fun save(videos: List<LibraryVideo>) {
        val kept = LibraryVideoCachePolicy.cap(videos)
        runCatching {
            val tmp = File(file.parentFile, "$FILE_NAME.tmp")
            tmp.writeText(kept.joinToString("\n", transform = LibraryVideoCodec::encode))
            // 先写临时文件再改名：写到一半被杀进程时，留下的是上一次的完整缓存而不是半截
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
        }.onFailure { RuntimeLog.log("lib:cache-save-fail ex=${it.javaClass.simpleName}") }
    }

    /**
     * 丢弃缓存。
     *
     * **生产代码目前不调它**，是刻意的：缓存只有在**已授权**时才被渲染（界面先判
     * `permissionGranted`，未授权时那一路显示授权引导而不是列表），所以「撤销授权」既不会泄漏
     * 已删除的视频、也不该顺手清掉 —— 清了反而丢掉「用户重新授权后仍可直接播种」的那份。
     * 真正的失效靠 [save] 覆盖（每次查询成功都会整份重写）。
     *
     * 它的用途有两个：门之间的状态隔离（`LibraryVideoCacheTest` 的 `@Before`），
     * 以及将来真出现「必须立即失效」的场景时的唯一出口。
     */
    fun clear() {
        runCatching { file.delete() }
    }

    private companion object {
        /** 与 prefs 版无关：私有文件独立命名，不与 `recent_videos`/`comparison_sessions` 混淆。 */
        const val FILE_NAME = "library_videos.cache"
    }
}

/**
 * 缓存条数的封顶规则。**纯函数**，门 `LibraryVideoCacheTest` 直接判。
 *
 * 为什么要封顶：`VolumeScanner.MAX_FILES` 是 20 000，全量落盘是 MB 量级 —— 而这份缓存的读取
 * 发生在 **`onCreate` 主线程**（见 [LibraryVideoCache.load] 的说明：播种必须同步，否则首帧仍是空表）。
 * 取**最近修改的 [LIMIT] 条**：列表本来就由界面按用户选的排序重排，少的是尾巴，
 * 而尾巴在任何排序下都不是用户第一眼要找的东西。
 *
 * 量级说明（**都是估算，不是实测**）：按每行约 120 字节记，[LIMIT] 条的文件上界约 240KB；
 * 该量级的同步读是否真落在可接受范围，由真机清单的「冷启动耗时」一条确认。
 */
object LibraryVideoCachePolicy {
    const val LIMIT = 2_000

    fun cap(videos: List<LibraryVideo>): List<LibraryVideo> =
        if (videos.size <= LIMIT) videos else videos.sortedByDescending { it.dateModifiedMs }.take(LIMIT)
}

/**
 * 单条 [LibraryVideo] 的编解码。
 *
 * 形态照 `RecentVideoCodec`：`|` 分隔 + 字符串字段 Base64（Base64 的 URL 变体不含 `|` 与换行，
 * 所以一条就是一行）。**追加式演进**：新字段一律追加末尾，读取侧按 `getOrNull` 兜底，
 * 中间插字段会让已存记录整体错位。
 */
object LibraryVideoCodec {
    fun encode(video: LibraryVideo): String = listOf(
        video.id.toString(),
        video.uri.toString().encodeField(),
        video.displayName.encodeField(),
        video.durationMs.toString(),
        video.sizeBytes.toString(),
        video.dateModifiedMs.toString(),
        video.folderPath.encodeField(),
        video.width.toString(),
        video.height.toString(),
        // 布尔用 "1"/""，老记录读不到时按 false 处理
        if (video.fromHiddenDir) "1" else "",
        (video.filePath ?: "").encodeField(),
    ).joinToString("|")

    /** 坏数据返回 null 由调用方丢弃（与 `ComparisonSessionStore.loadAll` 同一处理）。 */
    fun decode(raw: String): LibraryVideo? {
        val parts = raw.split("|")
        if (parts.size < 10) return null
        return runCatching {
            LibraryVideo(
                id = parts[0].toLong(),
                uri = Uri.parse(parts[1].decodeField()),
                displayName = parts[2].decodeField(),
                durationMs = parts[3].toLongOrNull() ?: 0L,
                sizeBytes = parts[4].toLongOrNull() ?: 0L,
                dateModifiedMs = parts[5].toLongOrNull() ?: 0L,
                folderPath = parts[6].decodeField(),
                width = parts[7].toIntOrNull() ?: 0,
                height = parts[8].toIntOrNull() ?: 0,
                fromHiddenDir = parts[9] == "1",
                // 追加（第 11 位）：老记录读不到 → 回落 null（只影响合流去重，不影响展示）
                filePath = parts.getOrNull(10)?.decodeField()?.ifEmpty { null },
            )
        }.getOrNull()
    }

    private fun String.encodeField(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(toByteArray())
    private fun String.decodeField(): String = String(Base64.getUrlDecoder().decode(this))
}
