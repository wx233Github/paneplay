package com.paneplay.playback

object OffsetInput {
    fun parse(value: String): Long? = value.trim().toLongOrNull()
}
