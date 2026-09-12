package com.example.videocompare.playback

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
