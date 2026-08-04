package com.example.videocompare.playback

interface PlayerController {
    val sourceId: String
    val isReady: Boolean
    val isEnded: Boolean
    val durationMs: Long
    var isPlaying: Boolean
    var positionMs: Long
    var volume: Float
    var playbackSpeed: Float

    fun setAudioRenderingEnabled(enabled: Boolean)
    fun seekTo(positionMs: Long)
    fun play()
    fun pause()
}
