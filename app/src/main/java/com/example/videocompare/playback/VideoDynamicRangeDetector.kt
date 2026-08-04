package com.example.videocompare.playback

object VideoDynamicRangeDetector {
    fun detect(
        mimeType: String?,
        codecString: String?,
        hdrTransfer: Boolean,
        dolbyVisionProfile: Boolean = false,
    ): VideoDynamicRange {
        val codec = codecString.orEmpty().lowercase()
        val mime = mimeType.orEmpty().lowercase()
        return when {
            dolbyVisionProfile || mime.contains("dolby") || codec.contains("dvhe") || codec.contains("dvh1") || codec.contains("dva1") ->
                VideoDynamicRange.DOLBY_VISION
            hdrTransfer -> VideoDynamicRange.HDR
            mime.startsWith("video/") -> VideoDynamicRange.SDR
            else -> VideoDynamicRange.UNKNOWN
        }
    }
}
