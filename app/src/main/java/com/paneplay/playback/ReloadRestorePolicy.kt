package com.paneplay.playback

/**
 * 「重新加载该路」后等就绪再回写位置的判定（从 MainActivity 抽出以便离线单测）。
 *
 * 背景：`reloadSource` 只做 stop/setMediaItem/prepare，**不记账位置**。播放器回到 0 后，
 * 参考路会因「逻辑位置 = 参考路位置」把整条时间轴拖回 0（表现为从头播放），
 * 非参考路会被纠偏按逻辑轴 reseek 拉回（表现为长时间缓冲）。两者同一根因。
 */
object ReloadRestorePolicy {
    /** 等该路 READY 的窗口：大文件 prepare 慢，5s 不够（见 restorePositionAfterReload 同源结论）。 */
    const val TIMEOUT_MS = 10_000L

    /** 轮询间隔（与 restorePositionAfterReload 一致）。 */
    const val POLL_MS = 50L

    /**
     * 重建播放器后等**全部**路就绪的窗口：比 [TIMEOUT_MS] 宽，因为恢复轮询与媒体准备是并发任务，
     * 1204 日志实锤大文件 prepare 超 5s、旧窗口到点作废 → 从 0 起播。
     */
    const val TIMEOUT_ALL_MS = 15_000L

    /** 目标位置：负数与超长都夹到合法区间；时长为 0（未知）时不夹上界。 */
    fun targetPositionMs(resumeAtMs: Long, durationMs: Long): Long {
        val base = resumeAtMs.coerceAtLeast(0L)
        return if (durationMs > 0L) base.coerceAtMost(durationMs) else base
    }

    /**
     * 是否已经在窗口内等到就绪。`readiness` 为本路当前状态枚举（用 Player.STATE_* 的整数值，
     * 避免测试依赖 media3 的 Player 常量）。
     */
    fun shouldRestore(playbackState: Int, elapsedMs: Long, readyState: Int = 4, timeoutMs: Long = TIMEOUT_MS): Boolean =
        playbackState == readyState && elapsedMs <= timeoutMs
}

/**
 * `setMediaItem` 时的**起播位置**（ms）——把「先从头播再跳一下」消掉。
 *
 * 背景：`setMediaItem(uri)` 的起点恒为 0，只能等 prepare 完成后再 `seekTo` 追回去，
 * 用户看到的就是先从头开始、随后跳一下。media3 另有
 * `setMediaItem(item, startPositionMs)`（`media3-common` 1.8.1 字节码确认存在），
 * 起点在 prepare 时即定好，这段跳变不存在。
 */
object StartPositionPolicy {
    /**
     * @param logicalPos      逻辑时间轴位置
     * @param offsetMs        该路偏移
     * @param detachedPosMs   该路若已独立，用它自己的位置；null 表示未独立
     * @return 起播位置（非负）。时长未知时不做上界夹取（播放器自己会夹到片长）
     */
    fun resolve(logicalPos: Long, offsetMs: Long, detachedPosMs: Long?): Long {
        if (detachedPosMs != null) return detachedPosMs.coerceAtLeast(0L)
        return LogicalTime.playerPosition(logicalPos, offsetMs, 0L)
    }
}
