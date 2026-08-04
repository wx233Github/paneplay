package com.example.videocompare.playback

object PlaybackStartPolicy {
    fun canStart(activeSourceIds: Set<String>, readyStates: Map<String, Boolean>): Boolean =
        activeSourceIds.isNotEmpty() && activeSourceIds.all { readyStates[it] == true }
}
