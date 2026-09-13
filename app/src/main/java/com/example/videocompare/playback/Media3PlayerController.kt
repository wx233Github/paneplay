package com.example.videocompare.playback

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.PlaybackParameters

class Media3PlayerController(
    override val sourceId: String,
    private val player: Player,
) : PlayerController {
    override val isReady: Boolean
        get() = player.playbackState == Player.STATE_READY

    override val isEnded: Boolean
        get() = player.playbackState == Player.STATE_ENDED

    override val durationMs: Long
        get() = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L

    override var isPlaying: Boolean
        get() = player.isPlaying
        set(value) {
            player.playWhenReady = value
        }

    override var isPlayRequested: Boolean
        get() = player.playWhenReady
        set(value) {
            player.playWhenReady = value
        }

    override var positionMs: Long
        get() = player.currentPosition
        set(value) = seekTo(value)

    override var volume: Float
        get() = player.volume
        set(value) {
            player.volume = value
        }

    override var playbackSpeed: Float
        get() = player.playbackParameters.speed
        set(value) {
            player.playbackParameters = PlaybackParameters(value)
        }

    override fun setAudioRenderingEnabled(enabled: Boolean) {
        // 非音频源路禁用音轨渲染，避免多路 AudioTrack 写回压阻塞播放器导致缓冲；
        // 音频源路保留音轨，volume 由协调器单独控制。
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, !enabled)
            .build()
    }

    override fun seekTo(positionMs: Long) {
        player.seekTo(positionMs)
    }

    override fun play() {
        player.play()
    }

    override fun pause() {
        player.pause()
    }
}
