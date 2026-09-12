package com.example.videocompare.playback

enum class VideoDynamicRange {
    SDR,
    /** ST2084 (PQ)：HDR10/_hdr10+ 传输函数 */
    HDR10,
    /** Hybrid Log-Gamma */
    HLG,
    DOLBY_VISION,
    UNKNOWN,
}

object VideoDynamicRangeDetector {
    /**
     * hdr10Transfer / hlgTransfer：KEY_COLOR_TRANSFER 是否为 ST2084(PQ)/HLG。
     * 用布尔而非原始值传入，避免 playback 层依赖 android.media。
     * 不接受 KEY_PROFILE 证据：CodecProfileLevel 常量数值空间按 MIME 分族
     * （HEVCProfileMain=1 与 DolbyVisionProfileDvavSe=1 撞车），profile 单独判 DV 必误判。
     */
    fun detect(
        mimeType: String?,
        codecString: String?,
        hdr10Transfer: Boolean,
        hlgTransfer: Boolean,
    ): VideoDynamicRange {
        val codec = codecString.orEmpty().lowercase()
        val mime = mimeType.orEmpty().lowercase()
        return when {
            mime.contains("dolby") || codec.contains("dvhe") || codec.contains("dvh1") || codec.contains("dva1") ->
                VideoDynamicRange.DOLBY_VISION
            hdr10Transfer -> VideoDynamicRange.HDR10
            hlgTransfer -> VideoDynamicRange.HLG
            mime.startsWith("video/") -> VideoDynamicRange.SDR
            else -> VideoDynamicRange.UNKNOWN
        }
    }
}
