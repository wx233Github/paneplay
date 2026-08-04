package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncTelemetryTest {
    @Test
    fun recordsCurrentAndPeakDrift() {
        val first = SyncTelemetryCalculator.update(35L, 0L, 0L)
        val second = SyncTelemetryCalculator.update(-18L, 0L, first.peakDriftMs)

        assertEquals(35L, first.driftMs)
        assertEquals(35L, second.peakDriftMs)
    }

    @Test
    fun exposesCorrectionStateForLargeDrift() {
        val state = SyncTelemetryCalculator.update(300L, 0L, 0L)

        assertEquals(SyncCorrectionState.RESEEK, state.correctionState)
    }
}
