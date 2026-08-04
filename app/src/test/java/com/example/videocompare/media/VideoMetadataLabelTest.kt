package com.example.videocompare.media

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoMetadataLabelTest {
    @Test
    fun formatsAvcMetadataForOverlay() {
        assertEquals("1920×1080 · H.264 · 30fps", VideoMetadataLabel.format(1920, 1080, "video/avc", 30f))
    }

    @Test
    fun formatsHevcMetadataForOverlay() {
        assertEquals("1280×720 · HEVC · 60fps", VideoMetadataLabel.format(1280, 720, "video/hevc", 60f))
    }

    @Test
    fun omitsUnknownMetadataInsteadOfShowingPlaceholderText() {
        assertEquals("", VideoMetadataLabel.format(0, 0, null))
    }

    @Test
    fun addsFrameRateWhenAvailable() {
        assertEquals("1920×1080 · H.264 · 30fps", VideoMetadataLabel.format(1920, 1080, "video/avc", 29.97f))
    }

    @Test
    fun addsBitrateInMegabitsWhenLarge() {
        assertEquals(
            "1280×720 · H.264 · 30fps · 4.2Mbps",
            VideoMetadataLabel.format(1280, 720, "video/avc", 30f, 4_200_000L),
        )
    }

    @Test
    fun addsBitrateInKilobitsWhenSmall() {
        assertEquals(
            "1280×720 · H.264 · 850kbps",
            VideoMetadataLabel.format(1280, 720, "video/avc", null, 850_000L),
        )
    }

    @Test
    fun omitsBitrateWhenUnknown() {
        assertEquals("1280×720 · H.264", VideoMetadataLabel.format(1280, 720, "video/avc", null, null))
    }
}
