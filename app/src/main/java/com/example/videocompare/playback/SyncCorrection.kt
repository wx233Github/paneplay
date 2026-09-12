package com.example.videocompare.playback

sealed interface SyncCorrection {
    data object None : SyncCorrection
    data class Speed(val value: Float) : SyncCorrection
    data object Reseek : SyncCorrection

    companion object {
        /**
         * 分级纠偏：<20ms 忽略；20~250ms 速度微调（渐进漂移用速度追，避免频繁 reseek 触发
         * 缓冲造成“播放-加载”循环和画面跳动）；>250ms 才 reseek（严重不同步，如 seek 后未对齐）。
         */
        fun forDrift(driftMs: Long): SyncCorrection = when {
            // 死区 20→60ms。20ms 太窄：正常播放中两路解码节奏差异实测稳定落在 20~60ms
            // （日志 skips 以 8~20 次/秒持续增长），漂移反复跨过阈值 → 速度在 1.0↔0.97
            // 之间来回改，而每次改速都要排空音频管线 → 可听到的破音。
            // 60ms 在 120Hz 屏上是 7 帧以内，主观不可辨；速度微调的追赶因此更少被打断。
            kotlin.math.abs(driftMs) < 60L -> None
            kotlin.math.abs(driftMs) > 250L -> Reseek
            driftMs > 0L -> Speed(0.97f)
            else -> Speed(1.03f)
        }
    }
}
