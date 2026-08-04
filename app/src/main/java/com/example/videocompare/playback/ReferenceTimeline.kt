package com.example.videocompare.playback

object ReferenceTimeline {
    fun durationMs(referenceSourceId: String, durationsMs: Map<String, Long>): Long {
        return durationsMs[referenceSourceId]?.takeIf { it > 0L } ?: 0L
    }

    fun playerVolume(percent: Int): Float = percent.coerceIn(0, 100) / 100f
}
