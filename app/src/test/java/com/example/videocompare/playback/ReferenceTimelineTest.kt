package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class ReferenceTimelineTest {
    @Test
    fun durationUsesSelectedReferenceVideo() {
        assertEquals(8_000L, ReferenceTimeline.durationMs("video-1", mapOf("video-0" to 3_000L, "video-1" to 8_000L)))
    }

    @Test
    fun volumeMapsSliderPercentToPlayerVolume() {
        assertEquals(0.35f, ReferenceTimeline.playerVolume(35), 0.001f)
    }
}
