package com.paneplay.playback

class PlaybackCoordinator(
    players: List<PlayerController>,
    private val onDiagnostic: (String) -> Unit = {},
) {
    private val playersById = players.associateBy { it.sourceId }
    private val offsetsMs = mutableMapOf<String, Long>()
    private var isMuted = false
    private var audioVolume = 1f
    private var basePlaybackSpeed = 1f
    private val sourcePlaybackSpeeds = mutableMapOf<String, Float>()
    private val detachedSourceIds = mutableSetOf<String>()
    private val sourceVolumes = mutableMapOf<String, Float>()
    private val perSourceMuted = mutableSetOf<String>()
    private var activeSourceIds: Set<String> = playersById.keys
    private val pendingReseekTargets = mutableMapOf<String, Long>()
    private val lastReseekAtMs = mutableMapOf<String, Long>()
    private val lastExplicitSeekAtMs = mutableMapOf<String, Long>()

    /** playSource 自身发起的 seek 时间：追移动目标的节流基准（不能读 lastExplicitSeekAtMs，
     *  那是全局 seek 意图记录，含未派发的路，会挡住就绪后的合法补 seek） */
    private val lastPlaySourceSeekAtMs = mutableMapOf<String, Long>()
    private var inFlightSeek: SeekRequest? = null
    private var queuedSeek: SeekRequest? = null
    private var seekStartedAtMs: Long = 0L
    private var seekResumePending = false

    val hasPendingSeek: Boolean
        get() = inFlightSeek != null

    val isSeekResumePending: Boolean
        get() = seekResumePending

    fun clearSeekResumePending() {
        seekResumePending = false
    }

    val hasPendingPositionCorrection: Boolean
        get() = inFlightSeek != null || pendingReseekTargets.isNotEmpty()

    fun updatePendingPositionCorrection() {
        if (pendingReseekTargets.isEmpty()) return
        pendingReseekTargets.toMap().forEach { (sourceId, targetPosition) ->
            val player = playersById[sourceId]
            if (player?.isReady == true && kotlin.math.abs(player.positionMs - targetPosition) <= SEEK_TOLERANCE_MS) {
                pendingReseekTargets.remove(sourceId)
            }
        }
    }

    private data class SeekRequest(
        val logicalPositionMs: Long,
        val resume: Boolean,
        val dispatchedSourceIds: MutableSet<String> = mutableSetOf(),
    )

    fun setActiveSources(sourceIds: Set<String>) {
        activeSourceIds = sourceIds
        detachedSourceIds.retainAll(sourceIds)
        pendingReseekTargets.clear()
        pendingDetachedPositions.keys.retainAll(sourceIds)
        if (sourceIds.isEmpty()) {
            inFlightSeek = null
            queuedSeek = null
            seekResumePending = false
        }
    }

    /**
     * 该路是否处于「在播」（UI 用）。
     *
     * 读的是 `playWhenReady` 而不是 ExoPlayer 的 `isPlaying`：**缓冲期间 isPlaying 为 false**，
     * 用后者会让图标在每次重缓冲时闪回「播放」、spinner 在缓冲开始的瞬间自己消失
     * （`BufferingIndicatorPolicy.shouldShow` 第一个参数正是「在播」，恒 false 则 spinner 永不显示）。
     * 用户语义上按了暂停才算暂停，重缓冲不是暂停。
     *
     * 还必须排除 `isEnded`：**播到结尾时 ExoPlayer 的 `playWhenReady` 仍为 true**
     * （它是「意图播放」不是「正在出帧」），只读它会把播完的路算成在播。后果是真机上
     * 工具栏全播完后仍显示「暂停全部」，且第一次点击被判成暂停（`togglePlayback` 取反失效），
     * 要再点一次才是重播——用户报障「播放按钮不会自动变重播，要手动点一下」的真根因。
     */
    fun isSourcePlaying(sourceId: String): Boolean = playersById[sourceId]?.isActivelyPlaying() == true

    /**
     * 任一路在播（异步档逐路起播/暂停时与「用户意图」位不同）。工具条图标/自动隐藏据此判定。
     *
     * 与 [isSourcePlaying] 同源，同读 `isActivelyPlaying()`（理由见该函数）。
     */
    fun anySourcePlaying(): Boolean = activePlayers().any { it.isActivelyPlaying() }

    /**
     * 同步集合里是否还有路在播（用户手势的播放/暂停取反依据）。
     *
     * 与 [anySourcePlaying] 的区别：后者含独立路。手势只作用同步集合，取反依据也必须同范围——
     * 否则「独立路在播、同步路全停」时会误判为「在播」→ 按下却去暂停（永远起不动）。
     */
    fun anySyncSourcePlaying(): Boolean = synchronizedPlayers().any { it.isActivelyPlaying() }

    /**
     * 「在播」的唯一实现：意图播放 **且** 未播完。
     *
     * 同一判定只留一份——三处（单路/全部/同步集合）曾各写一遍 `isPlayRequested`，
     * 漏掉 `!isEnded` 时只有部分入口出错，正是「工具栏要手点一下才变重播」的表现。
     *
     * 第二个条件 `seekResumePending` 同样不可省：`dispatchSeek` 定位前必须 `pause()`，
     * 那会把 `playWhenReady` 一并擦掉。播完重播走的是 seek 链（`seek(0, resume=true)`），
     * 于是 seek 对齐期间「想播=false + 已离开 ENDED」= 被读成未播放态，工具栏先闪一下
     * 播放键再跳回暂停键（用户报障「点重播时先显示未播放状态」）。待恢复重播本身就是
     * 「用户要播」的意图，与「重缓冲不算暂停」同一条原则。
     *
     * 这个位对**独立路**也成立（不加 detached 限定）：恢复期 `playAt` 遍历 `activePlayers()`、
     * 独立路同样 `play()`（既有契约「位置独立、播放跟随」），所以提前读作「在播」是前瞻正确；
     * 在此处读作暂停反而会让该路在对齐完成时跳一下。用户真按暂停时 `pauseSync`/`pauseAll`
     * 已把此位清掉，不存在残留。
     */
    private fun PlayerController.isActivelyPlaying(): Boolean =
        (isPlayRequested || seekResumePending) && !isEnded

    /** 单路播放/暂停：detached 路保持自身位置，普通路沿用逻辑时间轴对齐。 */
    fun toggleSourcePlay(sourceId: String, logicalPositionMs: Long) {
        val player = playersById[sourceId] ?: return
        if (player.isPlaying) {
            player.pause()
            return
        }
        // 播完态重看：逻辑轴已越过该路时长（短路先播完），playSource 会 seek 到
        // 片尾瞬间再 ENDED（死路）——单路从头重看，脱同步独立进行（同步恢复可拉回）
        val atEnd = player.isEnded ||
            (player.durationMs > 0 && player.positionMs >= player.durationMs - 500)
        if (atEnd) {
            seekSource(sourceId, 0L)
            player.play()
            return
        }
        if (sourceId in detachedSourceIds) {
            player.play()
            return
        }
        playSource(sourceId, logicalPositionMs)
    }

    /**
     * 单路独立定位：只 seek 该路，不带动其他路，也不走全局寻址；
     * 该路被标记为 detached，脱同步（不参与漂移纠偏），直到 syncRestore 重新对齐。
     */
    fun seekSource(sourceId: String, positionMs: Long, nowMs: Long = 0L) {
        val player = playersById[sourceId] ?: return
        val wasPlaying = player.isPlaying
        detachedSourceIds.add(sourceId)
        pendingReseekTargets.remove(sourceId)
        lastExplicitSeekAtMs[sourceId] = nowMs
        val target = positionMs.coerceAtLeast(0L)
        player.seekTo(if (player.durationMs > 0) target.coerceAtMost(player.durationMs) else target)
        if (wasPlaying) player.play() else player.pause()
    }

    fun isSourceDetached(sourceId: String): Boolean = sourceId in detachedSourceIds

    /**
     * 恢复会话时批量落位独立路：位置已知、detached 标记已由调用方登记，这里只 seek。
     * 不能复用 [seekSource]——它会 `detachedSourceIds.add`（无害）但更关键的是
     * 每次 seek 都会 `lastExplicitSeekAtMs[sourceId] = nowMs`，4 路连点等于把 4 条路
     * 全塞进「显式 seek 后 2 秒不纠偏」的窗口，恢复期间位置循环被整体静默。
     *
     * 刻意**不走** `pause()`：恢复时全路本来就是暂停态（`isPlaying=false`），多一次 pause
     * 不改变画面，但会把即将派发的 seek 作废（`pause()` 清 inFlightSeek/queuedSeek）。
     * 曾经独立路是「不等同步路、单独直接 seek」的旁路入口，实测恢复时比同步路晚
     * 601ms 出画面（11:49 日志：同步路 +92ms READY，独立路 +693ms）；现并入 [seekTo]
     * 的对齐链路，由 [queueDetachedPositions] + [dispatchDetachedSeek] 与同步路同一拍定位。
     */
    fun seekDetachedSources(positions: Map<String, Long>, nowMs: Long = 0L) {
        positions.forEach { (sourceId, position) ->
            val player = playersById[sourceId] ?: return@forEach
            detachedSourceIds.add(sourceId)
            pendingReseekTargets.remove(sourceId)
            lastExplicitSeekAtMs[sourceId] = nowMs
            val target = position.coerceAtLeast(0L)
            player.seekTo(if (player.durationMs > 0) target.coerceAtMost(player.durationMs) else target)
        }
    }

    /** 独立路待落位位置：被 [seekTo] 纳入对齐链路、与同步路同时定位（见 [dispatchDetachedSeek]）。 */
    private val pendingDetachedPositions = mutableMapOf<String, Long>()

    /** 登记独立路落位目标，随下一次 [seekTo] 一起派发；[seekTo] 若无事可做会立刻自行派发。 */
    fun queueDetachedPositions(positions: Map<String, Long>, nowMs: Long = 0L) {
        if (positions.isEmpty()) return
        positions.forEach { (sourceId, position) ->
            if (sourceId !in activeSourceIds) return@forEach
            detachedSourceIds.add(sourceId)
            pendingDetachedPositions[sourceId] = position.coerceAtLeast(0L)
            lastExplicitSeekAtMs[sourceId] = nowMs
        }
        // 无同步路可对齐（全独立会话）：seekTo 无事可做，这里直接派发，别把独立路悬着
        if (synchronizedPlayers().isEmpty()) dispatchDetachedSeek()
    }

    /**
     * 自动循环重播专用：单路回开头并续播。与 seekSource 的差别：
     * ① 不改独立标记（异步档路循环不能被误转成 detached）；
     * ② 不看旧播放态直接 play（ENDED 路 isPlaying=false，走 seekSource 会落成暂停停在首帧）。
     */
    fun replaySource(sourceId: String, nowMs: Long = 0L) {
        val player = playersById[sourceId] ?: return
        pendingReseekTargets.remove(sourceId)
        lastExplicitSeekAtMs[sourceId] = nowMs
        player.seekTo(0L)
        player.play()
    }

    /**
     * 步进专用轻量定位（连发场景）：各路直接 seekTo 同一逻辑目标、记节流时间防纠偏，
     * 不走 pause/排队/统一恢复时序——350ms 连发下完整时序 settle 不齐，inFlightSeek
     * 常挂会吞掉后续 playAt（表现=缓冲常驻、松手不恢复）。
     */
    fun stepSeekAll(logicalPositionMs: Long, nowMs: Long) {
        val target = logicalPositionMs.coerceAtLeast(0L)
        synchronizedPlayers().forEach { player ->
            stepSeekPlayer(player, LogicalTime.playerPosition(target, offsetsMs[player.sourceId] ?: 0L, player.durationMs), nowMs)
        }
    }

    fun stepSeekSource(sourceId: String, positionMs: Long, nowMs: Long) {
        playersById[sourceId]?.let { stepSeekPlayer(it, positionMs, nowMs) }
    }

    private fun stepSeekPlayer(player: PlayerController, targetMs: Long, nowMs: Long) {
        lastExplicitSeekAtMs[player.sourceId] = nowMs
        pendingReseekTargets.remove(player.sourceId)
        val bounded = if (player.durationMs > 0) targetMs.coerceIn(0L, player.durationMs) else targetMs.coerceAtLeast(0L)
        player.seekTo(bounded)
    }

    /**
     * 单路回归同步（显式开关/菜单）：移出 detached、清速度覆盖、对齐到逻辑位置，
     * 并按 play 恢复播放状态（暂停态回归保持暂停，只对齐位置）。
     */
    fun reattachSource(sourceId: String, logicalPositionMs: Long, nowMs: Long = 0L, play: Boolean) {
        val player = playersById[sourceId] ?: return
        detachedSourceIds.remove(sourceId)
        sourcePlaybackSpeeds.remove(sourceId)
        player.playbackSpeed = speedFor(sourceId)
        pendingReseekTargets.remove(sourceId)
        val target = LogicalTime.playerPosition(
            logicalPositionMs,
            offsetsMs[sourceId] ?: 0L,
            player.durationMs,
        )
        lastExplicitSeekAtMs[sourceId] = nowMs
        player.seekTo(target.coerceIn(0L, player.durationMs))
        if (play) player.play() else player.pause()
    }

    /** 播放器重建后恢复 detached 状态：先脱同步，位置等全部 READY 后由 restorePositionAfterReload 恢复。 */
    fun markSourceDetached(sourceId: String) {
        if (sourceId in playersById) detachedSourceIds.add(sourceId)
    }

    /** 单路独立路径的当前逻辑位置（detached 路不随全局逻辑位置移动时返回其自身位置） */
    fun sourcePositionMs(sourceId: String): Long =
        playersById[sourceId]?.positionMs ?: 0L

    fun sourceDurationMs(sourceId: String): Long =
        playersById[sourceId]?.durationMs ?: 0L

    /** 同步恢复：清除所有 detached，把全部路重新对齐到逻辑位置。 */
    fun syncRestore(logicalPositionMs: Long, nowMs: Long = 0L, resume: Boolean = false) {
        clearSyncBackoff()
        detachedSourceIds.clear()
        seekTo(logicalPositionMs, resume = resume, nowMs = nowMs)
    }

    /** A-B 循环回跳：detached 路也 seek 到循环起点+offset，保持独立标记（不重回同步集合）。 */
    fun seekDetachedTo(logicalPositionMs: Long) {
        activePlayers().forEach { player ->
            if (player.sourceId !in detachedSourceIds) return@forEach
            val target = LogicalTime.playerPosition(
                logicalPositionMs,
                offsetsMs[player.sourceId] ?: 0L,
                player.durationMs,
            )
            player.seekTo(target.coerceIn(0L, player.durationMs))
        }
    }

    fun playSourceAt(sourceId: String, logicalPositionMs: Long) {
        playersById[sourceId]?.let { player ->
            if (!player.isReady) {
                return
            }
            if (sourceId in detachedSourceIds) {
                player.play()
                return
            }
            val targetPosition = LogicalTime.playerPosition(
                logicalPositionMs,
                offsetsMs[sourceId] ?: 0L,
                player.durationMs,
            )
            if (kotlin.math.abs(player.positionMs - targetPosition) > SEEK_JUMP_THRESHOLD_MS) {
                if (pendingReseekTargets[sourceId] != targetPosition) {
                    pendingReseekTargets[sourceId] = targetPosition
                    player.seekTo(targetPosition)
                }
            } else {
                pendingReseekTargets.remove(sourceId)
            }
            player.play()
        }
    }

    /**
     * 只登记偏移、**不重定位**。用于会话恢复（那时位置由后续的统一 seek 决定）与
     * 存档回填 —— 这些场景下立即重定位是多余甚至有害的（恢复期间会与对齐链路打架）。
     * 交互路径（用户按 ±10ms）请用 [applyOffset]。
     */
    fun setOffset(sourceId: String, offsetMs: Long) {
        offsetsMs[sourceId] = offsetMs
    }

    /**
     * 改偏移并**立即把该路重定位到新目标**（新目标 = 逻辑位 + 新偏移）。
     *
     * ## 为什么必须立即重定位（2026-09-26 真机报「按了没有反馈」）
     * 偏移只在 [correctDrift] 里通过 `expectedPosition` 生效，而纠偏有死区：
     * **120ms 进 / 40ms 出**（[SyncCorrection]）。单次 ±10ms 落在死区内 ⇒ 什么都不做；
     * 播放中要连按到**累计 12 次**（120ms）才会被速度微调开始追。用户看到的就是「按了没反应」。
     *
     * ## 为什么用单路轻量定位而不是 [seekTo] / [seekSource]
     * - [seekTo] 是**全局**锚定，改一路偏移会把其余路一起拉去重定位（画面整体抖动）。
     * - [seekSource] 会把该路 `detachedSourceIds.add` —— 把同步路变成独立路，语义完全错。
     * - [stepSeekPlayer] 只做「记节流 + 清 pending + seekTo」，**不清 detach、不动 play/pause**，
     *   正是这里要的：位置改了，播放/暂停态与同步成员身份都不变。
     *
     * **独立路直接返回**：独立路的位置本就自成一体（不参与 [correctDrift]），
     * 偏移对它当前无作用；不在这里顺带改语义，只保持原状。
     */
    fun applyOffset(sourceId: String, offsetMs: Long, logicalPositionMs: Long, nowMs: Long = 0L) {
        offsetsMs[sourceId] = offsetMs
        val player = playersById[sourceId] ?: return
        if (sourceId in detachedSourceIds) return
        if (!player.isReady && !player.isEnded) return
        stepSeekPlayer(
            player,
            LogicalTime.playerPosition(logicalPositionMs, offsetMs, player.durationMs),
            nowMs,
        )
    }

    /**
     * 全局起播：**含独立路**（独立路只 play，不重定位）。
     *
     * 这是 seek 恢复链路的复用入口（恢复定位后统一起播），必须覆盖全部路——
     * 用户按钮/双击中央的起播走 [playAtSync]（只作用同步集合）。
     */
    fun playAt(logicalPositionMs: Long, nowMs: Long = 0L) {
        clearSyncBackoff()
        if (inFlightSeek != null) return
        if (activePlayers().isEmpty()) return
        activePlayers().forEach { player ->
            if (!player.isReady && !player.isEnded) return@forEach
            // detached 路保持自身位置，但接受全局播放（恢复链路语义：位置独立，播放跟随）
            if (player.sourceId in detachedSourceIds) {
                player.play()
                return@forEach
            }
            val targetPosition = LogicalTime.playerPosition(
                logicalPositionMs,
                offsetsMs[player.sourceId] ?: 0L,
                player.durationMs,
            )
            if (kotlin.math.abs(player.positionMs - targetPosition) > SEEK_JUMP_THRESHOLD_MS) {
                if (pendingReseekTargets[player.sourceId] != targetPosition) {
                    pendingReseekTargets[player.sourceId] = targetPosition
                    lastExplicitSeekAtMs[player.sourceId] = nowMs
                    player.seekTo(targetPosition)
                }
            } else {
                pendingReseekTargets.remove(player.sourceId)
            }
            player.play()
        }
    }

    /**
     * 全局起播（用户按钮/双击中央）：只起播**同步集合**，独立路不受影响。
     *
     * 与 [pauseSync] 同作用域——用户按播放/暂停只应管同步集合；
     * 独立路的播放态由它自己的单路按钮/双击该格决定。
     * 恢复链路的统一起播走 [playAt]（含独立路）。
     */
    fun playAtSync(logicalPositionMs: Long, nowMs: Long = 0L) {
        clearSyncBackoff()
        if (inFlightSeek != null) return
        val targets = synchronizedPlayers().filter { it.isReady || it.isEnded }
        if (targets.isEmpty()) return
        targets.forEach { player ->
            val targetPosition = LogicalTime.playerPosition(
                logicalPositionMs,
                offsetsMs[player.sourceId] ?: 0L,
                player.durationMs,
            )
            if (kotlin.math.abs(player.positionMs - targetPosition) > SEEK_JUMP_THRESHOLD_MS) {
                if (pendingReseekTargets[player.sourceId] != targetPosition) {
                    pendingReseekTargets[player.sourceId] = targetPosition
                    lastExplicitSeekAtMs[player.sourceId] = nowMs
                    player.seekTo(targetPosition)
                }
            } else {
                pendingReseekTargets.remove(player.sourceId)
            }
            player.play()
        }
    }

    fun seekTo(logicalPositionMs: Long, resume: Boolean, nowMs: Long = 0L) {
        clearSyncBackoff()
        if (synchronizedPlayers().isEmpty()) return
        val target = logicalPositionMs.coerceAtLeast(0L)
        pendingDetachedPositions.keys.forEach { lastExplicitSeekAtMs[it] = nowMs }
        val request = SeekRequest(target, resume)
        if (inFlightSeek != null) {
            queuedSeek = request
            seekResumePending = seekResumePending || resume
            return
        }
        inFlightSeek = request
        seekStartedAtMs = nowMs
        seekResumePending = resume
        // 显式 seek 后各路位置仍在收敛，统一记录节流时间：2 秒内 correctDrift 不做
        // reseek（用速度微调平滑追上），避免“刚跳完又跳”的画面来回抽动。
        synchronizedPlayers().forEach { lastExplicitSeekAtMs[it.sourceId] = nowMs }
        // ENDED 的路也必须参与 seek（seekTo 会让它离开 ENDED 状态），否则短视频
        // 播完后拉到长视频位置再拉回，短视频永远无法恢复播放。
        if (synchronizedPlayers().all { it.isReady || it.isEnded }) {
            dispatchSeek(request)
            // 独立路落位与同步路同一拍派发：旁路直接 seek 会让独立路早一整轮媒体管线
            // 进入 seek，实测比同步路晚 601ms 出画面
            dispatchDetachedSeek()
        }
    }

    fun updateSeekProgress(nowMs: Long = 0L) {
        // 独立路落位补派：未就绪时被 [dispatchDetachedSeek] 挂起，这里每拍重试
        dispatchDetachedSeek()
        val request = inFlightSeek ?: return
        // 超时检查必须先行：若 seek 后所有路都进入 BUFFERING，readyPlayers 为空时
        // 下面的逻辑会直接 return，inFlightSeek 将永久挂着（hasPendingSeek=true），
        // 导致统一恢复播放永远不触发，表现即"进度条无限加载"。
        if (nowMs - seekStartedAtMs > SEEK_SETTLE_TIMEOUT_MS) {
            abandonPendingSeek()
            return
        }
        val readyPlayers = synchronizedPlayers().filter { it.isReady || it.isEnded }
        if (readyPlayers.isEmpty()) return
        dispatchSeek(request)
        if (request.dispatchedSourceIds.size < readyPlayers.size) return
        val settled = readyPlayers.all { player ->
            val expected = LogicalTime.playerPosition(
                request.logicalPositionMs,
                offsetsMs[player.sourceId] ?: 0L,
                player.durationMs,
            )
            // ENDED 的路：它的目标本来就被 clamp 到自身时长（短视频先播完），到位即 ENDED 是
            // 正确终态——旧版一律 return false → 恢复/全局 seek 对长短不一会话永不 settle，
            // 800ms 超时作废后全路停在 0（1204 日志实锤：重进 pos 永远从 0 开始）。
            // 未到目标就 ENDED（seek 前旧态）仍不算 settle，等下一轮真正离开 ENDED。
            if (player.isEnded) return@all expected >= player.durationMs - 100L
            kotlin.math.abs(player.positionMs - expected) <= SEEK_TOLERANCE_MS
        }
        if (!settled) return
        inFlightSeek = queuedSeek
        queuedSeek = null
        inFlightSeek?.let(::dispatchSeek)
    }

    fun playSource(sourceId: String, logicalPositionMs: Long, nowMs: Long = 0L) {
        val player = playersById[sourceId] ?: return
        if (!player.isReady && !player.isEnded) return
        if (sourceId in detachedSourceIds) {
            player.play()
            return
        }
        val targetPosition = LogicalTime.playerPosition(
            logicalPositionMs,
            offsetsMs[sourceId] ?: 0L,
            player.durationMs,
        )
        // 追移动目标节流：playSource 自己刚 seek 过（<2s）的重入不再 seek。缓冲恢复期间
        // 逻辑位置仍在前进，落后超阈值就再 seek 会形成「seek→缓冲→恢复→又落后→再 seek」
        // 死循环（表现即持续缓冲转圈），改为直接 play 靠漂移纠偏渐进追平。
        val lastSelfSeek = lastPlaySourceSeekAtMs[sourceId]
        val seekThrottled = lastSelfSeek != null && (nowMs - lastSelfSeek).coerceAtLeast(0L) < RESEEK_INTERVAL_MS
        // 就绪迟的路若与逻辑位置差在纠偏阈值内直接播，靠速度微调追齐；
        // 超过阈值才 seek，避免就绪路反复小跳造成画面抽动。
        if (kotlin.math.abs(player.positionMs - targetPosition) > SEEK_JUMP_THRESHOLD_MS && !seekThrottled) {
            onDiagnostic("playSource-seek src=$sourceId pos=${player.positionMs} target=$targetPosition")
            lastExplicitSeekAtMs[sourceId] = nowMs
            lastPlaySourceSeekAtMs[sourceId] = nowMs
            player.seekTo(targetPosition)
        }
        player.play()
    }

    fun abandonPendingSeek() {
        inFlightSeek = null
        queuedSeek = null
    }

    /**
     * **全局播放/暂停（用户按钮/双击中央）**：只作用于**同步集合**，独立路不受影响。
     *
     * 契约：独立路「位置独立、播放也独立」——双击某格只该管该格（与长按同语义），
     * 长按变速早已收进同步集合，播放/暂停不跟着收就仍呈「同步档手势传导到独立视频」。
     *
     * 与 [pauseAll] 区分：**离开页面/停止全部**这种场景必须停独立路（否则页面退到后台
     * 独立路声音还在响），所以不用本方法。
     */
    fun pauseSync() {
        inFlightSeek = null
        queuedSeek = null
        seekResumePending = false
        synchronizedPlayers().forEach { player ->
            player.playbackSpeed = speedFor(player.sourceId)
            player.pause()
        }
    }

    /**
     * **暂停全部**：含独立路。用于离场/重建/换源/新会话加载等「必须静音收尾」的场景。
     *
     * 用户播放按钮不走这里（见 [pauseSync]）——但清 seek 分量两者都要做。
     */
    fun pauseAll() {
        inFlightSeek = null
        queuedSeek = null
        seekResumePending = false
        activePlayers().forEach { player ->
            player.playbackSpeed = speedFor(player.sourceId)
            player.pause()
        }
    }

    fun correctDrift(logicalPositionMs: Long, allowReseek: Boolean = true, nowMs: Long = 0L) {
        if (inFlightSeek != null) return
        activePlayers().forEach { player ->
            if (player.sourceId in detachedSourceIds) return@forEach
            if (player.sourceId in excludedFromSync) return@forEach
            if (player.sourceId in syncBackoffSources) {
                // 冷却期满放行一次，让「当时卡、后来恢复」的路能回来
                val since = nowMs - (backoffAtMs[player.sourceId] ?: 0L)
                if (since < RESEEK_BACKOFF_COOLDOWN_MS) return@forEach
                syncBackoffSources.remove(player.sourceId)
                backoffAtMs.remove(player.sourceId)
            }
            if (!player.isReady && !player.isEnded) return@forEach
            val pendingTarget = pendingReseekTargets[player.sourceId]
            if (pendingTarget != null) {
                if (kotlin.math.abs(player.positionMs - pendingTarget) <= SEEK_TOLERANCE_MS) {
                    pendingReseekTargets.remove(player.sourceId)
                } else {
                    player.playbackSpeed = speedFor(player.sourceId)
                    lastDriftSpeedAtMs[player.sourceId] = nowMs
                    return@forEach
                }
            }
            val expectedPosition = LogicalTime.playerPosition(logicalPositionMs, offsetsMs[player.sourceId] ?: 0L, player.durationMs)
            if (kotlin.math.abs(player.positionMs - expectedPosition) <= SEEK_TOLERANCE_MS) {
                pendingReseekTargets.remove(player.sourceId)
            }
            val driftForCorrection = player.positionMs - expectedPosition
            when (val correction = SyncCorrection.forDrift(driftForCorrection, driftCorrecting[player.sourceId] == true)) {
                SyncCorrection.None -> {
                    driftCorrecting.remove(player.sourceId)
                    applyDriftSpeed(player, speedFor(player.sourceId), nowMs)
                }
                is SyncCorrection.Speed -> {
                    // 滞回需要记住「正在追」：只看漂移值的话，追到 60ms 以内就停 →
                    // 恢复 1.0x → 漂移再涨过 60ms → 又追，边界上反复改速。
                    driftCorrecting[player.sourceId] = true
                    applyDriftSpeed(player, correction.value * speedFor(player.sourceId), nowMs, driftMs = driftForCorrection)
                }
                SyncCorrection.Reseek -> if (allowReseek && canReseek(player.sourceId, nowMs)) {
                    val recent = (reseekTimestamps[player.sourceId] ?: mutableListOf())
                        .also { list ->
                            list.removeAll { nowMs - it > RESEEK_BACKOFF_WINDOW_MS }
                            list.add(nowMs)
                        }
                    reseekTimestamps[player.sourceId] = recent
                    if (recent.size >= RESEEK_BACKOFF_STREAK) {
                        syncBackoffSources.add(player.sourceId)
                        reseekTimestamps.remove(player.sourceId)
                        backoffAtMs[player.sourceId] = nowMs
                        onDiagnostic(
                            "backoff src=${player.sourceId} ${RESEEK_BACKOFF_WINDOW_MS / 1000}秒内 reseek ${recent.size} 次仍站不住，退出纠偏",
                        )
                    }
                    if (pendingReseekTargets[player.sourceId] != expectedPosition) {
                        onDiagnostic("reseeek src=${player.sourceId} drift=${player.positionMs - expectedPosition} target=$expectedPosition")
                        driftCorrecting.remove(player.sourceId)
                        applyDriftSpeed(player, speedFor(player.sourceId), nowMs, force = true)
                        player.seekTo(expectedPosition)
                        pendingReseekTargets[player.sourceId] = expectedPosition
                        lastReseekAtMs[player.sourceId] = nowMs
                    }
                } else {
                    applyDriftSpeed(player, speedFor(player.sourceId), nowMs)
                }
            }
        }
    }

    private val lastDriftSpeedAtMs = mutableMapOf<String, Long>()
    private val lastDriftSpeedValue = mutableMapOf<String, Float>()

    /** 该路当前是否处于速度微调态（SyncCorrection 滞回用）。 */
    private val driftCorrecting = mutableMapOf<String, Boolean>()

    /**
     * 该路是否正处于速度微调态。
     *
     * 显示链（`SyncTelemetryCalculator`）必须读这个值：滞回是有状态的，只按漂移值判档的话，
     * 纠偏还在追 60ms 时徽章已显示「已同步」——档位与引擎实际动作分叉。
     */
    fun isDriftCorrecting(sourceId: String): Boolean = driftCorrecting[sourceId] == true

    /**
     * 不参与漂移纠偏的路（MainActivity 的降级集合）。
     *
     * 降级语义是「该路自己缓冲/解码跟不上，从必须就绪集合剔除、不阻塞其余路」，
     * 但 coordinator 原先不知道降级——`correctDrift` 照旧每 2 秒把降级路 reseek 一次，
     * 而 reseek 会让它重新进 BUFFERING，于是「降级 → 又被拽回 → 再缓冲」死循环，
     * 该路永远回不到 READY（真机 53 秒 12 次 reseek、全程 spinner + lost 1951 帧）。
     */
    private var excludedFromSync: Set<String> = emptySet()

    /**
     * 连续 reseek 仍追不上同步的路——自动退出纠偏（自愈式退避）。
     *
     * 与 `excludedFromSync`（外部降级）不同，这是 coordinator 自己判的：某路「解不过来」时，
     * 每次 reseek 都让它重新进 BUFFERING（真机 690/1505/202ms），缓冲期间又落后 → 漂移再次
     * 超阈值 → 再 reseek。每 2 秒一次的 seekTo 还会 flush 音频管线（比改速重得多），
     * 而它永远追不上——穷追只是用「一直缓冲 + 音频爆点」换一个不会到来的同步。
     *
     * 判定不能用「连续 N 次没落进容差」——实测那种路每次 reseek **都落到了目标**、只是
     * 站不住（解码跟不上，1~2 秒内又落后回去），所以它一直在自愈、永远不触发。
     * 改判「[RESEEK_BACKOFF_WINDOW_MS] 窗口内 reseek 次数 ≥ [RESEEK_BACKOFF_STREAK] 次」：
     * 不管有没有追上，只要反复需要拽就是跟不上。
     *
     * 自愈两条路：① 用户显式 seek/playAt/恢复对齐时清零（那是重新同步的时机，值得再试）；
     * ② 退避满 [RESEEK_BACKOFF_COOLDOWN_MS] 后放行一次，让「当时卡、后来恢复」的路能回来。
     */
    private val syncBackoffSources = mutableSetOf<String>()
    private val reseekTimestamps = mutableMapOf<String, MutableList<Long>>()
    private val backoffAtMs = mutableMapOf<String, Long>()

    /** 用户显式重新同步（seek/playAt/恢复对齐）时清退避：那是值得再试一次的时机。 */
    private fun clearSyncBackoff() {
        syncBackoffSources.clear()
        reseekTimestamps.clear()
        backoffAtMs.clear()
    }

    fun setExcludedFromSync(ids: Set<String>) {
        excludedFromSync = ids
        ids.forEach {
            driftCorrecting.remove(it)
            pendingReseekTargets.remove(it)
        }
    }

    /**
     * 漂移纠偏的**变速下发节流**（破音根因）。
     *
     * 纠偏分档是 <20ms 忽略 / 20~250ms 速度微调 / >250ms reseek，而位置循环每 50ms 跑一拍。
     * 漂移在阈值附近抖动时，速度值会在 1.0 ↔ 0.97/1.03 之间反复来回改。media3 侧
     * `DefaultAudioSink.setPlaybackParameters` 在 AudioTrack 已初始化时并不立即生效，而是置
     * `afterDrainParameters`，下一次喂数据时**先把音频处理器链 drain 到流尾**（`drainToEndOfStream`）
     * 再应用新参数——每次改速都是一次管线排空。50ms 一拍地来回排空 = 可听到的破音/咔哒。
     *
     * 因此对「纠偏速度」加最小驻留时间：同一路 700ms 内不再改速度值。漂移本身是慢变量
     * （3% 速度差一次只追 30ms/s），拉长到 700ms 只影响追上速度，不影响终值；
     * 换来的是改速频率从「每拍可能一次」降到「最快 0.7s 一次」。
     * [force] 用于 reseek 前必须立刻回到基准速度的场景。
     */
    private fun applyDriftSpeed(
        player: PlayerController,
        value: Float,
        nowMs: Long,
        force: Boolean = false,
        driftMs: Long = 0L,
    ) {
        val applied = lastDriftSpeedValue[player.sourceId]
        if (applied != null && kotlin.math.abs(applied - value) < 0.001f) return
        val last = lastDriftSpeedAtMs[player.sourceId]
        if (!force && last != null && (nowMs - last).coerceAtLeast(0L) < DRIFT_SPEED_DWELL_MS) {
            driftSpeedSkips += 1
            return
        }
        // dt 必须在**覆盖时间戳之前**取：写在后面永远是 0，这个读数就废了
        // （真机 0008 日志 8 条 driftspeed 全是 dt=0ms，无法判断两次改速的真实间隔）。
        val sinceLast = lastDriftSpeedAtMs[player.sourceId]?.let { nowMs - it } ?: -1L
        player.playbackSpeed = value
        lastDriftSpeedValue[player.sourceId] = value
        lastDriftSpeedAtMs[player.sourceId] = nowMs
        driftSpeedWrites += 1
        // 逐次记漂移与下发值：没有这两个数就只能靠 spdW 总量猜「是边界抖动还是真的换向」。
        // 真机 2253：spdW 93 秒涨到 26，而 hb 序列看不出是哪种，只能再取一轮读数。
        onDiagnostic("driftspeed src=${player.sourceId} d=$driftMs spd=$value dt=${sinceLast}ms")
    }

    /** 被节流跳过的纠偏改速次数（诊断：证明抖动确实存在，而不是靠猜）。 */
    var driftSpeedSkips: Int = 0
        private set

    /** 真正下发到播放器的纠偏改速次数：每次都会排空音频管线，是破音的读数量纲。 */
    var driftSpeedWrites: Int = 0
        private set

    private fun canReseek(sourceId: String, nowMs: Long): Boolean {
        // 显式 seek/playAt/playSource 之后各路位置仍在收敛，2 秒内不做 reseek
        // （用速度微调平滑追上），避免“刚跳完又跳”的画面来回抽动；
        // 未显式 seek 过的路（如持续漂移）不受此限制，仅受 reseek 自身节流约束。
        val lastExplicit = lastExplicitSeekAtMs[sourceId]
        if (lastExplicit != null && (nowMs - lastExplicit).coerceAtLeast(0L) < RESEEK_INTERVAL_MS) return false
        val last = lastReseekAtMs[sourceId] ?: return true
        return (nowMs - last).coerceAtLeast(0L) >= RESEEK_INTERVAL_MS
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
        applyAudioSelection()
    }

    fun setAudioVolume(volume: Float) {
        audioVolume = volume.coerceIn(0f, 1f)
        applyAudioSelection()
    }

    fun setPlaybackSpeed(speed: Float) {
        // 上限 8f：长按快进临时变速走编程设置；UI 速度菜单仍限 0.5~2
        basePlaybackSpeed = speed.coerceIn(0.25f, 8f)
        playersById.values.forEach { it.playbackSpeed = speedFor(it.sourceId) }
    }

    /**
     * 清除该路的单路速度覆盖，该路回到全局速度。
     * 「改全局速度」不等于「覆盖单路速度」：全局速度只改基准，保留各路的独立覆盖。
     */
    fun clearSourceSpeed(sourceId: String) {
        sourcePlaybackSpeeds.remove(sourceId)
        playersById[sourceId]?.let { it.playbackSpeed = speedFor(sourceId) }
    }

    /**
     * 长按变速（同步档）：只改**同步集合**的速度，独立路保持自己的速度。
     *
     * 不能用 [restoreAllSpeedsTo]——它 `sourcePlaybackSpeeds.clear()` 会把独立路自己的速度
     * **永久丢掉**（不是临时变，是丢失）：契约明写「独立路在同步档下也是单路速度」，
     * 而长按结束还原时也读不回原值。真机现象：长按一次后独立路速度不再是自己设的。
     */
    fun setSyncSpeedsTo(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 8f)
        basePlaybackSpeed = clamped
        synchronizedPlayers().forEach { it.playbackSpeed = clamped }
    }

    /**
     * 长按变速（同步档）：**只对同步集合**禁用音频渲染——移除音频时钟让视频自由跑帧，
     * 否则多路高倍速下解码跟不上音频时钟 → 必然 BUFFERING（转圈/缓冲常驻）。
     * 独立路不禁用，与 [setSyncSpeedsTo] 同一作用域（用户报障：同步档长按传导到独立视频）。
     */
    fun setAudioRenderingDisabledForSync() {
        synchronizedPlayers().forEach { it.setAudioRenderingEnabled(false) }
        // 绕过去重表，缓存必须作废，否则之后 applyAudioSelection 会误判「值未变」而不恢复音轨
        appliedAudioRendering.clear()
    }

    /** 同步恢复配套：清除全部单路覆盖，全部路回到全局速度。 */
    fun restoreAllSpeedsTo(speed: Float) {
        // 上限放宽到 8f：UI 速度菜单仍限 0.5~2；长按变速走 setSyncSpeedsTo（只动同步集合）
        val clamped = speed.coerceIn(0.25f, 8f)
        sourcePlaybackSpeeds.clear()
        basePlaybackSpeed = clamped
        playersById.values.forEach { it.playbackSpeed = clamped }
    }

    /** 每路独立速度：多路不同速会漂移，纠偏基准按该路设置值 */
    fun setSourcePlaybackSpeed(sourceId: String, speed: Float) {
        val clamped = speed.coerceIn(0.25f, 8f)
        sourcePlaybackSpeeds[sourceId] = clamped
        playersById[sourceId]?.let { it.playbackSpeed = clamped }
    }

    fun sourcePlaybackSpeed(sourceId: String): Float = sourcePlaybackSpeeds[sourceId] ?: basePlaybackSpeed

    private fun speedFor(sourceId: String): Float = sourcePlaybackSpeeds[sourceId] ?: basePlaybackSpeed

    private val appliedAudioRendering = mutableMapOf<String, Boolean>()
    private val appliedVolume = mutableMapOf<String, Float>()

    private fun applyAudioSelection() {
        var dispatched = 0
        playersById.values.forEach { player ->
            // 音轨渲染**恒开**：单路出声（只让某一路出声）的选择入口已移除，
            // 见 ComparisonSession.audioSource 的注释。这里仍然写渲染位是为了让
            // setAudioRenderingDisabledForSync()（长按变速关音轨）之后能恢复回来。
            val enabled = true
            // 值未变就跳过：恢复会话时 setMuted/setAudioVolume/每路音量与静音
            // 会连环调用本函数十余次，每次都重建 trackSelectionParameters 并下发 ExoPlayer。
            // 本函数是所有音频写入的唯一出口，去重放这里。
            val srcVol = (sourceVolumes[player.sourceId] ?: 1f).coerceIn(0f, 1f)
            val targetVolume = if (!isMuted && player.sourceId !in perSourceMuted) audioVolume * srcVol else 0f
            if (appliedAudioRendering[player.sourceId] != enabled) {
                player.setAudioRenderingEnabled(enabled)
                appliedAudioRendering[player.sourceId] = enabled
                dispatched++
            }
            if (appliedVolume[player.sourceId] != targetVolume) {
                player.volume = targetVolume
                appliedVolume[player.sourceId] = targetVolume
                dispatched++
            }
        }
        // 只在真的下发时打点（附实际下发条数）：否则看不出去重是否生效
        if (dispatched > 0) {
            onDiagnostic("audioSel mode=all dispatched=$dispatched")
        }
    }

    fun setAudioRenderingDisabled(sourceId: String) {
        playersById[sourceId]?.setAudioRenderingEnabled(false)
        appliedAudioRendering.remove(sourceId)
    }

    /** 恢复正确的音频渲染与音量（按静音/每路音量重算每条路）。 */
    fun restoreAudioRendering() = applyAudioSelection()

    fun setSourceVolume(sourceId: String, volume: Float) {
        sourceVolumes[sourceId] = volume.coerceIn(0f, 1f)
        applyAudioSelection()
    }

    fun setSourceMuted(sourceId: String, muted: Boolean) {
        if (muted) perSourceMuted.add(sourceId) else perSourceMuted.remove(sourceId)
        applyAudioSelection()
    }

    fun isSourceEnded(sourceId: String): Boolean = playersById[sourceId]?.isEnded == true

    private fun activePlayers(): Collection<PlayerController> =
        activeSourceIds.mapNotNull(playersById::get)

    private fun synchronizedPlayers(): Collection<PlayerController> =
        activePlayers().filterNot { it.sourceId in detachedSourceIds }

    private fun dispatchSeek(request: SeekRequest) {
        // 资格快照必须在 seek 之前取：seekTo 会让路离开 READY，若用 seek 之后的 isReady
        // 反查已派发集合，集合恒为空 → 每一拍都重新 pause+seekTo（= 每次解码器 flush），
        // 全局 seek 被放大成 800ms 内十几轮重派（真机日志实锤：4 路各 seek 十余次、
        // 掉帧计数暴涨、恢复定位长时间不收敛）。
        synchronizedPlayers()
            .filter { (it.isReady || it.isEnded) && it.sourceId !in request.dispatchedSourceIds }
            .forEach { player ->
                pendingReseekTargets.remove(player.sourceId)
                player.pause()
                player.seekTo(
                    LogicalTime.playerPosition(
                        request.logicalPositionMs,
                        offsetsMs[player.sourceId] ?: 0L,
                        player.durationMs,
                    ),
                )
                request.dispatchedSourceIds += player.sourceId
            }
    }

    /** 独立路落位派发：与同步路同拍同样的 pause+seekTo 定位语义（此处 pause 是暂时停顿，
     *  独立路不参与 [updateSeekProgress] 的 settle 判定，播放态由页面层 playAt 统一恢复）。 */
    private fun dispatchDetachedSeek() {
        if (pendingDetachedPositions.isEmpty()) return
        val pending = pendingDetachedPositions.toMap()
        pendingDetachedPositions.clear()
        pending.forEach { (sourceId, position) ->
            val player = playersById[sourceId] ?: return@forEach
            if (sourceId !in activeSourceIds) return@forEach
            if (!player.isReady && !player.isEnded) {
                // 未就绪：seek 早于 prepare 会被丢弃，留到 [updateSeekProgress] 下一拍再派
                pendingDetachedPositions[sourceId] = position
                return@forEach
            }
            pendingReseekTargets.remove(sourceId)
            player.pause()
            player.seekTo(if (player.durationMs > 0) position.coerceAtMost(player.durationMs) else position)
        }
    }

    private companion object {
        const val SEEK_TOLERANCE_MS = 100L
        const val SEEK_JUMP_THRESHOLD_MS = 250L
        const val SEEK_SETTLE_TIMEOUT_MS = 800L
        const val RESEEK_INTERVAL_MS = 2_000L

        /** 连续多少次 reseek 都没落进容差，就认为该路追不上、退出纠偏。 */
        const val RESEEK_BACKOFF_STREAK = 3

        /** 退避判定窗口：这段时间内 reseek 次数达到上限即判「跟不上」。 */
        const val RESEEK_BACKOFF_WINDOW_MS = 10_000L

        /** 退避冷却：期满放行一次，避免永久放弃一条后来恢复的路。 */
        const val RESEEK_BACKOFF_COOLDOWN_MS = 30_000L

        /** 纠偏变速的最小驻留时间：改速会触发音频管线 drain，过快即破音（见 applyDriftSpeed） */
        const val DRIFT_SPEED_DWELL_MS = 700L
    }
}
