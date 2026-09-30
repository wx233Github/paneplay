package com.guanlan.compare

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 门：槽位复用前必须换掉**已 `release()`** 的播放器实例。
 *
 * ## 缺陷形态（真机报障「添加视频后无法播放」，只有「删除→撤回过期→补路」这条路径踩）
 *
 * `rebuildPlayersForSlots` 原判据是 `if (player.mediaItemCount == 0)`，即「这槽还没挂过
 * 媒体才挂载」。它默认 `release()` 过的播放器是空壳——**实测不成立**：
 *
 * ```
 * PROBE release: before=1 after=1 isReleased=true
 * ```
 *
 * `ExoPlayerImpl.release()` 不写 `playbackInfo.timeline`（反汇编核对：release 全部引用
 * 符号里 timeline 只有读取），故 `mediaItemCount` 保留旧值 → 判据恒 false → 挂载被
 * 静默跳过 → 新路永不加载。
 *
 * ## 门在判什么
 *
 * 用**真实 ExoPlayer**（Robolectric 可构造）复现「挂过媒体 → release」，断言：
 * 1. release 后 `mediaItemCount` 仍非 0（缺陷赖以成立的机制本身）；
 * 2. [releasedPlayerSlots] 必须把它识别出来（修复的判据）；
 * 3. 未被释放的实例不得被误判（防过度重建——重建正常实例会让其表面重挂，黑 80~150ms）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReleasedPlayerSlotTest {

    private fun anyUri() = MediaItem.fromUri("file:///android_asset/does-not-need-to-exist.mp4")

    private fun newPlayer(): ExoPlayer {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        return ExoPlayer.Builder(ctx).build()
    }

    /** 机制门：`release()` 不清 timeline，故 `mediaItemCount` 仍是旧值。 */
    @Test
    fun releaseDoesNotClearMediaItemCount() {
        val player = newPlayer()
        player.setMediaItem(anyUri())
        assertEquals("前提：挂上媒体项后 count=1", 1, player.mediaItemCount)

        player.release()

        assertTrue("release 后 isReleased 必须为 true", player.isReleased)
        assertEquals(
            "release() 不清 timeline，mediaItemCount 仍是旧值——" +
                "这正是 `mediaItemCount == 0` 判据会静默跳过挂载的机制。",
            1,
            player.mediaItemCount,
        )
    }

    /** 修复判据门：已释放的实例必须被识别出来（否则不会被替换 → 缺陷复现）。 */
    @Test
    fun releasedSlotsAreDetected() {
        val released = newPlayer().apply { setMediaItem(anyUri()); release() }
        val alive = newPlayer().apply { setMediaItem(anyUri()) }

        val slots = releasedPlayerSlots(listOf(alive, released, alive))

        assertEquals("必须且只能识别出被 release 的那一格", listOf(1), slots)
    }

    /** 反向保护：正常实例不得被误判（误判会重建实例 → 表面重挂 → 黑帧）。 */
    @Test
    fun liveSlotsAreNotDetected() {
        val alive = newPlayer().apply { setMediaItem(anyUri()) }

        val slots = releasedPlayerSlots(listOf(alive, alive, alive))

        assertTrue("未释放的实例一个都不能被判为待替换", slots.isEmpty())
        assertFalse("正常实例不得被视为已释放", alive.isReleased)
    }
}
