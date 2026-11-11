package com.guanlan.compare.feature.player

import android.net.Uri

/**
 * 单视频播放页的入参。
 *
 * 为什么带上 [uri] 而不是只传一个标题：读元数据与建播放器都是异步的，期间用户可能已经返回
 * 首页、或已经点了另一支视频。比对 URI 才知道这发结果还是不是当前那一发
 * （`docs/rules-playback.md`「异步操作必须核对请求代际及 URI、目标、位置等关键状态」）。
 *
 * [title] 只用于界面展示（顶栏标题 / 最近播放的记录名），不参与任何判据。
 */
internal data class PlayerRequest(
    val uri: Uri,
    val title: String,
    /**
     * 时长（毫秒，0 = 未知）。播放列表第二行的时长读数与「是否已到末尾」的续播判定都要用它：
     * 队列在播放器里只带了一个 `MediaMetadata`，等播放器把时长报上来再补会闪，
     * 所以从「视频库 / 最近播放」那一份直接带过来。
     */
    val durationMs: Long = 0L,
)
