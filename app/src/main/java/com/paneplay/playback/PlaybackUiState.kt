package com.paneplay.playback

data class PlaybackUiState(
    val isPlaying: Boolean
) {
    fun afterToggle(): Boolean = !isPlaying
}
