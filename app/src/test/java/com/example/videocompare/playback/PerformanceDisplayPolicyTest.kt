package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class PerformanceDisplayPolicyTest {
    @Test
    fun notReadyPlayerDoesNotExposeDrift() {
        val display = PerformanceDisplayPolicy.build(
            performance = null,
            telemetry = PlaybackTelemetry(isBuffering = true),
            sync = SyncTelemetry(driftMs = 4_269L),
            sourceFps = 25f,
            isReady = false,
            isPlaying = false,
        )

        assertEquals("--", display.drift)
        assertEquals("--", display.actualFps)
        assertEquals("缓冲", display.state)
    }

    @Test
    fun readyPlayerShowsAllPerformanceFields() {
        val display = PerformanceDisplayPolicy.build(
            performance = PerformanceSessionState()
                .record(PerformanceSample(0L, actualFps = 24f, sourceFps = 25f, droppedFrames = 2L)),
            telemetry = PlaybackTelemetry(renderedFrames = 120L, droppedFrames = 2L, skippedFrames = 1L),
            sync = SyncTelemetry(driftMs = 12L),
            sourceFps = 25f,
            isReady = true,
            isPlaying = true,
        )

        assertEquals("24.0", display.actualFps)
        assertEquals("25", display.sourceFps)
        assertEquals("2", display.droppedFrames)
        assertEquals("1", display.skippedFrames)
        assertEquals("+12ms", display.drift)
        assertEquals("正常", display.state)
    }

    @Test
    fun detachedSourceHidesDriftCapsuleInsteadOfMeaninglessValue() {
        // 单路脱同步后与参考路无对齐关系，漂移无意义：不显示（拍板：「独立」只在徽章一处）
        val display = PerformanceDisplayPolicy.build(
            performance = null,
            telemetry = PlaybackTelemetry(renderedFrames = 120L),
            sync = SyncTelemetry(driftMs = 300_000L, peakDriftMs = 300_000L, detached = true),
            sourceFps = 25f,
            isReady = true,
            isPlaying = true,
        )

        assertEquals("--", display.drift)
        assertEquals("--", display.correction)
    }

    @Test
    fun readyPlayerFallsBackToLatestTelemetryFpsBeforePerformanceSampleArrives() {
        val display = PerformanceDisplayPolicy.build(
            performance = PerformanceSessionState(),
            telemetry = PlaybackTelemetry(renderedFps = 29.7f),
            sync = SyncTelemetry(),
            sourceFps = 30f,
            isReady = true,
            isPlaying = true,
        )

        assertEquals("29.7", display.actualFps)
    }
}
