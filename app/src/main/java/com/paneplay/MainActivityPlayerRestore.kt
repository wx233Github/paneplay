package com.paneplay

import android.os.SystemClock
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.Player
import com.paneplay.diagnostics.RuntimeLog
import com.paneplay.playback.ReferenceTimeline
import com.paneplay.playback.ReloadRestorePolicy
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * MainActivity 的播放器重载恢复职责（原 MainActivity.kt 内的成员函数，逐字搬迁）：
 * 起播位置算式、独立路位置快照、重载后每路观察状态恢复、等 READY 后 seek 回原位置。
 *
 * 播放器本身的构建与重建仍在 MainActivity（被源码门与文档校验脚本钉住）。
 * 状态所有权仍在 MainActivity：这里只放行为，字段与状态机不搬家。
 */

/**
 * 从 setMediaItem 到真正 READY 之间的**起播位置**（ms）。
 *
 * 为什么需要它：`setMediaItem(uri)` 的起点恒为 0，只能靠 prepare 完成后再 `seekTo`
 * 追回去——用户看到的就是「先从头开始再跳一下」。media3 提供了
 * `setMediaItem(item, startPositionMs)`，起点在 prepare 时就定好，这段跳变不存在。
 *
 * 逻辑位 + 该路偏移即目标（与 `LogicalTime.playerPosition` 同一算式）；
 * duration 未知时传 0 让它不做上界夹取（播放器自己会夹到片长）。
 */
internal fun MainActivity.startPositionFor(index: Int, logicalPos: Long, detached: Map<String, Long>): Long {
    val sourceId = "video-$index"
    return com.paneplay.playback.StartPositionPolicy.resolve(
        logicalPos,
        offsetsMs[sourceId] ?: 0L,
        detached[sourceId],
    )
}

/** 当前各独立路的位置快照（恢复/重建链路共用同一算式）。 */
internal fun MainActivity.builtDetachedPositions(): Map<String, Long> = selectedUris.indices
    .map { "video-$it" }
    .filter { coordinator.isSourceDetached(it) }
    .associateWith { coordinator.sourcePositionMs(it) }

/** 播放器重建后恢复每路观察状态：偏移、速度、音量、静音与 detached 脱同步标记。 */
internal fun MainActivity.restorePerSourcePlaybackState(detachedPositions: Map<String, Long> = emptyMap()) {
    offsetsMs.forEach { (sourceId, offset) -> coordinator.setOffset(sourceId, offset) }
    coordinator.setPlaybackSpeed(playbackSpeed)
    coordinator.setMuted(isMuted)
    coordinator.setAudioVolume(ReferenceTimeline.playerVolume(audioVolumePercent.toInt()))
    sourceSpeeds.forEach { (sourceId, speed) -> coordinator.setSourcePlaybackSpeed(sourceId, speed) }
    sourceVolumes.forEach { (sourceId, percent) -> coordinator.setSourceVolume(sourceId, percent / 100f) }
    sourceMutedSources.forEach { (sourceId, muted) -> coordinator.setSourceMuted(sourceId, muted) }
    // detached 路先脱同步（避免对齐窗口内被拉回逻辑位置），位置等全部 READY 后再恢复
    detachedPositions.keys.forEach { coordinator.markSourceDetached(it) }
}

/** 播放器重建后等所有路 READY，再 seek 回原位置；后续统一恢复由位置循环接管。 */
internal fun MainActivity.restorePositionAfterReload(positionMs: Long, detachedPositions: Map<String, Long> = emptyMap()) {
    if (selectedUris.isEmpty()) return
    // 快速连续重建（解码切换/换源）时，旧轮询任务会把旧位置写入新播放器
    restorePositionJob?.cancel()
    restorePositionJob = lifecycleScope.launch {
        // 窗口见 ReloadRestorePolicy.TIMEOUT_ALL_MS（15s）：restoreSession 的恢复轮询与媒体准备
        // 是并发任务，大文件 prepare 超 5s 时旧窗口到点作废（1204 日志实锤：从未落位、从 0 起播）
        val startedAt = SystemClock.elapsedRealtime()
        val readyState = 4 // Player.STATE_READY
        while (SystemClock.elapsedRealtime() - startedAt <= ReloadRestorePolicy.TIMEOUT_ALL_MS) {
            val allReady = activePlayers.all { it.playbackState == Player.STATE_READY }
            if (ReloadRestorePolicy.shouldRestore(
                    if (allReady) readyState else -1,
                    SystemClock.elapsedRealtime() - startedAt,
                    readyState = readyState,
                    timeoutMs = ReloadRestorePolicy.TIMEOUT_ALL_MS,
                )
            ) {
                RuntimeLog.log("resume:seekTo pos=$positionMs detached=${detachedPositions.keys}")
                // 独立路并入对齐链路：先登记落位目标，随下面 seekTo 同一拍派发。
                // 旁路直接 seek 会让独立路比同步路晚 601ms 出画面（11:49 日志实锤）
                coordinator.queueDetachedPositions(detachedPositions, nowMs = SystemClock.elapsedRealtime())
                coordinator.seekTo(positionMs, resume = isPlaying, nowMs = SystemClock.elapsedRealtime())
                // 恢复定位落位完成：之后 saveSession 写真实位置
                resumeStoredPositions = null
                resumeStoredDetached = null
                return@launch
            }
            delay(ReloadRestorePolicy.POLL_MS)
        }
        // 超时未落位：清掉暂存，否则之后所有 saveSession 都把这份过期快照写进磁盘。
        // 真落位失败才少见（15s 窗口）：日志留证，下次日志直接判定卡在哪
        RuntimeLog.log(
            "resume:timeout pos=$positionMs states=${activePlayers.map { it.playbackState }}",
        )
        resumeStoredPositions = null
        resumeStoredDetached = null
    }
}
