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
            kotlin.math.abs(driftMs) < 20L -> None
            kotlin.math.abs(driftMs) > 250L -> Reseek
            driftMs > 0L -> Speed(0.97f)
            else -> Speed(1.03f)
        }
    }
}
