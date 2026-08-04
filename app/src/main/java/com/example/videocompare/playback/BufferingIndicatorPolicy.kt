package com.example.videocompare.playback

import androidx.media3.common.Player

object BufferingIndicatorPolicy {
    fun shouldShow(isPlaying: Boolean, isSeeking: Boolean, playbackState: Int): Boolean =
        isPlaying && !isSeeking && playbackState == Player.STATE_BUFFERING
}
