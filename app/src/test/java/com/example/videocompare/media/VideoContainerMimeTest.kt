package com.example.videocompare.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoContainerMimeTest {
    @Test
    fun transportStreamGetsExplicitMimeType() {
        assertEquals("video/mp2t", VideoContainerMime.fromFileName("capture.ts"))
    }

    @Test
    fun commonContainersAreAcceptedWithoutMp4OnlyFiltering() {
        assertEquals("video/x-matroska", VideoContainerMime.fromFileName("source.mkv"))
        assertEquals("video/quicktime", VideoContainerMime.fromFileName("source.mov"))
        assertNull(VideoContainerMime.fromFileName("source.txt"))
    }

    @Test
    fun fileExtensionWinsWhenProviderReportsGenericMime() {
        assertEquals(
            "video/mp2t",
            VideoContainerMime.preferFor("capture.ts", "application/octet-stream"),
        )
    }

    @Test
    fun unknownExtensionCanUseVideoResolverMime() {
        assertEquals("video/mp4", VideoContainerMime.preferFor("capture.custom", "video/mp4"))
    }
}
