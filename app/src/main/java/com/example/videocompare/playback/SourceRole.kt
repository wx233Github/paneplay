package com.example.videocompare.playback

enum class SourceRole(val label: String) {
    REF("参考"),
    UPSCALE("超分"),
    INTERPOLATED("补帧"),
}

object SourceRolePolicy {
    fun defaults(count: Int): List<SourceRole> = List(count.coerceIn(0, 4)) { index ->
        when (index) {
            0 -> SourceRole.REF
            1 -> SourceRole.UPSCALE
            else -> SourceRole.INTERPOLATED
        }
    }
}
