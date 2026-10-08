package com.guanlan.compare.feature.player

import androidx.media3.common.Player
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 单视频播放态的判据门（纯函数，不需要设备与 Robolectric）。
 *
 * 与工作区同一口径（见 `docs/rules-playback.md`「播放与同步」那条）：**读请求不读出帧，
 * 但必须排除播完**。四条各自能区分两态，反向验证见各 message。
 */
class SingleVideoPlayStateTest {

    @Test
    fun bufferingStillCountsAsPlaying() {
        assertTrue(
            "缓冲期必须算「在播」：这条正是它与 `ExoPlayer.isPlaying` 的分水岭 —— " +
                "读出帧会让缓冲时按钮闪回「播放」，用户以为被暂停了",
            isSingleVideoPlaying(playWhenReady = true, playbackState = Player.STATE_BUFFERING),
        )
        assertTrue(
            "READY + 请求播放 = 在播",
            isSingleVideoPlaying(playWhenReady = true, playbackState = Player.STATE_READY),
        )
    }

    @Test
    fun endedIsNotPlayingEvenThoughTheRequestIsStillTrue() {
        assertFalse(
            "播完必须算「不在播」：`playWhenReady` 在 STATE_ENDED 后仍为 true（它是意图不是出帧），" +
                "只读它会让播完的片子一直显示「暂停」，点一下什么都不会发生",
            isSingleVideoPlaying(playWhenReady = true, playbackState = Player.STATE_ENDED),
        )
    }

    @Test
    fun pausedOrIdleIsNotPlaying() {
        assertFalse(
            "用户暂停后（playWhenReady=false）不论 playbackState 是什么都不算在播",
            isSingleVideoPlaying(playWhenReady = false, playbackState = Player.STATE_READY),
        )
        assertFalse(
            "还没 prepare 的 IDLE 也不算在播",
            isSingleVideoPlaying(playWhenReady = false, playbackState = Player.STATE_IDLE),
        )
    }
}
