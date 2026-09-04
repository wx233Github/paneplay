package com.example.videocompare.playback

object VideoDynamicRangeDetector {
    /**
     * hdr10Transfer / hlgTransfer：KEY_COLOR_TRANSFER 是否为 ST2084(PQ)/HLG。
     * 用布尔而非原始值传入，避免 playback 层依赖 android.media。
     */
    fun detect(
        mimeType: String?,
        codecString: String?,
        hdr10Transfer: Boolean,
        hlgTransfer: Boolean,
        dolbyVisionProfile: Boolean = false,
    ): VideoDynamicRange {
        val codec = codecString.orEmpty().lowercase()
        val mime = mimeType.orEmpty().lowercase()
        return when {
            dolbyVisionProfile || mime.contains("dolby") || codec.contains("dvhe") || codec.contains("dvh1") || codec.contains("dva1") ->
                VideoDynamicRange.DOLBY_VISION
            hdr10Transfer -> VideoDynamicRange.HDR10
            hlgTransfer -> VideoDynamicRange.HLG
            mime.startsWith("video/") -> VideoDynamicRange.SDR
            else -> VideoDynamicRange.UNKNOWN
        }
    }
}
