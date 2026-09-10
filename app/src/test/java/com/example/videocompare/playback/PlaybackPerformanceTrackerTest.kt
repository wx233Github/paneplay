package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackPerformanceTrackerTest {
    @Test
    fun renderedFpsIsAvailableAfterFramesArrive() {
        val tracker = PlaybackPerformanceTracker()
        tracker.record(1_000L)
        repeat(25) { tracker.record(2_000L + it * 40L) }

        val telemetry = tracker.snapshot(3_000L, null, false, null)

        assertEquals(true, telemetry.renderedFps != null)
    }

    @Test
    fun trackerCanBeRecreatedForEachLoadedVideo() {
        val tracker = PlaybackPerformanceTracker()
        repeat(30) { tracker.record(1_000L + it * 33L) }

        val telemetry = tracker.snapshot(2_000L, null, false, null)

        assertEquals(30L, telemetry.renderedFrames)
        assertEquals(true, telemetry.renderedFps != null)
    }

    @Test
    fun noRenderedFramesDoesNotReportZeroFps() {
        val telemetry = PlaybackPerformanceTracker().snapshot(2_000L, null, false, null)

        assertEquals(null, telemetry.renderedFps)
    }

    @Test
    fun fpsIsFrozenInsteadOfDecayingWhileIdle() {
        val tracker = PlaybackPerformanceTracker()
        repeat(30) { tracker.record(1_000L + it * 33L) }
        val playing = tracker.snapshot(2_000L, null, false, null).renderedFps
        val idleAWhile = tracker.snapshot(2_400L, null, false, null).renderedFps

        assertEquals(playing, idleAWhile)
    }

    @Test
    fun fpsBecomesStaleAfterLongIdle() {
        val tracker = PlaybackPerformanceTracker()
        repeat(30) { tracker.record(1_000L + it * 33L) }
        tracker.snapshot(2_000L, null, false, null)

        assertEquals(null, tracker.snapshot(4_000L, null, false, null).renderedFps)

        tracker.record(4_100L)
        tracker.record(4_133L)
        assertEquals(true, tracker.snapshot(4_300L, null, false, null).renderedFps != null)
    }

    @Test
    fun trackerRecreationDoesNotReportAbsurdFps() {
        // tracker 重建后 rendered 从 0 重新累计。首个样本若把「最近一帧时刻」当窗口起点，
        // deltaMs 会塌成 1ms 而 deltaRendered 是重建后全部帧 → 报出 800000fps 这种假值。
        val tracker = PlaybackPerformanceTracker()
        repeat(800) { tracker.record(1_000L) }

        assertEquals(null, tracker.snapshot(1_001L, null, false, null).renderedFps)
    }

    @Test
    fun firstSampleUsesFirstFrameAsWindowStart() {
        // 首个样本的窗口 = 首帧时刻 → 现在，得到的是真实平均帧率而不是瞬时塌缩值
        val tracker = PlaybackPerformanceTracker()
        repeat(30) { tracker.record(1_000L + it * 33L) } // 1.0s ~ 1.957s，约 30fps

        val fps = tracker.snapshot(2_000L, null, false, null).renderedFps

        assertEquals(true, fps != null && fps > 20f && fps < 40f)
    }
}
