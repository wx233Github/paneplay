package com.guanlan.compare.feature.player

import androidx.media3.common.Player
import com.guanlan.compare.ui.format.DisplayFormat

/**
 * 会话内播放进度：把「刚看完/刚跳到下一支」的那一支立刻记进内存表，播放列表马上反映出来。
 *
 * 为什么不能只靠落盘：进度只在「退出播放页 / 退到后台 / 每 30 秒」写盘，而播完自动换下一支
 * 时上一支的最终位置从来没写过；列表里的「已看 x%」又是进页那一刻算好的快照 ⇒ 用户看到的
 * 就是「刚看完的那支回到未看」。这里只解决**显示**，写盘口径不变。
 *
 * 表里的值**跟着播放头走**（覆盖，不是取大）：2026-11-07 曾按 `max` 合并，理由是「往回拖不该把
 * 已看 60% 降成 2%」；但打开视频永远从 0 开始（无续播），于是重播一支看完的片子时实时值全被丢掉，
 * 读数卡在旧值上不动、直到播放头越过旧值才一路冲上去（用户 2026-11-08「进度会跳着走」「打勾的
 * 重播不会重新计算」）。显示层要能反映「正在重播」，就得允许下降。
 */

/** 一次采样要记的值：位置未知（≤0）返回 0（不记）；已经播到尾（差 ≤1 秒）按满记。 */
internal fun liveProgressToRecord(positionMs: Long, durationMs: Long): Long = when {
    positionMs <= 0L -> 0L
    durationMs > 0L && positionMs >= durationMs - PROGRESS_END_TOLERANCE_MS -> durationMs
    else -> positionMs
}

/**
 * 换片时该给**上一支**记多少进度。
 *
 * 只看最后一次采样是不够的：每秒采一拍，短片（30 秒）在 28.2 秒跳走就只剩 94%，
 * 于是「已播完」被记成「已看 94%」。播放器自己的 `reason` 才是硬判据 ——
 * `MEDIA_ITEM_TRANSITION_REASON_AUTO`（自然播完换下一支）与 `_REPEAT`（循环回到开头）
 * 都意味着这一支放到了结尾，按总长记满；`_SEEK`（手动换片）与 `_PLAYLIST_CHANGED`（队列被改）
 * 不算，仍用最后采样值。
 *
 * 总长未知（≤0）时无法记满，退回采样值 —— 宁可显示「已看 94%」，也不要凭猜写一个假总长。
 */
internal fun progressOnItemTransition(reason: Int, durationMs: Long, sampledMs: Long): Long = when {
    reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
        reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> sampledMs
    durationMs > 0L -> durationMs
    else -> sampledMs
}

/**
 * 显示用的进度：有会话内实时值就用它（播放头为准），否则用落盘快照（都没有返回 −1 = 没看过）。
 *
 * 不取大者：取大会让「重播一支看完的片子」的读数停在 100% 不动（见文件头注释）。
 */
internal fun mergedProgressMs(snapshotMs: Long, liveMs: Long?): Long =
    if (liveMs != null && liveMs >= 0L) liveMs else snapshotMs

/**
 * 第二行的时长读数（B 站那种写法）：没看过给总长，看了一部分给「已看/总长」，看完写「已看完」。
 *
 * 为什么不再用百分比：整数百分比对两小时片子是「1% = 72 秒」，天然跳格，且读不出还剩多久
 * （用户 2026-11-08「长时间的视频不应该这样」）。秒级读数每 0.5 秒动一个字，看不出跳。
 *
 * 四态（中间不留空格，省 6dp，200% 字阶才排得下）：
 * - 没看过：`16:08`（不写「未看」，缺省就是没看过）
 * - 看了一部分：`0:31/16:08`
 * - 已看完：`已看完`（用户 2026-11-08 拍板：看完的行只留这三个字，总长与体积都不再写）
 * - 总长读不到（MediaStore 没索引到）：`已看 0:31`，不编一个假总长；连进度都没有返回 null
 *
 * [isCurrent] 是**正在播的这一行**：它恒给「已看/总长」（含 `0:00/16:08`）。否则换片瞬间
 * 播放头还在 0，那一行会退化成「只写总长」，与「没看过」的行看起来一模一样（用户 2026-11-08
 * 「切换时会先显示总时长」）。
 */
