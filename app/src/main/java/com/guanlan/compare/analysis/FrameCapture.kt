package com.guanlan.compare.analysis

/**
 * 毫秒 → `MediaMetadataRetriever` 需要的微秒换算（唯一实现）。
 *
 * 原先这里还有「保存参考帧到相册」（`saveReferenceFrame`）——该项导出已于 2026-10-01 移除，
 * 观察证据只剩复合 PNG 一条出口（记录见 `docs/design-log.md`）。
 */
object FrameCapture {
    fun timestampUs(positionMs: Long): Long = positionMs.coerceAtLeast(0L) * 1_000L
}
