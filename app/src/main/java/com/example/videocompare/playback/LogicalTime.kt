package com.example.videocompare.playback

object LogicalTime {
    fun playerPosition(logicalPositionMs: Long, offsetMs: Long, durationMs: Long): Long {
        val position = logicalPositionMs + offsetMs
        return if (durationMs <= 0L) position.coerceAtLeast(0L) else position.coerceIn(0L, durationMs)
    }

    fun logicalPosition(playerPositionMs: Long, offsetMs: Long, durationMs: Long): Long {
        val position = playerPositionMs - offsetMs
        return if (durationMs <= 0L) position.coerceAtLeast(0L) else position.coerceIn(0L, durationMs)
    }
}
