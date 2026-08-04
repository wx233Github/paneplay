package com.example.videocompare.playback

enum class SourceRole(val label: String) {
    REF("参考"),
    UPSCALE("超分"),
    INTERPOLATED("补帧"),
}

object SourceRolePolicy {
    fun defaults(count: Int): List<SourceRole> = emptyList()
}
