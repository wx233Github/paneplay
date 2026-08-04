package com.example.videocompare.playback

data class PlaybackTelemetry(
    val renderedFrames: Long = 0L,
    val droppedFrames: Long = 0L,
    val skippedFrames: Long = 0L,
    val renderedFps: Float? = null,
    val isBuffering: Boolean = false,
    val errorMessage: String? = null,
    val decoderName: String? = null,
    val isHardwareDecoder: Boolean? = null,
) {
    val totalLostFrames: Long
        get() = droppedFrames + skippedFrames

    val decoderLabel: String
        get() = when (isHardwareDecoder) {
            true -> "硬解"
            false -> "软解"
            else -> "—"
        }
}

object PlaybackTelemetryCalculator {
    fun fps(frameDelta: Long, elapsedMs: Long): Float? =
        if (frameDelta > 0L && elapsedMs > 0L) frameDelta * 1_000f / elapsedMs else null
}
