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
}
