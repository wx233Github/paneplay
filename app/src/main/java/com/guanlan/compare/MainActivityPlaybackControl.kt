package com.guanlan.compare

import android.os.SystemClock
import androidx.media3.common.Player
import com.guanlan.compare.playback.PlaybackAction

/**
 * MainActivity 的播放控制与会话播放态派生职责（原 MainActivity.kt 内的成员函数，逐字搬迁）：
 * 工具栏「播放/暂停全部」、手势/单格「只作用同步集合」、起播就绪判定、
 * 转圈可见性与解码上下文读数。
 *
 * 位置轮询、缓冲与换源仍在 MainActivity（被源码门钉住）。
 * 状态所有权仍在 MainActivity：这里只放行为，字段与状态机不搬家。
 */

internal fun MainActivity.togglePlayback() {
    if (mediaPreparationPending) {
        statusMessage = "视频仍在准备，请稍候"
        return
    }
    val shouldPlay = !anySourcePlayingState
    isPlaying = shouldPlay
    if (!shouldPlay) {
        playCommandIssued = false
        // 工具栏按钮文案是「暂停全部」：含独立路。单路入口（双击中央/该格播放键）
        // 走 toggleSyncPlayback（只作用同步集合），两者语义不同，不要合并。
        coordinator.pauseAll()
    } else {
        val activeRange = activePlayers
        val allEnded = activeRange.isNotEmpty() && activeRange.all { it.playbackState == Player.STATE_ENDED }
        logicalPositionMs = if (allEnded) 0L else PlaybackAction.playPosition(logicalPositionMs, durationMs)
        if (allEnded) {
            // 全部播完后重播：ENDED 路的 readyStates 已被置 false（READY 才为 true），
            // allActiveSourcesReady() 恒 false，直接 playAt 会死锁在「等待准备」——
            // 改走 seek 链：seekTo 让 ENDED 路离开 ENDED，READY 后统一恢复播放
            playCommandIssued = false
            seek(0L)
        } else if (activeRange.any { it.playbackState == Player.STATE_ENDED } && allSourcesAsync) {
            // 异步档部分路已播完 + 按全局播放：ENDED 路各自回 0 重播，未完的照常续播。
            // 同步档不走此分支（短路等全局播完的语义不变，点短路画面可单独重看）
            val now = SystemClock.elapsedRealtime()
            playCommandIssued = true
            // 身份号取自 activeIdentities（活跃序号≠身份，隐藏中间一路后会错位）
            activeRange.zip(activeIdentities).forEach { (p, identity) ->
                val sid = "video-$identity"
                if (p.playbackState == Player.STATE_ENDED) coordinator.replaySource(sid, now)
                else if (!p.isPlaying) p.play()
            }
        } else if (allActiveSourcesReady()) {
            playCommandIssued = true
            // 与上面 pauseAll 对称：工具栏起播含独立路（「播放全部」）
            coordinator.playAt(logicalPositionMs, SystemClock.elapsedRealtime())
        } else {
            statusMessage = "等待所有视频准备完成"
        }
    }
}

/**
 * 用户手势/单格按钮的全局播放暂停：**只作用同步集合**，独立路不受影响。
 *
 * 与工具栏 [togglePlayback] 的区别（用户报障「同步档双击传导到独立视频」）：
 *  · 工具栏按钮文案是「播放全部/暂停全部」→ [togglePlayback]，含独立路；
 *  · 双击画面中央 / 单格播放键是**对这一格的动作** → 本方法，独立路各有自己的播放态。
 *
 * 长按变速早已收进同步集合（setSyncSpeedsTo），播放/暂停不收就会仍呈传导。
 */
internal fun MainActivity.toggleSyncPlayback() {
    if (mediaPreparationPending) {
        statusMessage = "视频仍在准备，请稍候"
        return
    }
    val shouldPlay = !coordinator.anySyncSourcePlaying()
    isPlaying = shouldPlay
    if (!shouldPlay) {
        playCommandIssued = false
        coordinator.pauseSync()
    } else {
        val activeRange = activePlayers
        val allEnded = activeRange.isNotEmpty() && activeRange.all { it.playbackState == Player.STATE_ENDED }
        if (allEnded) {
            playCommandIssued = false
            seek(0L)
        } else if (allActiveSourcesReady()) {
            playCommandIssued = true
            coordinator.playAtSync(logicalPositionMs, SystemClock.elapsedRealtime())
        } else {
            statusMessage = "等待所有视频准备完成"
        }
    }
}

internal fun MainActivity.allActiveSourcesReady(): Boolean =
    com.guanlan.compare.playback.PlaybackStartPolicy.canStart(readySourcesRequiredForPlay, readyStates)

/** 解码上下文：从最近一次遥测快照取解码器/硬软解/渲染fps/丢失帧 —— buffer/heartbeat 诊断共用 */
internal fun MainActivity.decCtx(sourceId: String): String {
    val t = playbackTelemetry[sourceId]
    // 只取最后一段的话所有解码器都显示成 "decoder"，等于没记：
    // 去掉末尾的 .decoder/.secure，保留能区分的实现前缀（c2.qti.hevc / OMX.qcom.video.decoder.avc）
    val dec = t?.decoderName
        ?.removeSuffix(".secure")
        ?.removeSuffix(".decoder")
        ?.takeLast(28)
        ?: "-"
    val hw = when (t?.isHardwareDecoder) { true -> "硬"; false -> "软"; else -> "-" }
    val fps = t?.renderedFps?.let { "%.0f".format(it) } ?: "-"
    val lost = t?.let { it.droppedFrames + it.skippedFrames } ?: -1L
    return "dec=$dec hw=$hw fps=$fps lost=$lost"
}

/** 转圈可见性 = 播放意图 && 非 seek（含轻量步进收敛窗）——与 BufferingIndicatorPolicy 同源 */
internal fun MainActivity.spinnerVisible(): Boolean {
    val seekActive = isSeeking ||
        SystemClock.elapsedRealtime() - lastStepSeekAtMs < StepSeekConvergeWindowMs
    return isPlaying && !seekActive
}
