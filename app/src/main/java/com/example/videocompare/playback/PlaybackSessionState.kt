package com.example.videocompare.playback

data class PlaybackSessionState(
    val isPlaying: Boolean,
    val positionMs: Long,
    val seekPositionMs: Long? = null,
) {
    val isSeeking: Boolean
        get() = seekPositionMs != null

    val displayPositionMs: Long
        get() = seekPositionMs ?: positionMs

    fun beginSeek(): PlaybackSessionState = copy(seekPositionMs = positionMs)

    fun updateSeek(positionMs: Long): PlaybackSessionState =
        copy(seekPositionMs = positionMs.coerceAtLeast(0L))

    fun commitSeek(): PlaybackSessionState = copy(seekPositionMs = null)

    fun cancelSeek(): PlaybackSessionState = copy(seekPositionMs = null)
}