/**
 * 播放器报来一个位置，读数该取什么。
 *
 * 三个写入点（500ms 轮询、换片回调、`onPositionDiscontinuity`）都走这里，因为**谁都可能报一个假 0**：
 * 换片后 `MediaController` 到 `PlaybackService` 的 `seekTo` 要过 Binder，落地前 `currentPosition`
 * 仍是 0（用户 2026-11-09「还是闪，是 00:xx 闪到 xx:xx」）。
 *
 * - 报到正数 → 直接采用（真值）；
 * - 报 0 且**刚换片**（[sinceItemChangeMs] ≤ [POSITION_FLASH_WINDOW_MS]）：
 *   有 [pendingTargetMs] 就顶住它（那正是即将落地的位置），没有就是真从头播 → 0；
 * - 换片很久之后才来的 0 → 当抖动忽略，保留 [shownMs]（下一拍会把真值带回来）。
 */
internal fun positionAfterReport(
    reportedMs: Long,
    shownMs: Long,
    pendingTargetMs: Long,
    sinceItemChangeMs: Long,
): Long = when {
    reportedMs > 0L -> reportedMs
    sinceItemChangeMs <= POSITION_FLASH_WINDOW_MS ->
        if (pendingTargetMs > 0L) pendingTargetMs else 0L
    else -> shownMs
}

internal fun playlistTimeText(progressMs: Long, durationMs: Long, isCurrent: Boolean): String? {
    val total = DisplayFormat.duration(durationMs)
    if (total == null) {
        val watched = DisplayFormat.duration(progressMs)
        return if (progressMs > 0L && watched != null) "已看 $watched" else null
    }
    val fraction = (progressMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    if (progressMs >= PROGRESS_MIN_WATCHED_MS && fraction >= PROGRESS_COMPLETED_FRACTION) {
        return COMPLETED_LABEL
    }
    if (!isCurrent && progressMs < PROGRESS_MIN_WATCHED_MS) return total
    // `DisplayFormat.duration(0)` 对 0 返回 null（它按「没有时长」处理），这里必须兜成 0:00，
    // 否则正在播的那一行在 0 位置会退化成只写总长 —— 正是「切换时先显示总时长」那一态
    val watched = DisplayFormat.duration(progressMs.coerceAtLeast(0L)) ?: "0:00"
    return "$watched/$total"
}

/**
 * 从哪一毫秒开始播：续播（用户 2026-11-08 拍板「甲」——有进度就接着播，看完的从头重看）。
 *
 * 三条边界：
 * - 不足 1 秒不续播（进入即退出留不下痕，否则下次点开停在 0:00 却弹出「从 0:00 继续」）；
 * - 已看完 / 距末尾不到 1 秒不续播：接着播只会立刻再判一次「看完」，用户实际想要的是重看；
 * - 总长未知时按进度续播（没有总长判不了「接近末尾」，但位置本身是可信的）。
 */
internal fun resumePositionMs(progressMs: Long, durationMs: Long): Long {
    if (progressMs < PROGRESS_MIN_WATCHED_MS) return 0L
    if (durationMs <= 0L) return progressMs
    val fraction = (progressMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    if (fraction >= PROGRESS_COMPLETED_FRACTION) return 0L
    if (progressMs >= durationMs - PROGRESS_END_TOLERANCE_MS) return 0L
    return progressMs
}

/** 看完那一行的文案：只留这三个字（用户 2026-11-08 拍板，体积与总长都不写）。 */
private const val COMPLETED_LABEL = "已看完"

/** 这一行的进度算「看完」了吗（缩略图上的对勾只认它，文案与它同源）。 */
internal fun watchedCompleted(progressMs: Long, durationMs: Long): Boolean {
    if (durationMs <= 0L) return false
    val fraction = (progressMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    return progressMs >= PROGRESS_MIN_WATCHED_MS &&
        fraction >= PROGRESS_MIN_WATCHED_FRACTION &&
        fraction >= PROGRESS_COMPLETED_FRACTION
}

/** 不足 1 秒不算看过（进入即退出的一次点击不该留痕）。 */
private const val PROGRESS_MIN_WATCHED_MS = 1_000L

/** 不足 1% 不算看过（与「已看 0%」这个读数冲突，不如直接说未看）。 */
private const val PROGRESS_MIN_WATCHED_FRACTION = 0.01f

/** 99.5% 往上算看完（播放器停在 duration 前一帧很常见）。 */
private const val PROGRESS_COMPLETED_FRACTION = 0.995f

/** 采样点离总长不到 1 秒，就当它已经播完。 */
private const val PROGRESS_END_TOLERANCE_MS = 1_000L

/** 换片后允许出现「0」的时间窗，见 [positionAfterReport]。 */
internal const val POSITION_FLASH_WINDOW_MS = 1_000L
