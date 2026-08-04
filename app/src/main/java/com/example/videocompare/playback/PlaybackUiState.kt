package com.example.videocompare.playback

data class PlaybackUiState(val isPlaying: Boolean) {
    fun afterToggle(): Boolean = !isPlaying
}
