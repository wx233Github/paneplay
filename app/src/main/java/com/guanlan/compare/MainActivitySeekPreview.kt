package com.guanlan.compare

import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.lifecycleScope
import com.guanlan.compare.analysis.SeekPreviewExtractor
import com.guanlan.compare.analysis.SeekPreviewKey
import com.guanlan.compare.playback.SourceRole
import com.guanlan.compare.session.VideoDisplayOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * MainActivity 的 seek 预览职责（原 MainActivity.kt 内的成员函数，逐字搬迁）：
 * 拖动进度条时的预览提取（起 worker、缓存命中即显、提交/结束/取消三态收尾）。
 *
 * 状态所有权仍在 MainActivity：这里只放行为，字段与状态机不搬家。
 */

/**
 * 某**身份**在当前位置的显示编号（1 起）。
 *
 * 显示序里查不到该身份（数据不一致）时回落到身份序号 + 1，保证不会出「视频 0」这种文案。
 */
internal fun MainActivity.displayPositionOfIdentity(identity: Int): Int {
    val order = VideoDisplayOrder.normalize(displayOrder, selectedUris.size)
    val slot = order.indexOf(identity)
    return if (slot >= 0) slot + 1 else identity + 1
}

internal fun MainActivity.previewSourceSeek(sourceId: String, positionMs: Long) {    val index = sourceId.substringAfterLast('-').toIntOrNull() ?: return
    val uri = selectedUris.getOrNull(index) ?: return
    sourceSeekPreviewSource = sourceId
    showSourceSeekPreview = true
    val label = sourceRoles.getOrNull(index)?.let { role ->
        when (role) {
            SourceRole.REF -> "参考"
            SourceRole.UNASSIGNED -> null
            else -> role.label
        }
    } ?: videoNames.getOrNull(index)?.takeIf(String::isNotBlank)
        // 「视频 N」的 N = **显示位置**（拖序后第几格就是几），不是导入下标：
        // 与画面徽章、检查页用同一套编号，否则同一路在三处显示不同数字。
        ?: "视频 ${displayPositionOfIdentity(index)}"
    // 缓存命中立即显示，拖过的位置秒出预览，不等异步提取
    seekPreviewCache.get(SeekPreviewKey.from(listOf(uri.toString()), positionMs))?.let { sourceSeekPreview = it }
    seekPreviewRequests.trySend(
        SeekPreviewRequest(++seekPreviewRequestId, seekGestureId, listOf(uri), listOf(label), positionMs),
    )
}

internal fun MainActivity.sourceSeekCommit(sourceId: String, positionMs: Long) {
    if (coordinator.isSourceDetached(sourceId)) {
        // 独立（detached）路拖进度条：仅该路定位，不碰同步集合——否则全局 seek 只作用于
        // 同步路不动独立路（进度条不响应）却把其余路拉去对齐（缓冲/定位中）。
        coordinator.seekSource(sourceId, positionMs, SystemClock.elapsedRealtime())
    } else if (allSourcesAsync) {
        // 异步档：仅本路脱同步定位，其余路不动
        coordinator.seekSource(sourceId, positionMs, SystemClock.elapsedRealtime())
    } else {
        // 同步档：以被拖路面为锚——拖动值=该路面实际位置，换算逻辑=拖值−该路偏移，
        // 使被拖路面正好落到用户拖的点 t，其余路面 (t−offset)+各自offset 看齐被拖画面
        // （REF 路 offset=0，行为与“拖逻辑轴”一致）
        val offset = offsetsMs[sourceId] ?: 0L
        seek((positionMs - offset).coerceAtLeast(0L), resume = isPlaying)
    }
    clearSourceSeekPreview()
}

internal fun MainActivity.sourceSeekEnd(sourceId: String) = clearSourceSeekPreview()

internal fun MainActivity.sourceSeekCancel(sourceId: String) {
    seekGestureId += 1L
    seekPreviewRequestId += 1L
    clearSourceSeekPreview()
}

