package com.paneplay.playback

import kotlin.math.roundToLong

enum class StepMode {
    TIME,
    FRAME,
}

object FrameStepPolicy {
    fun stepMs(frameRate: Float?, fallbackFrameRate: Float = 30f): Long {
        val rate = frameRate?.takeIf { it > 0f } ?: fallbackFrameRate
        return (1_000f / rate).roundToLong().coerceAtLeast(1L)
    }
}
