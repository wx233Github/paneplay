package com.example.videocompare.playback

object PlaybackAction {
    fun playPosition(logicalPositionMs: Long, durationMs: Long): Long {
        return if (durationMs > 0L && logicalPositionMs >= durationMs) 0L else logicalPositionMs
    }
}
