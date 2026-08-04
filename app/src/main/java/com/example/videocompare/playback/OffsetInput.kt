package com.example.videocompare.playback

object OffsetInput {
    fun parse(value: String): Long? = value.trim().toLongOrNull()
}
