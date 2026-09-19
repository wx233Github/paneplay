package com.guanlan.compare.playback

object OffsetInput {
    fun parse(value: String): Long? = value.trim().toLongOrNull()
}
