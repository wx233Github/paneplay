package com.guanlan.compare.feature.compare

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「播完显示重播」的门。
 *
 * 判据从需求推导，不从实现反推：
 *  1. 视频播放结束后必须出现重播入口 → `shouldRevealControlsOnEnded` 在「已播完」时为真；
 *  2. 用户拍板「自动重播开启时不显示重播钮」→ 开关开时两处判定都必须为假（此时在循环，没有停留态）；
 *  3. 用户拍板「单路播完显示该路、全部播完再显示全局」→ 单路判定只看本路、全局判定只看 allEnded，
 *     两者不互相要求（异步档一路播完时全局键仍必须是「播放全部」，不能抢跑成重播）。
 */
class ReplayEntryPolicyTest {

    @Test
    fun endedSourceRevealsReplayEntry() {
        assertTrue(
            "视频播完后必须露出控制层，否则中央那枚重播键不在屏幕上（用户报障根因）",
            ReplayEntryPolicy.shouldRevealControlsOnEnded(isEnded = true, autoReplay = false),
        )
    }

    @Test
    fun playingSourceDoesNotForceControlsVisible() {
        // 反向：未播完时不得强制显露，否则控制层永远关不掉、压住画面
        assertFalse(
            ReplayEntryPolicy.shouldRevealControlsOnEnded(isEnded = false, autoReplay = false),
        )
    }

    @Test
    fun autoReplaySuppressesTileReplayEntry() {
        // 用户拍板：自动重播开启时不显示重播钮（正在循环，没有停留态）
        assertFalse(
            ReplayEntryPolicy.shouldRevealControlsOnEnded(isEnded = true, autoReplay = true),
        )
    }

    @Test
    fun autoReplaySuppressesGlobalReplayLabel() {
        assertFalse(ReplayEntryPolicy.isGlobalReplay(allEnded = true, autoReplay = true))
        assertEquals(
            "自动重播开时工具栏不得说重播",
            "播放全部",
            ReplayEntryPolicy.globalPlayLabel(allEnded = true, autoReplay = true, anySourcePlaying = false),
        )
    }

    @Test
    fun allEndedTurnsToolbarKeyIntoGlobalReplay() {
        assertTrue(ReplayEntryPolicy.isGlobalReplay(allEnded = true, autoReplay = false))
        assertEquals(
            "重播全部",
            ReplayEntryPolicy.globalPlayLabel(allEnded = true, autoReplay = false, anySourcePlaying = false),
        )
    }

    @Test
    fun partialEndedKeepsToolbarAsPlayAll() {
        // 用户拍板：单路播完只显示该路的钮，全局入口不得抢跑。
        // 否则异步档一路播完，工具栏就会说「重播全部」——而此刻点下去会播放其余未播完的路。
        assertFalse(ReplayEntryPolicy.isGlobalReplay(allEnded = false, autoReplay = false))
        assertEquals(
            "播放全部",
            ReplayEntryPolicy.globalPlayLabel(allEnded = false, autoReplay = false, anySourcePlaying = false),
        )
    }

    @Test
    fun playingStateTakesPriorityOverStaleAllEnded() {
        // 真在播时按「暂停」显示：点重播那一刻 seek(0) 已让路离开 ENDED（isEnded=false），
        // 而 allEndedState 要到下一拍才刷新，两值短暂同真。此时若按 allEnded 显示，
        // 按钮会一瞬间说「重播全部」而实际已经在播。
        //
        // ⚠ 这条守卫**不是**「播完不切重播」的原因——真机上全播完后 anySourcePlaying 仍为 true
        // 是上游谓词的缺陷（playWhenReady 在 STATE_ENDED 后仍为 true），已在
        // PlaybackCoordinator.isActivelyPlaying() 修掉，并由此处「在播优先」暴露得更久。
        assertFalse(
            "在播时不得说重播",
            ReplayEntryPolicy.isGlobalReplay(allEnded = true, autoReplay = false, anySourcePlaying = true),
        )
        assertEquals(
            "暂停全部",
            ReplayEntryPolicy.globalPlayLabel(allEnded = true, autoReplay = false, anySourcePlaying = true),
        )
    }

    /** 全播完（且无路在播）必须切「重播全部」——这条就是用户报障的正题。 */
    @Test
    fun allEndedWithNothingPlayingBecomesReplay() {
        assertTrue(
            "全播完必须切重播（真机上曾因 anySourcePlaying 恒 true 而永不切换）",
            ReplayEntryPolicy.isGlobalReplay(allEnded = true, autoReplay = false, anySourcePlaying = false),
        )
        assertEquals(
            "重播全部",
            ReplayEntryPolicy.globalPlayLabel(allEnded = true, autoReplay = false, anySourcePlaying = false),
        )
    }
}
