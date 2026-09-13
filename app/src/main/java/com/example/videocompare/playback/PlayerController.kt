package com.example.videocompare.playback

interface PlayerController {
    val sourceId: String
    val isReady: Boolean
    val isEnded: Boolean
    val durationMs: Long
    var isPlaying: Boolean

    /**
     * 「意图播放」（Media3 的 `playWhenReady`），与 [isPlaying] 不同：
     * 缓冲期间 `playWhenReady` 仍为 true 而 `isPlaying` 为 false。
     *
     * UI 判「这条路现在算不算在播」必须用它——否则缓冲开始的一瞬间 spinner 会自己消失
     * （`BufferingIndicatorPolicy.shouldShow` 的第一个参数就是「在播」，传真实 isPlaying 会永远不成立）。
     */
    var isPlayRequested: Boolean
    var positionMs: Long
    var volume: Float
    var playbackSpeed: Float

    fun setAudioRenderingEnabled(enabled: Boolean)
    fun seekTo(positionMs: Long)
    fun play()
    fun pause()
}
