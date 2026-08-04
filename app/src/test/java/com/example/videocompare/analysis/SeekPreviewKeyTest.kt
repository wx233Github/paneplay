package com.example.videocompare.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class SeekPreviewKeyTest {
    @Test
    fun nearbyPositionsSharePreviewBucket() {
        val first = SeekPreviewKey.from("content://ref", "content://cmp", 149L)
        val second = SeekPreviewKey.from("content://ref", "content://cmp", 199L)

        assertEquals(first.positionBucketMs, second.positionBucketMs)
        assertEquals(100L, first.positionBucketMs)
    }
}
