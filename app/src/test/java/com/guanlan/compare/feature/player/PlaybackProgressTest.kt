package com.guanlan.compare.feature.player

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 会话内播放进度的三条纯口径。
 *
 * 判据都从用户表述推出来：「看完的视频跳到下一个视频后变成未看」要修掉；
 * 第二行读数 2026-11-08 从百分比改成「已看/总长」（百分比对长片是 1% = 72 秒，天然跳格），
 * 「未开始」只写总长、播完也只写总长 + 缩略图右上角对勾。
 */
class PlaybackProgressTest {

    /**
     * 换片落地前的 0 是抖动，不许画成 0:00（用户 2026-11-09「来回切时间的数字会闪一下」）。
     */
    @Test
    fun aZeroAfterTheSwitchHoldsTheResumeTargetAndALateZeroIsJitter() {
        // 换片后、续播定位还没落地：播放器报 0，读数要顶住目标位置（用户 2026-11-09 那次闪烁）
        assertEquals(
            "落地前的 0 必须顶住续播目标",
            5_892L,
            positionAfterReport(reportedMs = 0L, shownMs = 0L, pendingTargetMs = 5_892L, sinceItemChangeMs = 200L),
        )
        // 换片到一支没看过的视频：目标就是 0，显示 0 是对的
        assertEquals(
            "没有续播目标时 0 就是从头开始",
            0L,
            positionAfterReport(reportedMs = 0L, shownMs = 13_000L, pendingTargetMs = 0L, sinceItemChangeMs = 200L),
        )
        // 换片很久之后才来的 0 是抖动，保留原读数
        assertEquals(
            "远期的 0 当抖动忽略",
            13_000L,
            positionAfterReport(reportedMs = 0L, shownMs = 13_000L, pendingTargetMs = 0L, sinceItemChangeMs = 5_000L),
        )
        // 真值永远直接采用
        assertEquals(
            "正数直接采用",
            14_000L,
            positionAfterReport(reportedMs = 14_000L, shownMs = 13_000L, pendingTargetMs = 5_892L, sinceItemChangeMs = 200L),
        )
    }

    @Test
    fun sampledPositionIsWhatGetsRecorded() {
        assertEquals("没播不记", 0L, liveProgressToRecord(positionMs = 0L, durationMs = 120_000L))
        assertEquals("普通采样原样记", 42_000L, liveProgressToRecord(42_000L, 120_000L))
    }

    @Test
    fun aSampleAtTheTailCountsAsTheWholeVideo() {
        // 播放器常停在 duration 前一帧，差 1 秒内不记满的话「已看完」永远出不来
        assertEquals(
            "尾部和总长差 1 秒以内按满记",
            120_000L,
            liveProgressToRecord(positionMs = 119_500L, durationMs = 120_000L),
        )
    }

    @Test
    fun theLiveTableFollowsThePlayhead() {
        assertEquals("都没有：仍然是没看过", -1L, mergedProgressMs(snapshotMs = -1L, liveMs = null))
        assertEquals("只有落盘快照", 30_000L, mergedProgressMs(snapshotMs = 30_000L, liveMs = null))
        assertEquals("实时表更新", 60_000L, mergedProgressMs(snapshotMs = 30_000L, liveMs = 60_000L))
        assertEquals(
            // 2026-11-08 改口径：重播一支看完的片子要从 0 重新算，取大者会让读数卡在旧值上
            "实时表比快照小也照用：正在重播",
            12_000L,
            mergedProgressMs(snapshotMs = 30_000L, liveMs = 12_000L),
        )
    }

    @Test
    fun theTimeTextReadsAsWatchedOverTotal() {
        // 第二行读数（B 站写法）：没看过只给总长，看了一部分给「已看/总长」，看完写「已看完」，中间不留空格
        assertEquals("没看过只给总长", "2:00", playlistTimeText(progressMs = 0L, durationMs = 120_000L, isCurrent = false))
        assertEquals(
            "不足 1 秒仍算没看过",
            "2:00",
            playlistTimeText(progressMs = 900L, durationMs = 120_000L, isCurrent = false),
        )
        assertEquals(
            "看了一部分",
            "0:30/2:00",
            playlistTimeText(progressMs = 30_000L, durationMs = 120_000L, isCurrent = false),
        )
        assertEquals(
            "看完的行只留这三个字（总长与体积都不写）",
            "已看完",
            playlistTimeText(progressMs = 120_000L, durationMs = 120_000L, isCurrent = false),
        )
        assertEquals(
            "停在 duration 前一帧也算看完",
            "已看完",
            playlistTimeText(progressMs = 119_600L, durationMs = 120_000L, isCurrent = false),
        )
    }

