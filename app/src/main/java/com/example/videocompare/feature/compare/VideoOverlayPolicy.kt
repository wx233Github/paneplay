package com.example.videocompare.feature.compare

object VideoOverlayPolicy {
    /** 开关开启即显示视频标识与参数；播放中不隐藏，REF/CMP 标签常驻可随时点选。 */
    fun shouldShow(isEnabled: Boolean): Boolean = isEnabled
}
