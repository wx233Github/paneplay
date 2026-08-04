package com.example.videocompare.playback

class SeekRequestPolicy {
    private var pendingPositionMs: Long? = null

    fun submit(positionMs: Long) {
        pendingPositionMs = positionMs.coerceAtLeast(0L)
    }

    fun takeLatest(): Long? = pendingPositionMs.also { pendingPositionMs = null }
}
