package com.example.videocompare.session

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone

class SessionPresentationTest {
    @Test
    fun usesReferenceVideoFilenameWithoutExtension() {
        assertEquals("雨夜街道", SessionPresentation.referenceVideoName("雨夜街道.mp4"))
    }

    @Test
    fun keepsMultipleDotsBeforeTheExtension() {
        assertEquals("encode.v2", SessionPresentation.referenceVideoName("encode.v2.mkv"))
    }

    @Test
    fun fallsBackForMissingFilename() {
        assertEquals("视频对比", SessionPresentation.referenceVideoName(null))
    }

    @Test
    fun formatsConcreteDateAndTime() {
        assertEquals("1970-01-01 00:00", SessionPresentation.lastOpenedAt(0L, TimeZone.getTimeZone("UTC")))
    }
}
