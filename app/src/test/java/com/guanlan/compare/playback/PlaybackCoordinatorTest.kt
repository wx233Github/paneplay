package com.guanlan.compare.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackCoordinatorTest {
    @Test
    fun replaySourceResumesFromStartWithoutDetaching() {
        // 自动循环：ENDED 路 isPlaying=false，重播不得落成暂停；异步档路不得被误标独立
        val player = FakePlayer("video-0", 10_000L, positionMs = 9_900L)
        val coordinator = PlaybackCoordinator(listOf(player))

        coordinator.replaySource("video-0", nowMs = 100L)

        assertTrue(player.isPlaying)
        assertEquals(0L, player.positionMs)
        assertFalse(coordinator.isSourceDetached("video-0"))
    }

    @Test
    fun replaySourceKeepsDetachedMarkOnAlreadyDetachedRoute() {
        // 独立路循环后仍是独立
        val player = FakePlayer("video-0", 10_000L, positionMs = 9_900L)
        val coordinator = PlaybackCoordinator(listOf(player))
        coordinator.seekSource("video-0", 0L)

        coordinator.replaySource("video-0", nowMs = 100L)

        assertTrue(coordinator.isSourceDetached("video-0"))
        assertTrue(player.isPlaying)
        assertEquals(0L, player.positionMs)
    }

    @Test
    fun pausedSourceSeekDoesNotStartPlayback() {
        val player = FakePlayer("video-0", 10_000L)
        val coordinator = PlaybackCoordinator(listOf(player))

        coordinator.seekSource("video-0", 2_000L)

        assertFalse(player.isPlaying)
        assertEquals(2_000L, player.positionMs)
        assertTrue(coordinator.isSourceDetached("video-0"))
    }

    @Test
    fun detachedSourcePlayKeepsItsOwnPosition() {
        val player = FakePlayer("video-0", 10_000L, positionMs = 3_000L)
        val coordinator = PlaybackCoordinator(listOf(player))
        coordinator.seekSource("video-0", 3_000L)

        coordinator.toggleSourcePlay("video-0", logicalPositionMs = 0L)

        assertTrue(player.isPlaying)
        assertEquals(3_000L, player.positionMs)
    }

    @Test
    fun detachedSourcePlayAtKeepsItsOwnPosition() {
        // T-01：detached 路 playSourceAt 不得被拉回全局逻辑位置（含偏移）
        val player = FakePlayer("video-0", 10_000L, positionMs = 3_000L)
        val coordinator = PlaybackCoordinator(listOf(player))
        coordinator.seekSource("video-0", 3_000L)

        coordinator.playSourceAt("video-0", logicalPositionMs = 1_000L)

        assertTrue(player.isPlaying)
        assertEquals(3_000L, player.positionMs)
    }

    @Test
    fun playSourceAtRealignedSyncedSource() {
        // 对照组：非 detached 路仍按逻辑位置 + 偏移对齐后播放
        val player = FakePlayer("video-0", 10_000L, positionMs = 5_000L)
        val coordinator = PlaybackCoordinator(listOf(player))
        coordinator.setOffset("video-0", 320L)

        coordinator.playSourceAt("video-0", logicalPositionMs = 1_000L)

        assertTrue(player.isPlaying)
        assertEquals(1_320L, player.positionMs)
    }

    @Test
    fun markedDetachedSurvivesUntilSyncRestore() {
        // T-19/A-19：播放器重建后 markSourceDetached 保持脱同步，syncRestore 重新对齐
        val player = FakePlayer("video-0", 10_000L, positionMs = 3_000L)
        val coordinator = PlaybackCoordinator(listOf(player))
        coordinator.markSourceDetached("video-0")

        coordinator.playSourceAt("video-0", logicalPositionMs = 1_000L)
        assertEquals(3_000L, player.positionMs)

        coordinator.syncRestore(1_000L)
        assertFalse(coordinator.isSourceDetached("video-0"))
        assertEquals(1_000L, player.positionMs)
    }

    @Test
    fun syncRestorePreservesRequestedPlaybackIntent() {
        val detached = FakePlayer("video-0", 10_000L, positionMs = 3_000L, isPlaying = true)
        val synced = FakePlayer("video-1", 10_000L, positionMs = 3_000L, isPlaying = true)
        val coordinator = PlaybackCoordinator(listOf(detached, synced))
        coordinator.markSourceDetached("video-0")

        coordinator.syncRestore(1_000L, resume = true)

        assertTrue(coordinator.isSeekResumePending)
        assertFalse(coordinator.isSourceDetached("video-0"))
    }


    @Test
    fun globalSeekSkipsDetachedSource() {
        val detached = FakePlayer("video-0", 10_000L, positionMs = 3_000L)
        val synced = FakePlayer("video-1", 10_000L)
        val coordinator = PlaybackCoordinator(listOf(detached, synced))
        coordinator.seekSource("video-0", 3_000L)

        coordinator.seekTo(1_000L, resume = false)
        coordinator.updateSeekProgress()

        assertEquals(3_000L, detached.positionMs)
        assertEquals(1_000L, synced.positionMs)
    }

    @Test
    fun sourceDurationMsReturnsEachPlayersOwnDuration() {
        val first = FakePlayer("first", 10_000L)
        val second = FakePlayer("second", 32_000L)
        val coordinator = PlaybackCoordinator(listOf(first, second))

        assertEquals(10_000L, coordinator.sourceDurationMs("first"))
        assertEquals(32_000L, coordinator.sourceDurationMs("second"))
        // 未知 source 返回 0
        assertEquals(0L, coordinator.sourceDurationMs("unknown"))
    }

    @Test
    fun playSeeksEachPlayerUsingItsOffset() {
        val first = FakePlayer("first", 10_000L)
        val second = FakePlayer("second", 10_000L)
        val coordinator = PlaybackCoordinator(listOf(first, second))

        coordinator.setOffset("second", 320L)
        coordinator.playAt(1_000L)

        assertEquals(1_000L, first.positionMs)
        assertEquals(1_320L, second.positionMs)
        assertTrue(first.isPlaying)
        assertTrue(second.isPlaying)
    }

    /**
     * 交互式改偏移必须**立即把该路重定位到新目标**。
     *
     * 只登记的话偏移要等 `correctDrift` 生效，而它的死区是 **120ms 进 / 40ms 出**：
     * 单次 ±10ms 落在死区内、什么都不做，要连按 12 次才被速度微调开始追 ——
     * 真机口径「按了没有反馈」就是这条（2026-09-26）。
     */
    @Test
    fun applyOffsetRelocatesTargetSourceImmediately() {
        val first = FakePlayer("first", 10_000L, positionMs = 1_000L)
        val second = FakePlayer("second", 10_000L, positionMs = 1_000L)
        val coordinator = PlaybackCoordinator(listOf(first, second))

        coordinator.applyOffset("second", 30L, logicalPositionMs = 1_000L, nowMs = 100L)

        // 被改的路落到「逻辑位 + 新偏移」
        assertEquals(1_030L, second.positionMs)
        // ⚠ 其余路**一动不动**（这是与全局 seekTo 的关键区别：改一路偏移不该抖动整屏）
        assertEquals(1_000L, first.positionMs)
        assertEquals(0, first.seekCount)
    }

    /**
     * 偏移改的是同步成员的位置，**不能把该路变成独立路**。
     *
     * 曾考虑复用 `seekSource` —— 它会 `detachedSourceIds.add`，把同步路变独立路，
     * 语义完全错（该路从此不再被漂移纠偏拉回）。
     */
    @Test
    fun applyOffsetKeepsSourceSynchronized() {
        val player = FakePlayer("video-0", 10_000L, positionMs = 1_000L)
        val coordinator = PlaybackCoordinator(listOf(player))

        coordinator.applyOffset("video-0", -10L, logicalPositionMs = 1_000L, nowMs = 100L)

        assertFalse("改偏移不得把同步路标成独立路", coordinator.isSourceDetached("video-0"))
        assertEquals(990L, player.positionMs)
    }

    /** 改偏移不得动播放/暂停意图：暂停态按箭头后仍应是暂停态。 */
    @Test
    fun applyOffsetPreservesPausedState() {
        val player = FakePlayer("video-0", 10_000L, isPlaying = false, positionMs = 1_000L)
        val coordinator = PlaybackCoordinator(listOf(player))

        coordinator.applyOffset("video-0", 10L, logicalPositionMs = 1_000L, nowMs = 100L)

        assertFalse(player.isPlaying)
        assertEquals(1_010L, player.positionMs)
    }

    /**
     * 独立路改偏移只登记、不重定位：独立路位置自成一体、不参与 `correctDrift`，
     * 顺带给它 seek 会凭空打断它自己的进度。
     */
    @Test
    fun applyOffsetOnDetachedSourceOnlyRecordsValue() {
        val player = FakePlayer("video-0", 10_000L, positionMs = 3_000L)
        val coordinator = PlaybackCoordinator(listOf(player))
        coordinator.markSourceDetached("video-0")

        coordinator.applyOffset("video-0", 50L, logicalPositionMs = 1_000L, nowMs = 100L)

        assertEquals(3_000L, player.positionMs)
        assertEquals(0, player.seekCount)
    }

    @Test
    fun pauseStopsEveryPlayer() {
        val first = FakePlayer("first", 10_000L, isPlaying = true)
        val second = FakePlayer("second", 10_000L, isPlaying = true)
        val coordinator = PlaybackCoordinator(listOf(first, second))

        coordinator.pauseAll()

        assertFalse(first.isPlaying)
        assertFalse(second.isPlaying)
    }

    @Test
    fun seekWhilePausedDoesNotStartPlayers() {
        val first = FakePlayer("first", 10_000L)
        val second = FakePlayer("second", 10_000L)
        val coordinator = PlaybackCoordinator(listOf(first, second))

        coordinator.seekTo(2_000L, resume = false)

        assertFalse(first.isPlaying)
        assertFalse(second.isPlaying)
        assertEquals(2_000L, first.positionMs)
        assertEquals(2_000L, second.positionMs)
    }

    @Test
    fun seekWhilePlayingPausesThenResumesTogether() {
        val first = FakePlayer("first", 10_000L)
        val second = FakePlayer("second", 10_000L)
        val coordinator = PlaybackCoordinator(listOf(first, second))
        coordinator.playAt(500L)

        coordinator.seekTo(2_000L, resume = true)

        assertTrue(coordinator.isSeekResumePending)
        assertFalse(first.isPlaying)
        assertFalse(second.isPlaying)

        coordinator.updateSeekProgress()
        assertFalse(coordinator.hasPendingSeek)

        coordinator.playAt(2_000L)

        assertTrue(first.isPlaying)
        assertTrue(second.isPlaying)
        assertEquals(2_000L, first.positionMs)
        assertEquals(2_000L, second.positionMs)
    }

    @Test
    fun playbackCommandsIgnoreInactivePlayers() {
        val first = FakePlayer("video-0", 10_000L)
        val second = FakePlayer("video-1", 10_000L)
        val unused = FakePlayer("video-2", 10_000L)
        val coordinator = PlaybackCoordinator(listOf(first, second, unused))

        coordinator.setActiveSources(setOf("video-0", "video-1"))
        coordinator.playAt(1_000L)

        assertTrue(first.isPlaying)
        assertTrue(second.isPlaying)
        assertFalse(unused.isPlaying)
        assertEquals(0L, unused.positionMs)
    }

    @Test
    fun readySourceCanJoinAnAlreadyPlayingSession() {
        val first = FakePlayer("video-0", 10_000L, isPlaying = true, positionMs = 2_000L)
        val second = FakePlayer("video-1", 10_000L)
        val coordinator = PlaybackCoordinator(listOf(first, second))

        coordinator.setActiveSources(setOf("video-0", "video-1"))
        coordinator.playSourceAt("video-1", 2_000L)

        assertTrue(second.isPlaying)
        assertEquals(2_000L, second.positionMs)
    }

    @Test
    fun conservativeCorrectionDoesNotReseekLargeDrift() {
        val first = FakePlayer("video-0", 10_000L, positionMs = 5_000L)
        val coordinator = PlaybackCoordinator(listOf(first))

        coordinator.correctDrift(logicalPositionMs = 0L, allowReseek = false)

        assertEquals(5_000L, first.positionMs)
    }

    @Test
    fun seekAppliesToReadyPlayersWithoutBlockingOnNotReadyOnes() {
        val first = FakePlayer("video-0", 10_000L, isReady = false)
        val second = FakePlayer("video-1", 10_000L, isReady = true)
        val coordinator = PlaybackCoordinator(listOf(first, second))

        coordinator.seekTo(2_000L, resume = false)
        coordinator.updateSeekProgress()

        assertEquals(0L, first.positionMs)
        assertEquals(2_000L, second.positionMs)
        assertEquals(false, coordinator.hasPendingSeek)

        first.isReady = true
        coordinator.playSource("video-0", 2_000L)

        assertEquals(2_000L, first.positionMs)
    }

    @Test
    fun automaticReseekIsNotQueuedAgainUntilPlayerCatchesUp() {
        val first = FakePlayer("video-0", 10_000L, positionMs = 5_000L)
        val coordinator = PlaybackCoordinator(listOf(first))

        coordinator.correctDrift(logicalPositionMs = 0L)
        coordinator.correctDrift(logicalPositionMs = 0L)

        assertEquals(1, first.seekCount)
    }

    @Test
    fun repeatedPlayAtDoesNotReseekTheSameUnsettledTarget() {
        val first = FakePlayer("video-0", 10_000L, positionMs = 0L, settleSeek = false)
        val coordinator = PlaybackCoordinator(listOf(first))

        coordinator.playAt(2_000L)
        coordinator.playAt(2_000L)

        assertEquals(1, first.seekCount)
    }

    @Test
    fun pendingPlayTargetIsClearedAfterPlayerReachesIt() {
        val first = FakePlayer("video-0", 10_000L, positionMs = 0L)
        val coordinator = PlaybackCoordinator(listOf(first))

        coordinator.playAt(2_000L)

        assertEquals(true, coordinator.hasPendingPositionCorrection)
        coordinator.updatePendingPositionCorrection()

        assertEquals(false, coordinator.hasPendingPositionCorrection)
    }

    @Test
    fun pauseCancelsQueuedSeekSoCallersMustNotPauseBetweenSeekAndSettle() {
        // 机制锚定：存在未 READY 路时 seekTo 只入队，pause() 会把 inFlight/queued 一并作废。
        // 检查页定位曾因此在 seek 之后调用 extractInspectionPair 里的 pause()，
        // 导致 seek 被作废、REF 画面停在旧帧（MainActivity 侧已移除该 pause）。
        val ref = FakePlayer("video-0", 10_000L)
        val notReady = FakePlayer("video-1", 10_000L, isReady = false)
        val coordinator = PlaybackCoordinator(listOf(ref, notReady))

        coordinator.seekTo(4_000L, resume = false)
        assertEquals(0L, ref.positionMs) // 未全就绪，只入队不派发

        coordinator.pauseAll()
        notReady.isReady = true
        coordinator.updateSeekProgress()

        assertEquals(0L, ref.positionMs)
        assertEquals(0, ref.seekCount) // seek 已被 pause 作废，不再派发
    }

    @Test
    fun reattachSourceRealightsSpeedAndAlignsToLogicalPosition() {
        // 单路回归同步：移出 detached、清速度覆盖、对齐到逻辑位置并恢复播放状态
        val ref = FakePlayer("video-0", 100_000L, positionMs = 10_000L)
        val detached = FakePlayer("video-1", 100_000L, positionMs = 80_000L)
        val coordinator = PlaybackCoordinator(listOf(ref, detached))
        coordinator.markSourceDetached("video-1")
        coordinator.setSourcePlaybackSpeed("video-1", 2f)

        coordinator.reattachSource("video-1", logicalPositionMs = 10_000L, nowMs = 100L, play = true)

        assertEquals(false, coordinator.isSourceDetached("video-1"))
        assertEquals(10_000L, detached.positionMs) // 对齐到逻辑位置
        assertEquals(1f, detached.playbackSpeed) // 速度覆盖清除，回全局速度
        assertEquals(true, detached.isPlaying)
    }

    @Test
    fun playSourceDoesNotChaseAMovingTargetRightAfterAnExplicitSeek() {
        // 2x 拖 REF 后其余路靠 playSource 重入追赶移动目标，会形成
        // 「seek→缓冲→恢复→又落后→再 seek」死循环；刚 seek 过（<2s）的重入必须直接 play。
        val lagging = FakePlayer("video-1", 100_000L, positionMs = 5_000L)
        val coordinator = PlaybackCoordinator(listOf(FakePlayer("video-0", 100_000L), lagging))

        // 第一次重入：落后超过 250ms，允许 seek 并记录显式 seek 时间
        coordinator.playSource("video-1", logicalPositionMs = 20_000L, nowMs = 1_000L)
        assertEquals(20_000L, lagging.positionMs)
        assertEquals(1, lagging.seekCount)

        // 恢复期间目标继续前进（2x），再次重入仍在节流窗口内：不再 seek，靠纠偏追
        coordinator.playSource("video-1", logicalPositionMs = 22_000L, nowMs = 2_000L)
        assertEquals(1, lagging.seekCount)
        assertEquals(true, lagging.isPlaying)

        // 节流窗口过后：重新允许追落后目标
        coordinator.playSource("video-1", logicalPositionMs = 30_000L, nowMs = 3_500L)
        assertEquals(2, lagging.seekCount)
        assertEquals(30_000L, lagging.positionMs)
    }

    @Test
    fun explicitSeeksKeepOnlyTheLatestRequestUntilTheCurrentOneSettles() {
        val first = FakePlayer("video-0", 10_000L)
        val coordinator = PlaybackCoordinator(listOf(first))

        coordinator.seekTo(2_000L, resume = false)
        coordinator.seekTo(4_000L, resume = false)

        assertEquals(2_000L, first.positionMs)
        assertEquals(1, first.seekCount)

        coordinator.updateSeekProgress()

        assertEquals(4_000L, first.positionMs)
        assertEquals(2, first.seekCount)
    }

    @Test
    fun driftReseekIsThrottledToAvoidBufferingLoops() {
        val first = FakePlayer("video-0", 10_000L, positionMs = 5_000L)
        val coordinator = PlaybackCoordinator(listOf(first))

        coordinator.correctDrift(logicalPositionMs = 0L, nowMs = 100L)
        assertEquals(1, first.seekCount)
        // reseek 到逻辑位置本身（无前瞻，避免画面超前跳动）
        assertEquals(0L, first.positionMs)

        coordinator.correctDrift(logicalPositionMs = 0L, nowMs = 200L)
        assertEquals(1, first.seekCount)

        first.positionMs = 500L
        coordinator.correctDrift(logicalPositionMs = 0L, nowMs = 1_500L)
        assertEquals(1, first.seekCount)

        first.positionMs = 500L
        coordinator.correctDrift(logicalPositionMs = 0L, nowMs = 2_300L)
        assertEquals(2, first.seekCount)
    }

    @Test
    fun seekRecoversEndedPlayer() {
        // 两路时长不同：短视频已播完（ENDED），seek 到长视频位置再拉回，短视频必须能恢复
        val ref = FakePlayer("video-0", 10_000L, positionMs = 5_000L)
        val short = FakePlayer("video-1", 3_000L, positionMs = 3_000L, isEnded = true)
        val coordinator = PlaybackCoordinator(listOf(ref, short))

        coordinator.seekTo(1_000L, resume = true)

        // ENDED 的短视频也参与 seek，seekTo 让它离开 ENDED 状态
        assertEquals(1, short.seekCount)
        assertEquals(1_000L, short.positionMs)

        coordinator.updateSeekProgress()
        assertFalse(coordinator.hasPendingSeek)
    }

    @Test
    fun playAtDoesNotRelocateAnEndedShortSource() {
        // 长短不一：短片已 ENDED，其 currentPosition 就是它自己的片尾。
        // playAt 的 `isReady || isEnded` 闸门把它纳入起播，目标按逻辑位置算再由**各自时长**
        // clamp —— 短片的目标因此恰好等于它自己的片尾，与当前位置相同 → 不派发 seek
        // （dispatchSeek 里 seekTo 会让路离开 READY/ENDED = 一次解码器 flush）。
        // 这个「clamp 后等于终点」是 ENDED 路不被反复重定位的前提，改 clamp 或改闸门都会破。
        val ref = FakePlayer("video-0", 60_000L, positionMs = 20_000L)
        val short = FakePlayer("video-1", 5_000L, positionMs = 5_000L, isEnded = true)
        val coordinator = PlaybackCoordinator(listOf(ref, short))

        coordinator.playAt(20_000L)

        assertEquals("ENDED 短片的目标被 clamp 到自身片尾，不该重新定位", 0, short.seekCount)
        assertTrue("ENDED 短片应恢复播放", short.isPlaying)
        assertEquals("长片按逻辑位置对齐", 20_000L, ref.positionMs)
    }

    @Test
    fun playAtSyncDoesNotRelocateAnEndedShortSource() {
        // 兄弟路径同源：playAtSync 用的是同一套 target+阈值判定，行为必须一致
        val ref = FakePlayer("video-0", 60_000L, positionMs = 20_000L)
        val short = FakePlayer("video-1", 5_000L, positionMs = 5_000L, isEnded = true)
        val coordinator = PlaybackCoordinator(listOf(ref, short))

        coordinator.playAtSync(20_000L)

        assertEquals("ENDED 短片的目标被 clamp 到自身片尾，不该重新定位", 0, short.seekCount)
        assertTrue("ENDED 短片应恢复播放", short.isPlaying)
    }

    @Test
    fun endedPlayerReseekIsAllowedByDriftCorrection() {
        val short = FakePlayer("video-1", 3_000L, positionMs = 3_000L, isEnded = true)
        val coordinator = PlaybackCoordinator(listOf(short))

        // ENDED 路 drift 纠偏不应被 isReady 门槛跳过
        coordinator.correctDrift(logicalPositionMs = 1_000L, nowMs = 100L)

        assertEquals(1, short.seekCount)
        assertEquals(1_000L, short.positionMs)
    }

    @Test
    fun pendingSeekIsAbandonedAfterSettleTimeout() {
        val stuck = FakePlayer("video-0", 10_000L, settleSeek = false)
        val coordinator = PlaybackCoordinator(listOf(stuck))

        coordinator.seekTo(4_000L, resume = false, nowMs = 100L)
        assertEquals(true, coordinator.hasPendingSeek)

        coordinator.updateSeekProgress(nowMs = 3_000L)
        assertEquals(false, coordinator.hasPendingSeek)

        val fresh = FakePlayer("video-1", 10_000L)
        val next = PlaybackCoordinator(listOf(fresh))
        next.seekTo(5_000L, resume = false, nowMs = 3_100L)
        next.updateSeekProgress(nowMs = 3_200L)

        assertEquals(5_000L, fresh.positionMs)
        assertEquals(false, next.hasPendingSeek)
    }

    @Test
    fun pendingSeekIsAbandonedWhenNoPlayerIsReady() {
        val first = FakePlayer("video-0", 10_000L, isReady = false)
        val second = FakePlayer("video-1", 10_000L, isReady = false)
        val coordinator = PlaybackCoordinator(listOf(first, second))

        coordinator.seekTo(2_000L, resume = true, nowMs = 100L)
        assertTrue(coordinator.hasPendingSeek)

        // 全部未就绪时 updateSeekProgress 无路可 dispatch，但超时后 inFlightSeek
        // 必须被清除：否则 hasPendingSeek 永久为 true，统一恢复播放永不触发（无限加载）。
        coordinator.updateSeekProgress(nowMs = 500L)
        assertTrue(coordinator.hasPendingSeek)

        coordinator.updateSeekProgress(nowMs = 1_000L)
        assertFalse(coordinator.hasPendingSeek)
    }

    @Test
    fun explicitSeekSuppressesImmediateDriftReseek() {
        val first = FakePlayer("video-0", 10_000L, positionMs = 5_000L)
        val coordinator = PlaybackCoordinator(listOf(first))

        // 显式 seek 后 2 秒内：即使漂移巨大也不 reseek（画面不来回跳），用速度微调追上
        coordinator.seekTo(0L, resume = false, nowMs = 100L)
        coordinator.updateSeekProgress(nowMs = 200L)
        first.positionMs = 4_000L // 模拟 seek 后位置又偏离（未完全对齐）
        coordinator.correctDrift(logicalPositionMs = 0L, nowMs = 300L)

        assertEquals(1, first.seekCount) // 只有 seekTo 的那一次，无额外 reseek
    }

    @Test
    fun driftReseekIsAllowedAfterExplicitSeekWindow() {
        val first = FakePlayer("video-0", 10_000L, positionMs = 4_000L)
        val coordinator = PlaybackCoordinator(listOf(first))

        coordinator.seekTo(0L, resume = false, nowMs = 100L)
        coordinator.updateSeekProgress(nowMs = 200L)
        first.positionMs = 4_000L
        coordinator.correctDrift(logicalPositionMs = 0L, nowMs = 2_300L)

        assertEquals(2, first.seekCount)
        assertEquals(0L, first.positionMs)
    }

    @Test
    fun playAtWithinCorrectionRangeDoesNotSeek() {
        val first = FakePlayer("video-0", 10_000L, positionMs = 1_150L)
        val coordinator = PlaybackCoordinator(listOf(first))

        // 与逻辑位置差 150ms：在纠偏阈值内直接播，不 seek（画面不跳）
        coordinator.playAt(1_000L)

        assertTrue(first.isPlaying)
        assertEquals(0, first.seekCount)
        assertEquals(1_150L, first.positionMs)
    }

    @Test
    fun playAtBeyondCorrectionRangeSeeks() {
        val first = FakePlayer("video-0", 10_000L, positionMs = 500L)
        val coordinator = PlaybackCoordinator(listOf(first))

        // 与逻辑位置差 500ms：超过阈值才 seek
        coordinator.playAt(1_000L)

        assertTrue(first.isPlaying)
        assertEquals(1, first.seekCount)
        assertEquals(1_000L, first.positionMs)
    }

    @Test
    fun smallDriftJoinDoesNotSeek() {
        val first = FakePlayer("video-0", 10_000L, positionMs = 1_150L, isPlaying = true)
        val second = FakePlayer("video-1", 10_000L, positionMs = 1_150L)
        val coordinator = PlaybackCoordinator(listOf(first, second))
        coordinator.setActiveSources(setOf("video-0", "video-1"))

        // 与逻辑位置差 150ms：直接加入播放，不 seek
        coordinator.playSourceAt("video-1", 1_000L)

        assertTrue(second.isPlaying)
        assertEquals(0, second.seekCount)
    }

    @Test
    fun largeDriftJoinSeeksToLogicalPosition() {
        val first = FakePlayer("video-0", 10_000L, positionMs = 1_000L, isPlaying = true)
        val second = FakePlayer("video-1", 10_000L)
        val coordinator = PlaybackCoordinator(listOf(first, second))
        coordinator.setActiveSources(setOf("video-0", "video-1"))

        // 与逻辑位置差 400ms：超过阈值才 seek
        coordinator.playSourceAt("video-1", 1_000L)

        assertTrue(second.isPlaying)
        assertEquals(1, second.seekCount)
        assertEquals(1_000L, second.positionMs)
    }

    @Test
    fun allSourcesAreAudibleByDefault() {
        // 单路出声（只让某一路出声）的选择入口已移除 —— 默认即「全部出声」，
        // 每路独立音量/静音仍然生效（那是另一条链，走 setSourceVolume/setSourceMuted）。
        val first = FakePlayer("first", 10_000L)
        val second = FakePlayer("second", 10_000L)
        val coordinator = PlaybackCoordinator(listOf(first, second))

        coordinator.setMuted(false)

        assertEquals(1f, first.volume)
        assertEquals(1f, second.volume)
    }

    @Test
    fun muteSilencesEverySource() {
        val first = FakePlayer("first", 10_000L)
        val second = FakePlayer("second", 10_000L)
        val coordinator = PlaybackCoordinator(listOf(first, second))

        coordinator.setMuted(true)

        assertEquals(0f, first.volume)
        assertEquals(0f, second.volume)
    }

    @Test
    fun perSourceMuteIsIndependentOfGlobalMute() {
        // 单路静音不依赖「选中的音频源」：全局未静音时只有该路无声
        val first = FakePlayer("first", 10_000L)
        val second = FakePlayer("second", 10_000L)
        val coordinator = PlaybackCoordinator(listOf(first, second))

        coordinator.setSourceMuted("first", true)

        assertEquals(0f, first.volume)
        assertEquals(1f, second.volume)
    }

    @Test
    fun playAtResumesDetachedSourceWithoutRealigning() {
        val reference = FakePlayer("video-0", 10_000L, positionMs = 4_000L)
        val detached = FakePlayer("video-1", 10_000L, positionMs = 8_000L)
        val coordinator = PlaybackCoordinator(listOf(reference, detached))
        coordinator.setActiveSources(setOf("video-0", "video-1"))
        coordinator.seekSource("video-1", 8_000L)

        coordinator.playAt(4_000L)

        // detached 路接受全局播放，但保持自身位置不被拉回逻辑位置
        assertTrue(detached.isPlaying)
        assertEquals(8_000L, detached.positionMs)
        // 仅 seekSource 那一次：playAt 不再对 detached 路重新定位
        assertEquals(1, detached.seekCount)
    }

    @Test
    fun seekDetachedToPullsDetachedBackToLoopStartKeepingFlag() {
        val reference = FakePlayer("video-0", 10_000L, positionMs = 4_000L)
        val detached = FakePlayer("video-1", 10_000L, positionMs = 8_000L)
        val coordinator = PlaybackCoordinator(listOf(reference, detached))
        coordinator.setActiveSources(setOf("video-0", "video-1"))
        coordinator.setOffset("video-1", 500L)
        coordinator.seekSource("video-1", 8_000L)

        coordinator.seekDetachedTo(4_000L)

        // 拉回循环起点+offset，但 detached 标记保留（不重回同步集合）
        assertEquals(4_500L, detached.positionMs)
        assertTrue(coordinator.isSourceDetached("video-1"))
    }

    @Test
    fun restoreAllSpeedsToClearsPerSourceOverrides() {
        val reference = FakePlayer("video-0", 10_000L)
        val other = FakePlayer("video-1", 10_000L)
        val coordinator = PlaybackCoordinator(listOf(reference, other))
        coordinator.setActiveSources(setOf("video-0", "video-1"))
        coordinator.setSourcePlaybackSpeed("video-1", 2f)

        coordinator.restoreAllSpeedsTo(1.5f)

        // 全部路回到全局速度，单路覆盖被清除
        assertEquals(1.5f, reference.playbackSpeed)
        assertEquals(1.5f, other.playbackSpeed)
        assertEquals(1.5f, coordinator.sourcePlaybackSpeed("video-1"))
    }

    @Test
    fun seekDetachedSourcesAppliesPositionsAndKeepsDetachedMarks() {
        val reference = FakePlayer("video-0", 60_000L)
        val other = FakePlayer("video-1", 60_000L)
        val coordinator = PlaybackCoordinator(listOf(reference, other))
        coordinator.setActiveSources(setOf("video-0", "video-1"))

        coordinator.seekDetachedSources(mapOf("video-1" to 12_345L), nowMs = 7L)

        assertEquals(12_345L, other.positionMs)
        assertTrue(coordinator.isSourceDetached("video-1"))
        assertFalse(coordinator.isSourceDetached("video-0"))
        // 同步路不受影响（批量落位只动独立路）
        assertEquals(0L, reference.positionMs)
    }

    @Test
    fun queuedDetachedSourceIsPositionedTogetherWithSynchronizedSeek() {
        val reference = FakePlayer("video-0", 60_000L)
        val detached = FakePlayer("video-1", 60_000L)
        val coordinator = PlaybackCoordinator(listOf(reference, detached))
        coordinator.setActiveSources(setOf("video-0", "video-1"))
        coordinator.markSourceDetached("video-1")

        // 恢复路径：先登记独立路落位，再由 seekTo 统一派发
        coordinator.queueDetachedPositions(mapOf("video-1" to 12_345L), nowMs = 7L)
        assertEquals(0, detached.seekCount) // 未派发前不动播放器

        coordinator.seekTo(5_000L, resume = false, nowMs = 7L)

        // 两路在同一拍各 seek 一次（独立路不再旁路提前定位，也不再被重复派发）
        assertEquals(1, detached.seekCount)
        assertEquals(12_345L, detached.positionMs)
        assertEquals(1, reference.seekCount)
        assertTrue(coordinator.isSourceDetached("video-1"))
    }

    @Test
    fun queuedDetachedSourceWithoutSynchronizedPeersIsDispatchedImmediately() {
        val only = FakePlayer("video-0", 60_000L)
        val coordinator = PlaybackCoordinator(listOf(only))
        coordinator.setActiveSources(setOf("video-0"))
        coordinator.markSourceDetached("video-0")

        coordinator.queueDetachedPositions(mapOf("video-0" to 4_200L), nowMs = 1L)

        // 无同步路可挂：seekTo 无事可做，独立路必须立即落位，不能悬着
        assertEquals(1, only.seekCount)
        assertEquals(4_200L, only.positionMs)
    }

    /**
     * 纠偏变速节流：漂移在阈值附近抖动时，速度值不能在连续几拍里反复改写。
     * 每次改速都会让 media3 排空音频处理器链（afterDrainParameters → drainToEndOfStream），
     * 50ms 一拍地来回改＝可听到的破音。
     */
    @Test
    fun driftSpeedChangeIsThrottledWithinDwellWindow() {
        val player = FakePlayer("video-0", 60_000L)
        val coordinator = PlaybackCoordinator(listOf(player))
        coordinator.setActiveSources(setOf("video-0"))

        // 位置领先 200ms（>120ms 且 <250ms）→ 慢下来 0.97x
        player.positionMs = 1_200L
        coordinator.correctDrift(logicalPositionMs = 1_000L, nowMs = 10_000L)
        assertEquals(0.97f, player.playbackSpeed, 0.001f)

        // 紧随其后反向抖动：同一驻留窗口内不得再改（否则音频管线反复 drain）
        player.positionMs = 800L
        coordinator.correctDrift(logicalPositionMs = 1_000L, nowMs = 10_200L)
        assertEquals(0.97f, player.playbackSpeed, 0.001f)

        // 窗口过后漂移落回 20ms 内 → 允许改回基准速
        player.positionMs = 1_000L
        coordinator.correctDrift(logicalPositionMs = 1_000L, nowMs = 10_800L)
        assertEquals(1.0f, player.playbackSpeed, 0.001f)
        assertTrue(coordinator.driftSpeedSkips > 0)
    }

    @Test
    fun setPlaybackSpeedKeepsPerSourceOverrides() {
        // 「改全局速度」只改基准，不得顺手把单路覆盖抹掉：覆盖是那个源自己的意图
        // （旧实现把两者混为一谈的唯一出口是 MainActivity 显式 remove + clearSourceSpeed）
        val reference = FakePlayer("video-0", 10_000L)
        val other = FakePlayer("video-1", 10_000L)
        val coordinator = PlaybackCoordinator(listOf(reference, other))
        coordinator.setActiveSources(setOf("video-0", "video-1"))
        coordinator.setSourcePlaybackSpeed("video-1", 2f)

        coordinator.setPlaybackSpeed(1.25f)

        assertEquals(1.25f, reference.playbackSpeed)
        assertEquals(2f, other.playbackSpeed)
    }

    @Test
    fun clearSourceSpeedDropsOverrideAndKeepsGlobalSpeed() {
        val reference = FakePlayer("video-0", 10_000L)
        val other = FakePlayer("video-1", 10_000L)
        val coordinator = PlaybackCoordinator(listOf(reference, other))
        coordinator.setActiveSources(setOf("video-0", "video-1"))
        coordinator.setSourcePlaybackSpeed("video-1", 2f)
        coordinator.setPlaybackSpeed(1.5f)

        coordinator.clearSourceSpeed("video-1")

        assertEquals(1.5f, other.playbackSpeed)
        assertEquals(1.5f, coordinator.sourcePlaybackSpeed("video-1"))
    }

    @Test
    fun globalSeekDispatchesEachSourceOnceWhileItSettles() {
        // 真实 ExoPlayer 语义：seekTo 后播放器离开 READY 进入 BUFFERING，若干拍后才重新就绪。
        // 位置循环每拍都会调 updateSeekProgress；同一路不得因为「已派发集合在 seek 之后
        // 按 isReady 反查」而被反复重派——每次重派都是 pause+seekTo（解码器 flush）。
        val player = BufferingPlayer("video-0", 10_000L, readyAfterTicks = 3)
        val coordinator = PlaybackCoordinator(listOf(player))

        coordinator.seekTo(1_000L, resume = false, nowMs = 0L)
        repeat(10) { tick ->
            player.tick()
            coordinator.updateSeekProgress(nowMs = tick * 50L)
        }

        assertEquals(1, player.seekCount)
        assertFalse(coordinator.hasPendingSeek)
    }

    /** seekTo 后立即转入未就绪，[readyAfterTicks] 拍之后恢复就绪。 */
    private class BufferingPlayer(
        override val sourceId: String,
        override val durationMs: Long,
        private val readyAfterTicks: Int,
    ) : PlayerController {
        override var isReady: Boolean = true
            private set
        override var isEnded: Boolean = false
        override var isPlaying: Boolean = false
        override var isPlayRequested: Boolean = false
        override var positionMs: Long = 0L
        override var volume: Float = 0f
        override var playbackSpeed: Float = 1f
        var seekCount: Int = 0
            private set
        private var bufferingTicks = 0

        override fun seekTo(positionMs: Long) {
            seekCount += 1
            this.positionMs = positionMs
            isReady = false
            bufferingTicks = readyAfterTicks
        }

        override fun play() { isPlaying = true }
        override fun pause() { isPlaying = false }
        override fun setAudioRenderingEnabled(enabled: Boolean) = Unit

        /** 由断言驱动的一拍推进（模拟播放器后台线程完成重缓冲）。 */
        fun tick() {
            if (!isReady && bufferingTicks > 0) {
                bufferingTicks -= 1
                if (bufferingTicks == 0) isReady = true
            }
        }
    }

    /**
     * 工具条「任一路在播」判定（用户报障：异步档把视频全暂停后工具栏图标不联动）。
     *
     * `isPlaying` 是「用户意图」位，异步档逐路起播/暂停时它不动；UI 必须读实际播放态。
     * 反向验证：把 anySourcePlaying 改成 `playersById.values.first().isPlaying`，多路用例立刻红。
     */
    @Test
    fun anySourcePlayingTrueWhenOnlyOneOfManyIsPlaying() {
        val coordinator = PlaybackCoordinator(listOf(FakePlayer("video-0", 10_000L), FakePlayer("video-1", 10_000L)))

        coordinator.toggleSourcePlay("video-1", logicalPositionMs = 0L)

        assertTrue("只播一路也必须算在播", coordinator.anySourcePlaying())
    }

    @Test
    fun anySourcePlayingFalseAfterAllPausedOneByOne() {
        val coordinator = PlaybackCoordinator(listOf(FakePlayer("video-0", 10_000L), FakePlayer("video-1", 10_000L)))
        coordinator.toggleSourcePlay("video-0", logicalPositionMs = 0L)
        coordinator.toggleSourcePlay("video-1", logicalPositionMs = 0L)

        coordinator.toggleSourcePlay("video-0", logicalPositionMs = 0L)
        coordinator.toggleSourcePlay("video-1", logicalPositionMs = 0L)

        assertFalse("逐路全暂停后必须回落 false（否则图标停在「暂停中」）", coordinator.anySourcePlaying())
    }

    @Test
    fun anySourcePlayingTracksPauseAndPlayAt() {
        val player = FakePlayer("video-0", 10_000L, isPlaying = true)
        val coordinator = PlaybackCoordinator(listOf(player))

        coordinator.pauseAll()
        assertFalse("暂停后不得残留 true", coordinator.anySourcePlaying())

        coordinator.playAt(0L, nowMs = 100L)
        assertTrue("起播后必须为 true", coordinator.anySourcePlaying())
    }

    /**
     * 同步档长按变速只作用于同步集合（用户报障：长按倍数播放传导到独立视频）。
     *
     * 反向验证：把实现换回 `playersById.values.forEach { it.playbackSpeed = speed }`
     * 或让还原走 restoreAllSpeedsTo，本用例立刻红。
     */
    @Test
    fun syncSpeedChangeLeavesDetachedSourceSpeedIntact() {
        val sync = FakePlayer("video-0", 10_000L)
        val detached = FakePlayer("video-1", 10_000L, playbackSpeed = 1.5f)
        val coordinator = PlaybackCoordinator(listOf(sync, detached))
        coordinator.setSourcePlaybackSpeed("video-1", 1.5f)
        coordinator.seekSource("video-1", 0L) // 标记独立

        coordinator.setSyncSpeedsTo(4f)

        assertEquals(4f, sync.playbackSpeed)
        assertEquals("独立路速度不得被长按改动", 1.5f, detached.playbackSpeed)
        assertEquals("独立路的单路速度覆盖不得被清掉", 1.5f, coordinator.sourcePlaybackSpeed("video-1"))

        // 还原：独立路仍保持原值
        coordinator.setSyncSpeedsTo(1f)
        assertEquals(1f, sync.playbackSpeed)
        assertEquals(1.5f, detached.playbackSpeed)
    }

    /**
     * 缓冲期间 ExoPlayer 的 `isPlaying` 为 false，但用户并没有按暂停——UI 必须读 `playWhenReady`。
     *
     * 反向验证：把 isSourcePlaying/anySourcePlaying 退回读 `isPlaying`，本用例立刻红。
     * 真机后果：每次重缓冲时图标闪回「播放」、spinner 在缓冲开始的瞬间自己消失
     * （BufferingIndicatorPolicy.shouldShow 第一个参数就是「在播」）。
     */
    @Test
    fun sourcePlayingSurvivesBufferingBecauseItReadsPlayRequested() {
        val player = FakePlayer("video-0", 10_000L, isPlaying = true)
        val coordinator = PlaybackCoordinator(listOf(player))

        player.isPlaying = false // 缓冲：playWhenReady 仍为 true

        assertTrue("缓冲不算暂停：UI 判据必须读 playWhenReady", coordinator.isSourcePlaying("video-0"))
        assertTrue(coordinator.anySourcePlaying())
    }

    @Test
    fun sourcePlayingFalseAfterRealPause() {
        val player = FakePlayer("video-0", 10_000L, isPlaying = true)
        val coordinator = PlaybackCoordinator(listOf(player))

        coordinator.pauseAll()

        assertFalse("真暂停必须回落 false", coordinator.isSourcePlaying("video-0"))
        assertFalse(coordinator.anySourcePlaying())
    }

    /**
     * **播完不算在播**：ExoPlayer 播到 `STATE_ENDED` 时 `playWhenReady` 仍为 true。
     *
     * 真机报障「工具栏播放按钮不会自动变重播，要手动点一下」的根因：
     *  · 图标恒显「暂停全部」（因为判成在播），不切「重播全部」；
     *  · 第一次点击被 `togglePlayback` 的 `shouldPlay = !anySourcePlayingState` 判成暂停，
     *    用户得点第二下才真重播。
     *
     * 反向验证：把 `isActivelyPlaying()` 里的 `&& !isEnded` 删掉 → 本用例立刻红。
     */
    @Test
    fun endedSourceIsNotPlayingEvenThoughPlayWhenReadyStaysTrue() {
        // 真实 ExoPlayer 播完的现场：playWhenReady 仍为 true，playbackState 变成 ENDED
        val player = FakePlayer("video-0", 10_000L, isPlaying = true)
        player.isEnded = true

        val coordinator = PlaybackCoordinator(listOf(player))

        assertFalse("播完不得算在播（否则工具栏不切重播、首点被判成暂停）", coordinator.isSourcePlaying("video-0"))
        assertFalse(coordinator.anySourcePlaying())
        assertFalse("同步集合判据同理", coordinator.anySyncSourcePlaying())
    }

    /** 播完的判定只针对该路：多路里一路播完、另一路仍在播，整体仍算在播。 */
    @Test
    fun oneEndedAmongPlayingSourcesStillCountsAsPlaying() {
        val ended = FakePlayer("video-0", 10_000L, isPlaying = true).apply { isEnded = true }
        val playing = FakePlayer("video-1", 10_000L, isPlaying = true)
        val coordinator = PlaybackCoordinator(listOf(ended, playing))

        assertFalse(coordinator.isSourcePlaying("video-0"))
        assertTrue("还有一路在播", coordinator.anySourcePlaying())
    }

    /**
     * **重播的 seek 对齐期不得闪回「未播放」**。
     *
     * 用户报障「点重播时按键先显示未播放状态，再显示正常暂停状态」的根因：
     * `dispatchSeek` 定位前必须 `pause()`（把 `playWhenReady` 擦成 false），而 seek 又让路离开
     * `STATE_ENDED`；于是「想播=false + 未播完」在这一瞬被读成未播放。待恢复重播
     * （`seekResumePending`）本身就是要播的意图，与「重缓冲不算暂停」同一条原则。
     *
     * 反向验证：把 `isActivelyPlaying()` 里的 `|| seekResumePending` 删掉 → 本用例立刻红。
     */
    @Test
    fun pendingSeekResumeCountsAsPlayingSoReplayDoesNotFlashPlayIcon() {
        val player = FakePlayer("video-0", 10_000L, isPlaying = true).apply { isEnded = true }
        val coordinator = PlaybackCoordinator(listOf(player))

        // 播完重播：resume=true 走 seek 链（与 MainActivity.togglePlayback 的 seek(0L) 同语义）
        coordinator.seekTo(0L, resume = true, nowMs = 100L)

        assertTrue("seek 对齐期仍算在播，否则按钮闪回播放键", coordinator.isSourcePlaying("video-0"))
        assertTrue(coordinator.anySourcePlaying())
    }

    /**
     * 对照：**用户主动暂停**必须立刻显示暂停（不得被 seekResumePending 残留撑成在播）。
     *
     * 这条防的是上一条修复的反面——暂停路径必须清掉待恢复位。
     */
    @Test
    fun userPauseDuringPendingSeekResumeStillShowsPaused() {
        val player = FakePlayer("video-0", 10_000L, isPlaying = true).apply { isEnded = true }
        val coordinator = PlaybackCoordinator(listOf(player))

        coordinator.seekTo(0L, resume = true, nowMs = 100L)
        coordinator.pauseSync() // 用户点暂停

        assertFalse("用户按了暂停就是暂停", coordinator.isSourcePlaying("video-0"))
        assertFalse(coordinator.anySourcePlaying())
    }

    /**
     * 待恢复重播的意图覆盖**所有会被 `playAt` 起播的路**（含独立路）——既有契约
     * 「位置独立、**播放跟随**」：`playAt` 遍历 `activePlayers()`，独立路也 `play()`。
     *
     * 故这条被单独暂停的独立路在 seek 对齐期读作「在播」是**前瞻正确**的，不是泄漏——
     * 它马上会被 `playAt` 起播；此处若读作暂停，它会在对齐完成时跳一下（暂停→播放）。
     * 前提是用户真按暂停时 `pauseSync`/`pauseAll` 已清掉该位。
     */
    @Test
    fun pendingSeekResumeAnticipatesPlaybackForDetachedSourceToo() {
        val sync = FakePlayer("video-0", 10_000L, isPlaying = true)
        val detached = FakePlayer("video-1", 10_000L, isPlaying = true)
        val coordinator = PlaybackCoordinator(listOf(sync, detached))
        coordinator.setActiveSources(setOf("video-0", "video-1"))
        coordinator.seekSource("video-1", 0L) // 标记独立
        coordinator.pauseSync()
        coordinator.seekTo(1_000L, resume = true, nowMs = 100L)

        coordinator.playAt(1_000L, nowMs = 200L) // 对齐完成后的恢复

        assertTrue("播放跟随位置独立：独立路也会被 playAt 起播", detached.isPlayRequested)
    }

    /**
     * 用户手势（双击中央/单格播放键）只作用同步集合，独立路播放态不受影响。
     *
     * 反向验证：把 pauseSync 换回 `activePlayers()`（全量），本用例立刻红。
     * 真机现象：同步档双击暂停把独立路一起停了（用户报障）。
     */
    @Test
    fun syncPauseAndPlayLeaveDetachedSourceAlone() {
        val sync = FakePlayer("video-0", 10_000L, isPlaying = true)
        val detached = FakePlayer("video-1", 10_000L, isPlaying = true)
        val coordinator = PlaybackCoordinator(listOf(sync, detached))
        coordinator.setActiveSources(setOf("video-0", "video-1"))
        coordinator.seekSource("video-1", 0L) // 标记独立

        coordinator.pauseSync()

        assertFalse(sync.isPlaying)
        assertTrue("独立路不该被同步档暂停带走", detached.isPlaying)

        coordinator.playAtSync(0L, nowMs = 100L)

        assertTrue(sync.isPlaying)
        assertTrue("独立路本来就是播的，保持", detached.isPlaying)
    }

    @Test
    fun pauseAllStillStopsDetachedForTeardown() {
        // 对照组：离场/重建用 pauseAll，必须含独立路（否则退到后台独立路还在响）
        val sync = FakePlayer("video-0", 10_000L, isPlaying = true)
        val detached = FakePlayer("video-1", 10_000L, isPlaying = true)
        val coordinator = PlaybackCoordinator(listOf(sync, detached))
        coordinator.setActiveSources(setOf("video-0", "video-1"))
        coordinator.seekSource("video-1", 0L)

        coordinator.pauseAll()

        assertFalse(sync.isPlaying)
        assertFalse("离场必须停独立路", detached.isPlaying)
    }

    @Test
    fun anySyncSourcePlayingIgnoresDetached() {
        // 取反依据必须与作用域同范围：独立路在播、同步路全停时不能误判为「在播」
        val sync = FakePlayer("video-0", 10_000L, isPlaying = false)
        val detached = FakePlayer("video-1", 10_000L, isPlaying = true)
        val coordinator = PlaybackCoordinator(listOf(sync, detached))
        coordinator.setActiveSources(setOf("video-0", "video-1"))
        coordinator.seekSource("video-1", 0L)

        assertFalse("独立路在播不代表同步集合在播", coordinator.anySyncSourcePlaying())
        assertTrue(coordinator.anySourcePlaying())
    }

    private class FakePlayer(
        override val sourceId: String,
        override val durationMs: Long,
        override var isPlaying: Boolean = false,
        override var positionMs: Long = 0L,
        override var volume: Float = 0f,
        override var playbackSpeed: Float = 1f,
        override var isReady: Boolean = true,
        override var isEnded: Boolean = false,
        private val settleSeek: Boolean = true,
        var seekCount: Int = 0,
        private var audioRenderingEnabled: Boolean = true,
    ) : PlayerController {
        /**
         * `playWhenReady`：与 [isPlaying] 解耦，测试可直接把 isPlaying 置 false 模拟缓冲
         * （真实 ExoPlayer 缓冲时 isPlaying=false 而 playWhenReady 仍为 true）。
         */
        override var isPlayRequested: Boolean = isPlaying

        override fun setAudioRenderingEnabled(enabled: Boolean) {
            audioRenderingEnabled = enabled
        }

        override fun seekTo(positionMs: Long) {
            seekCount += 1
            if (settleSeek) this.positionMs = positionMs
            isEnded = false
        }

        override fun play() {
            isPlaying = true
            isPlayRequested = true
        }

        override fun pause() {
            isPlaying = false
            isPlayRequested = false
        }
    }
    /**
     * 降级路不再被漂移纠偏拽回去（2026-09-12）。
     *
     * 降级 = 该路自己缓冲/解码跟不上，从必须就绪集合剔除。但 coordinator 原先不知道降级，
     * 每 2 秒把它 reseek 一次 → 重新进 BUFFERING → 永回不到 READY。真机 2154 日志：
     * 65 秒 12 次 reseek、该路全程 spinner、累计丢帧 1951（另一路 96）。
     */
    @Test
    fun degradedSourceIsExcludedFromDriftCorrection() {
        val player = FakePlayer("video-1", 60_000L, positionMs = 0L, isReady = true)
        val coordinator = PlaybackCoordinator(listOf(player))

        // 未排除：漂移 1000ms > 250ms → reseek
        coordinator.correctDrift(1_000L, allowReseek = true, nowMs = 10_000L)
        assertTrue("未排除时应触发 reseek", player.seekCount > 0)

        // 排除后：同条件一律不动
        val before = player.seekCount
        coordinator.setExcludedFromSync(setOf("video-1"))
        coordinator.correctDrift(1_000L, allowReseek = true, nowMs = 20_000L)
        assertEquals("降级路不应再被纠偏 seek", before, player.seekCount)

        // 恢复纳入后又能纠偏（先把位置放回漂移状态：上一次 reseek 已把位置追平）
        coordinator.setExcludedFromSync(emptySet())
        player.positionMs = 0L
        coordinator.correctDrift(1_000L, allowReseek = true, nowMs = 40_000L)
        assertTrue("取消排除后应恢复纠偏", player.seekCount > before)
    }

    /**
     * 模拟真机的一轮「拽到目标 → 站不住 → 又落后」（2210 日志里 video-1 每 2 秒一轮）。
     *
     * 必须分两步：先 seek 到目标让 pending 落位被清掉，再落后。否则 `correctDrift` 会停在
     * 「等 pending 目标」那一步直接 return（那正是它不该反复拽同一个目标的设计）。
     *
     * @return 这一轮是否真的发生了 seek
     */
    private fun driftCycle(
        coordinator: PlaybackCoordinator,
        player: FakePlayer,
        logicalMs: Long,
        nowMs: Long,
    ): Boolean {
        player.positionMs = logicalMs - 3_000L
        val before = player.seekCount
        coordinator.correctDrift(logicalMs, allowReseek = true, nowMs = nowMs)
        val seeked = player.seekCount > before
        if (seeked) {
            player.positionMs = logicalMs
            coordinator.correctDrift(logicalMs, allowReseek = true, nowMs = nowMs + 50L)
        }
        return seeked
    }

    /**
     * 反复需要 reseek 的路自动退出纠偏（2026-09-12）。
     *
     * 真机 2210 日志：video-1 每 2 秒被 reseek 一次，**每次都落到了目标**（settle 正常），
     * 但解码跟不上、1~2 秒内又落后回去 —— 永远在「追上 → 落后 → 再拽」的循环里。
     * 每次 reseek 都让它重新进 BUFFERING（真机 690/1505/202ms），并 flush 音频管线。
     * 所以判定不能是「连续 N 次没落进容差」（它每次都落进了），必须是「N 秒内拽了几次」。
     */
    @Test
    fun sourceNeedingFrequentReseekBacksOffFromReseek() {
        val player = FakePlayer("video-1", 60_000L, positionMs = 0L, isReady = true)
        val coordinator = PlaybackCoordinator(listOf(player))

        val results = (0 until 3).map { i ->
            driftCycle(coordinator, player, 3_000L + i * 3_000L, 10_000L + i * 3_000L)
        }
        assertTrue("前三次应正常 reseek", results.all { it })

        // 10 秒窗口内第 4 次：退避，不再拽
        val fourth = driftCycle(coordinator, player, 12_000L, 19_000L)
        assertFalse("窗口内第 4 次不应再 reseek", fourth)
    }

    /** 把进行中的 seek 结算掉（`correctDrift` 在 `inFlightSeek != null` 时会整体跳过）。 */
    private fun settleSeek(coordinator: PlaybackCoordinator, player: FakePlayer, nowMs: Long) {
        repeat(5) { i ->
            player.positionMs = 50_000L
            coordinator.updateSeekProgress(nowMs + i * 20L)
        }
    }

    /** 退避有冷却：期满放行一次，让「当时卡、后来恢复」的路能回来。 */
    @Test
    fun backoffReleasesAfterCooldown() {
        val player = FakePlayer("video-1", 60_000L, positionMs = 0L, isReady = true)
        val coordinator = PlaybackCoordinator(listOf(player))
        repeat(3) { i -> driftCycle(coordinator, player, 3_000L + i * 3_000L, 10_000L + i * 3_000L) }
        assertFalse("先确认已退避", driftCycle(coordinator, player, 12_000L, 19_000L))

        // 让该路落到退避前的 pending 目标（9 秒处），清掉「等 pending」这个前置条件
        player.positionMs = 9_000L
        coordinator.correctDrift(9_000L, allowReseek = true, nowMs = 50_000L)

        assertTrue("冷却期满应放行重试", driftCycle(coordinator, player, 15_000L, 50_100L))
    }

    /** 用户显式重新同步（seekTo）时清退避：那是值得再试一次的时机。 */
    @Test
    fun explicitSeekClearsBackoff() {
        val player = FakePlayer("video-1", 60_000L, positionMs = 0L, isReady = true)
        val coordinator = PlaybackCoordinator(listOf(player))
        repeat(3) { i -> driftCycle(coordinator, player, 3_000L + i * 3_000L, 10_000L + i * 3_000L) }
        assertFalse("先确认已退避", driftCycle(coordinator, player, 12_000L, 19_000L))

        // 显式 seek 清退避；它同时把各路标成「2 秒内不纠偏」，所以从 25 秒后测
        coordinator.seekTo(50_000L, resume = true, nowMs = 20_000L)
        settleSeek(coordinator, player, 20_500L)
        player.positionMs = 50_000L
        coordinator.correctDrift(50_000L, allowReseek = true, nowMs = 25_000L)

        assertTrue("显式 seek 后应恢复纠偏", driftCycle(coordinator, player, 53_000L, 25_100L))
    }

}