internal fun MainActivity.clearSourceSeekPreview() {
    showSourceSeekPreview = false
    sourceSeekPreview = null
    sourceSeekPreviewSource = null
}

/**
 * 播放页拖动进度条：请求预览帧。
 *
 * 刻意**复用工作区那一条链路**（同一个 CONFLATED channel、同一个 worker、同一份 `SeekPreviewCache`）：
 * 另起一条预览管线会有第二份 worker、缓存与代际号，「缓存命中即显」与「手势取消作废」这两条语义
 * 迟早漂移。两页目的地互斥（`appDestination` 只会是其中之一），共用一个 `sourceSeekPreview`
 * 状态不会互相覆盖。
 */
internal fun MainActivity.previewPlayerSeek(positionMs: Long) {
    val uri = playerRequest?.uri ?: return
    showSourceSeekPreview = true
    // 缓存命中立即显示，拖过的位置秒出预览，不等异步提取
    seekPreviewCache.get(SeekPreviewKey.from(listOf(uri.toString()), positionMs))
        ?.let { sourceSeekPreview = it }
    seekPreviewRequests.trySend(
        SeekPreviewRequest(
            requestId = ++seekPreviewRequestId,
            gestureId = seekGestureId,
            uris = listOf(uri),
            labels = listOf(playerRequest?.title.orEmpty()),
            positionMs = positionMs,
        ),
    )
}

/** 播放页抬手提交：真正 seek，并作废在途预览（代际号 +1 让 worker 的结果不再写状态）。 */
internal fun MainActivity.commitPlayerSeek(positionMs: Long) {
    playerInstance?.seekTo(positionMs.coerceAtLeast(0L))
    seekGestureId += 1L
    seekPreviewRequestId += 1L
    clearSourceSeekPreview()
}

/** 播放页手势取消（控件被收走等）：只收预览，不 seek。 */
internal fun MainActivity.cancelPlayerSeek() {
    seekGestureId += 1L
    seekPreviewRequestId += 1L
    clearSourceSeekPreview()
}

internal fun MainActivity.startSeekPreviewWorker() {    seekPreviewJob = lifecycleScope.launch(Dispatchers.IO) {
        for (request in seekPreviewRequests) {
            var currentRequest = request
            while (true) {
                val newerRequest = seekPreviewRequests.tryReceive().getOrNull() ?: break
                currentRequest = newerRequest
            }
            val sessionKey = currentRequest.uris.joinToString("|")
            if (seekPreviewSession == null || seekPreviewSessionKey != sessionKey) {
                seekPreviewSession?.close()
                seekPreviewSession = runCatching {
                    SeekPreviewExtractor.Session(
                        this@startSeekPreviewWorker,
                        currentRequest.uris,
                        currentRequest.labels,
                        // 单路预览 Popup 展示更大，清晰度同步提高：单路 1280 / 多路 640（一帧/路，内存可接受）
                        maxWidth = if (currentRequest.uris.size == 1) 1280 else 640,
                    )
                }.getOrNull()
                seekPreviewSessionKey = sessionKey
            }
            val key = SeekPreviewKey.from(
                currentRequest.uris.map { it.toString() },
                currentRequest.positionMs,
            )
            val preview = seekPreviewCache.get(key) ?: seekPreviewSession?.extract(currentRequest.positionMs)
                ?.also { seekPreviewCache.put(key, it) }
            withContext(Dispatchers.Main) {
                // 只在拖动中且手势未取消时显示提取结果；
                // 手势结束或点击场景不写状态，避免预览图一闪而逝。
                if (showSourceSeekPreview && currentRequest.gestureId == seekGestureId && preview != null) {
                    sourceSeekPreview = preview
                }
            }
        }
    }
}

internal data class SeekPreviewRequest(
    val requestId: Long,
    val gestureId: Long,
    val uris: List<Uri>,
    val labels: List<String>,
    val positionMs: Long,
)
