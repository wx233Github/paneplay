package com.example.videocompare.playback

enum class VideoPlaybackDecision {
    PLAY,
    BLOCK_DOLBY_VISION,
    CONSERVATIVE,
}

object VideoPlaybackDecisionPolicy {
    fun forDevice(
        dynamicRange: VideoDynamicRange,
        decoderAvailable: Boolean,
        displaySupportsDolbyVision: Boolean = true,
    ): VideoPlaybackDecision =
        when {
            dynamicRange == VideoDynamicRange.DOLBY_VISION && (!decoderAvailable || !displaySupportsDolbyVision) -> VideoPlaybackDecision.BLOCK_DOLBY_VISION
            dynamicRange in setOf(VideoDynamicRange.HDR10, VideoDynamicRange.HLG, VideoDynamicRange.DOLBY_VISION) -> VideoPlaybackDecision.CONSERVATIVE
            else -> VideoPlaybackDecision.PLAY
        }
}
