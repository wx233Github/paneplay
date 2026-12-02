package com.paneplay.playback

object ReferenceTimeline {
    fun durationMs(referenceSourceId: String, durationsMs: Map<String, Long>): Long = durationsMs[referenceSourceId]?.takeIf { it > 0L } ?: 0L

    fun playerVolume(percent: Int): Float = percent.coerceIn(0, 100) / 100f
}
