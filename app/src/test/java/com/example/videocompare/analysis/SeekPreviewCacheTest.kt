package com.example.videocompare.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class SeekPreviewCacheTest {
    @Test
    fun keyUsesHundredMillisecondBuckets() {
        val key = SeekPreviewKey.from("content://a", "content://b", 987L)

        assertEquals(900L, key.positionBucketMs)
    }
}
