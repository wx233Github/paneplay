package com.guanlan.compare.session

import java.util.Base64

/**
 * 最近播放的一个视频（**不是会话**，会话走 [ComparisonSession]）。
 *
 * 只存「回放这个视频需要的最小信息」：URI + 展示名 + 时间与时长 + 上次位置。
 * 不复制视频文件、不缓存缩略图 —— 与 [ComparisonSession] 同一纪律。
 *
 * [positionMs] 供列表缩略图底部的进度细条用（未播放过 = -1，界面上不画条）。
 * [sizeBytes] 供播放列表第二行写文件体积（0 = 未知，界面整段不画）：
 * 老记录没有这一位，读出来是 0，等这支下次被播放时由 `LibraryVideo.sizeBytes` 补上。
 */
data class RecentVideo(
    val uri: String,
    val displayName: String,
    val lastPlayedAtMs: Long,
    val durationMs: Long = 0L,
    val positionMs: Long = -1L,
    val sizeBytes: Long = 0L,
)

/**
 * 最近播放列表的纯逻辑（不碰 `SharedPreferences`），门 `RecentVideoTest` 直接判。
 *
 * 上限 [LIMIT]：最近播放是**入口**不是资料库，条数只要够「一眼够点」即可。
 * 与 `SessionLibrary` 刻意不同（后者不截断，因为会话是用户自己攒的项目列表）。
 */
object RecentVideoLibrary {
    const val LIMIT = 30

    /**
     * 记一条播放：同 URI 去重（旧的被新记录取代，`positionMs` 随之更新），按时间倒序，超限截断。
     *
     * 去重键用 URI 而不是 id：`RecentVideo` 可能来自视频库（MediaStore）也可能来自 SAF 导入，
     * 后者的 `_ID` 无意义，URI 是两者唯一的公共身份。
     */
    fun upsert(existing: List<RecentVideo>, video: RecentVideo): List<RecentVideo> =
        (listOf(video) + existing.filterNot { it.uri == video.uri })
            .sortedByDescending { it.lastPlayedAtMs }
            .take(LIMIT)

    fun remove(existing: List<RecentVideo>, uri: String): List<RecentVideo> =
        existing.filterNot { it.uri == uri }
}

/**
 * 单条最近播放记录的编解码。
 *
 * 形态照 [ComparisonSessionCodec]：`|` 分隔 + 字符串字段 Base64。
 * **追加式演进**：新字段一律追加末尾，读取侧按 `getOrNull` 兜底，中间插字段会让已存记录整体错位。
 */
object RecentVideoCodec {
    fun encode(video: RecentVideo): String = listOf(
        video.uri.encodeField(),
        video.displayName.encodeField(),
        video.lastPlayedAtMs.toString(),
        video.durationMs.toString(),
        // 追加（第 5 位）：老记录读不到 → 回落 -1（无进度条）
        video.positionMs.toString(),
        // 追加（第 6 位）：老记录读不到 → 回落 0（播放列表第二行不写体积那一段）
        video.sizeBytes.toString(),
    ).joinToString("|")

    /** 坏数据返回 null 由调用方丢弃（与 `ComparisonSessionStore.loadAll` 同一处理）。 */
    fun decode(raw: String): RecentVideo? {
        val parts = raw.split("|")
        if (parts.size < 4) return null
        return runCatching {
            RecentVideo(
                uri = parts[0].decodeField(),
                displayName = parts[1].decodeField(),
                lastPlayedAtMs = parts[2].toLong(),
                durationMs = parts[3].toLongOrNull() ?: 0L,
                positionMs = parts.getOrNull(4)?.toLongOrNull() ?: -1L,
                sizeBytes = parts.getOrNull(5)?.toLongOrNull() ?: 0L,
            )
        }.getOrNull()
    }

    private fun String.encodeField(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(toByteArray())
    private fun String.decodeField(): String = String(Base64.getUrlDecoder().decode(this))
}
