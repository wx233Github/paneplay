package com.example.videocompare.playback

object InspectionSettings {
    /** 时间模式档位（毫秒）：5/10/30/60 秒，长距离快速扫 */
    val stepTimeOptionsMs = listOf(5_000L, 10_000L, 30_000L, 60_000L)
    /** 逐帧模式档位（帧数）：精细逐场景 */
    val stepFrameOptions = listOf(1, 3, 5, 10)

    fun stepLabel(mode: StepMode, stepMs: Long, stepFrames: Int): String = when (mode) {
        StepMode.TIME -> "${stepMs / 1_000L} 秒"
        StepMode.FRAME -> "逐帧 · $stepFrames 帧"
    }

    fun audioSourceAfterReferenceChange(
        currentAudioSource: String,
        newReferenceSource: String,
        followsReference: Boolean,
    ): String = if (followsReference && currentAudioSource != "all") newReferenceSource else currentAudioSource
}