    @Test
    fun theCurrentRowAlwaysShowsWatchedOverTotal() {
        // 正在播的这一行恒给「已看/总长」：换片瞬间播放头在 0，退化成「只写总长」就会与
        // 「没看过」的行长得一模一样（用户 2026-11-08「切换时会先显示总时长」）
        assertEquals(
            "正在播且刚从 0 开始",
            "0:00/2:00",
            playlistTimeText(progressMs = 0L, durationMs = 120_000L, isCurrent = true),
        )
        assertEquals(
            "正在播且看不到一秒",
            "0:00/2:00",
            playlistTimeText(progressMs = 400L, durationMs = 120_000L, isCurrent = true),
        )
        assertEquals(
            "正在播到一半",
            "0:30/2:00",
            playlistTimeText(progressMs = 30_000L, durationMs = 120_000L, isCurrent = true),
        )
        assertEquals(
            "正在播且已经到尾（在末尾停下不动）",
            "已看完",
            playlistTimeText(progressMs = 120_000L, durationMs = 120_000L, isCurrent = true),
        )
    }

    @Test
    fun theResumePositionSkipsTheStartAndTheEnd() {
        // 续播（用户 2026-11-08 拍板甲）：有进度就接着播，看完的、差一点看完的、几乎没看的都从头
        assertEquals("看了 30 秒接着看", 30_000L, resumePositionMs(progressMs = 30_000L, durationMs = 120_000L))
        assertEquals("不足 1 秒不续播", 0L, resumePositionMs(progressMs = 900L, durationMs = 120_000L))
        assertEquals("已看完从头重看", 0L, resumePositionMs(progressMs = 120_000L, durationMs = 120_000L))
        assertEquals(
            "差 1 秒以内也算看完，从头",
            0L,
            resumePositionMs(progressMs = 119_400L, durationMs = 120_000L),
        )
        assertEquals(
            "总长未知时按位置续播（判不了末尾，但位置是可信的）",
            30_000L,
            resumePositionMs(progressMs = 30_000L, durationMs = 0L),
        )
        assertEquals("没看过从 0 开始", 0L, resumePositionMs(progressMs = -1L, durationMs = 120_000L))
    }

    @Test
    fun watchedCompletedMatchesTheLabel() {
        // 对勾与文案同源：只有真的算「看完」才打勾
        assertTrue(watchedCompleted(progressMs = 120_000L, durationMs = 120_000L))
        assertTrue("停在 duration 前一帧也算看完", watchedCompleted(progressMs = 119_600L, durationMs = 120_000L))
        assertFalse(watchedCompleted(progressMs = 30_000L, durationMs = 120_000L))
        assertFalse("时长未知时打不出这个判据", watchedCompleted(progressMs = 0L, durationMs = 0L))
    }

    @Test
    fun aNaturalTransitionCountsTheWholeVideo() {
        // 短片最容易错：30 秒的片子 28.2 秒跳走，只看采样会记成 94%，用户看到「已看 94%」而不是「已看完」
        assertEquals(
            "自然播完换下一支：按总长记满",
            30_000L,
            progressOnItemTransition(Player.MEDIA_ITEM_TRANSITION_REASON_AUTO, 30_000L, 28_200L),
        )
        assertEquals(
            "循环回到开头同样意味着这一支放到了结尾",
            30_000L,
            progressOnItemTransition(Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT, 30_000L, 28_200L),
        )
        assertEquals(
            "手动换片不算播完，只用最后采样值",
            28_200L,
            progressOnItemTransition(Player.MEDIA_ITEM_TRANSITION_REASON_SEEK, 30_000L, 28_200L),
        )
        assertEquals(
            "队列被改（删/拖）不算播完",
            28_200L,
            progressOnItemTransition(Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED, 30_000L, 28_200L),
        )
        assertEquals(
            "总长未知时退回采样值，不编一个假总长",
            28_200L,
            progressOnItemTransition(Player.MEDIA_ITEM_TRANSITION_REASON_AUTO, 0L, 28_200L),
        )
    }

    @Test
    fun anUnknownDurationStillShowsWhatWasWatched() {
        // 时长读不到就不能编一个假总长，只能说「已看 0:30」；连进度都没有才整段不画
        assertEquals(
            "时长未知只说看了多少",
            "已看 0:30",
            playlistTimeText(progressMs = 30_000L, durationMs = 0L, isCurrent = false),
        )
        assertNull("什么都没看过就不写", playlistTimeText(progressMs = 0L, durationMs = 0L, isCurrent = false))
    }
}
