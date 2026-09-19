package com.guanlan.compare.playback

object ReferencePosition {
    fun logicalPosition(playerPositionMs: Long, referenceOffsetMs: Long, durationMs: Long): Long {
        return LogicalTime.logicalPosition(playerPositionMs, referenceOffsetMs, durationMs)
    }
}
