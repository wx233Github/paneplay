package com.guanlan.compare.playback

data class PlaybackUiState(val isPlaying: Boolean) {
    fun afterToggle(): Boolean = !isPlaying
}
