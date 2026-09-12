package com.example.videocompare.feature.compare

object VideoOverlayPolicy {
    /** 开关开启即显示视频标识与参数；播放中不隐藏，REF/CMP 标签常驻可随时点选。 */
    fun shouldShow(isEnabled: Boolean): Boolean = isEnabled

    /**
     * 「独立」标识的三态规则（2026-09-12 拍板）：它不再被并进视频标识开关——
     *  - 视频标识开：并入标识条那一行常显（不是跟着控件显隐）
     *  - 视频标识关：跟视频控件一起显隐（控件在才有）
     * 无独立标记时整枚不渲染。
     */
    fun shouldShowDetachedBadge(isEnabled: Boolean, detached: Boolean, controlsVisible: Boolean): Boolean =
        detached && (isEnabled || controlsVisible)
}
