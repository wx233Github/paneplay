package com.guanlan.compare.media.thumb

/**
 * 缩略图取帧策略：固定取「视频时长 × 50%」处的一帧，内置避黑自愈。
 *
 * 为什么只留这一档（2026-11-18 用户定案）：三档里只有「某位置的帧」能同时满足
 * 「同片 1080p/2k/4k 出图一致」（固定时间点、与分辨率无关）与「不拿片头黑场当封面」
 * （比首帧更有代表性），也正是 Only Player 的开箱默认。三选一与帧位置滑块一并删掉，
 * 策略写死在这里，不再有持久化与设置界面。
 *
 * 避黑自愈：先取 50% 处那一帧；若判为近黑（[ThumbnailFrameSelection.BLACK_LUMINANCE_THRESHOLD]），
 * 再顺延候选时间点扫描，取第一个够亮的帧（亮度选帧见 [ThumbnailFrameSelection.selectFrameIndex]）。
 * 因此这里的候选序列 = [50% 处] + 兜底扫描点，而**不是**单个点 —— 单点时若该处恰是黑场就无解。
 *
 * 只在能按任意时间戳取帧的档（`MediaMetadataRetriever` / FFmpeg `MediaInfo`）生效；不能 seek 的
 * `:thumb` 抓帧档（时长常未知的 MPEG-TS）只能自然播放采样 —— 这是设备事实，不在此处糊弄。
 */
object ThumbnailFramePolicy {
    /** 固定取帧位置：时长的一半（与 Only Player 默认一致）。 */
    const val POSITION_RATIO: Float = 0.5f

    /** 时长未知时的兜底候选点（沿用既有亮度扫描口径）。 */
    private val FALLBACK_SCAN: List<Long> = ThumbnailFrameSelection.candidateTimestampsMs()

    /**
     * 目标时间戳序列（毫秒）：时长已知则「50% 处」打头、随后接兜底扫描点（避黑自愈）；
     * 时长未知（≤0，常见于 MPEG-TS）时只给兜底扫描点。
     */
    fun targetTimestampsMs(durationMs: Long): List<Long> =
        if (durationMs > 0L) {
            listOf((durationMs * POSITION_RATIO).toLong()) + FALLBACK_SCAN
        } else {
            FALLBACK_SCAN
        }
}
