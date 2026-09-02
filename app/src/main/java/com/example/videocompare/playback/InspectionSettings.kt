package com.example.videocompare.playback

object InspectionSettings {
    val stepOptionsMs = listOf(100L, 500L, 1_000L)

    fun stepLabel(mode: StepMode, stepMs: Long): String = when (mode) {
        StepMode.TIME -> if (stepMs >= 1_000L) "${stepMs / 1_000L} 秒" else "$stepMs 毫秒"
        StepMode.FRAME -> "逐帧 · $stepMs 毫秒"
    }

    fun audioSourceAfterReferenceChange(
        currentAudioSource: String,
        newReferenceSource: String,
        followsReference: Boolean,
    ): String = if (followsReference && currentAudioSource != "all") newReferenceSource else currentAudioSource
}
