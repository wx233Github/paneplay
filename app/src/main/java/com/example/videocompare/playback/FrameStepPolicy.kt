package com.example.videocompare.playback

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

    fun frameIndex(positionMs: Long, frameRate: Float?): Long {
        val rate = frameRate?.takeIf { it > 0f } ?: return 0L
        return (positionMs * rate / 1_000f).roundToLong()
    }
}
