package com.example.videocompare.playback

sealed interface SyncCorrection {
    data object None : SyncCorrection
    data class Speed(val value: Float) : SyncCorrection
    data object Reseek : SyncCorrection

    companion object {
        /** 进入速度微调的漂移阈值：超过它才开始追。 */
        const val ENTER_CORRECTION_MS = 60L

        /**
         * 退出速度微调的漂移阈值：必须已经追到这么小才停，**不回落到 ENTER 那条线上**。
         *
         * 单阈值（进=出）必然产生极限环：慢 3% 追到 60ms 以内就停 → 恢复 1.0x → 漂移再
         * 涨过 60ms → 又追。实测 60ms 单阈值仍有 0.25 次/秒的改速（79 秒 20 次），
         * 每次改速都要动音频管线参数（破音来源）。双阈值把「一次漂移一趟」固定成
         * 1 次开 + 1 次关，而不是边界上的反复开关。
         */
        const val EXIT_CORRECTION_MS = 20L

        /** 转入 reseek 的漂移阈值（严重不同步，如 seek 后未对齐）。 */
        const val RESEEK_MS = 250L

        /**
         * 分级纠偏（带滞回）：漂移 >60ms 才开始速度微调，追到 <20ms 才停；
         * >250ms 直接 reseek（避免频繁缓冲造成「播放-加载」循环和画面跳动）。
         *
         * [correcting] 为该路当前是否正处于速度微调态——滞回需要它，否则阈值边界上的
         * 抖动会让速度在 1.0↔0.97 之间反复切换。
         */
        fun forDrift(driftMs: Long, correcting: Boolean = false): SyncCorrection {
            val abs = kotlin.math.abs(driftMs)
            if (abs > RESEEK_MS) return Reseek
            // 已在纠偏：只有追进退出阈值才停，否则保持当前档（符号翻转时跟着换向）
            if (correcting) {
                if (abs <= EXIT_CORRECTION_MS) return None
                return if (driftMs > 0L) Speed(0.97f) else Speed(1.03f)
            }
            if (abs < ENTER_CORRECTION_MS) return None
            return if (driftMs > 0L) Speed(0.97f) else Speed(1.03f)
        }
    }
}
