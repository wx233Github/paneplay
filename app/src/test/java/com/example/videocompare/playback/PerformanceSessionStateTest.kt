package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceSessionStateTest {
    @Test
    fun oneBadSampleDoesNotChangeStatus() {
        val state = PerformanceSessionState()

        val updated = state.record(PerformanceSample(atMs = 1_000L, actualFps = 20f, sourceFps = 30f))

        assertEquals(PerformanceStatus.NORMAL, updated.status)
    }

    @Test
    fun sustainedDriftChangesStatusAfterTwoSeconds() {
        val state = PerformanceSessionState()
            .record(PerformanceSample(atMs = 0L, actualFps = 30f, sourceFps = 30f, driftMs = 120L))

        val updated = state.record(
            PerformanceSample(atMs = 2_000L, actualFps = 30f, sourceFps = 30f, driftMs = 120L),
        )

        assertEquals(PerformanceStatus.ERROR, updated.status)
    }

    @Test
    fun resetClearsRuntimeCountersAndStatus() {
        val state = PerformanceSessionState()
            .record(PerformanceSample(atMs = 0L, actualFps = 30f, sourceFps = 30f, droppedFrames = 4L))

        val reset = state.reset()

        assertEquals(0L, reset.totalDroppedFrames)
        assertEquals(0L, reset.totalRenderedFrames)
        assertTrue(reset.samples.isEmpty())
        assertEquals(PerformanceStatus.NORMAL, reset.status)
    }

    @Test
    fun droppedFrameCounterUsesDeltaFromPlayerTelemetry() {
        val state = PerformanceSessionState()
            .record(PerformanceSample(atMs = 0L, droppedFrames = 4L))
            .record(PerformanceSample(atMs = 100L, droppedFrames = 4L))

        assertEquals(4L, state.totalDroppedFrames)
    }

    @Test
    fun nonConsecutiveBadSamplesDoNotEnterWarning() {
        val state = PerformanceSessionState()
            .record(PerformanceSample(atMs = 0L, actualFps = 20f, sourceFps = 30f))
            .record(PerformanceSample(atMs = 1_000L, actualFps = 30f, sourceFps = 30f))
            .record(PerformanceSample(atMs = 2_000L, actualFps = 20f, sourceFps = 30f))

        assertEquals(PerformanceStatus.NORMAL, state.status)
    }

    @Test
    fun displayedFpsUsesLatestCumulativeSample() {
        val state = PerformanceSessionState()
            .record(PerformanceSample(atMs = 0L, actualFps = 30f))
            .record(PerformanceSample(atMs = 1_000L, actualFps = 28f))

        assertEquals(28f, state.averageActualFps)
    }

    @Test
    fun renderedFrameTotalUsesPlayerCounterDelta() {
        val state = PerformanceSessionState()
            .record(PerformanceSample(0L, actualFps = 30f, renderedFrames = 10L))
            .record(PerformanceSample(100L, actualFps = 30f, renderedFrames = 12L))

        assertEquals(12L, state.totalRenderedFrames)
    }
}
