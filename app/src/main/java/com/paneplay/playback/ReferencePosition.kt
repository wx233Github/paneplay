package com.paneplay.playback

object ReferencePosition {
    fun logicalPosition(playerPositionMs: Long, referenceOffsetMs: Long, durationMs: Long): Long = LogicalTime.logicalPosition(playerPositionMs, referenceOffsetMs, durationMs)
}
