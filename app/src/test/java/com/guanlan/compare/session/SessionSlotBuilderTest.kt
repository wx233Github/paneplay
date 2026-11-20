package com.guanlan.compare.session

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionSlotBuilderTest {

    @Test
    fun expandsMapsBySlotAndFallsBackToDefaults() {
        val lists = SessionSlotBuilder.build(
            videoCount = 3,
            playbackSpeed = 1.5f,
            offsetsBySlot = mapOf("video-0" to 100L, "video-2" to 300L),
            volumesBySlot = mapOf("video-1" to 40),
            mutedBySlot = mapOf("video-2" to true),
            names = listOf("A"),
            displayOrder = emptyList(),
            removed = emptySet(),
        )
        assertEquals(listOf(100L, 0L, 300L), lists.offsetsMs)
        assertEquals(listOf(100, 40, 100), lists.sourceVolumes)
        assertEquals(listOf(false, false, true), lists.perSourceMuted)
        assertEquals(listOf(1.5f, 1.5f, 1.5f), lists.sourceSpeeds)
        // 名字短于槽数 → 缺的补空串
        assertEquals(listOf("A", "", ""), lists.videoNames)
    }

    @Test
    fun normalisesDisplayOrderAndSortsRemovedSlots() {
        val lists = SessionSlotBuilder.build(
            videoCount = 3,
            playbackSpeed = 1f,
            offsetsBySlot = emptyMap(),
            volumesBySlot = emptyMap(),
            mutedBySlot = emptyMap(),
            names = emptyList(),
            displayOrder = listOf(2, 0, 1),
            removed = setOf(2, 0),
        )
        // 合法排列原样保留
        assertEquals(listOf(2, 0, 1), lists.displayOrder)
        assertEquals(listOf(0, 2), lists.removedSlots)
    }

    @Test
    fun invalidDisplayOrderFallsBackToIdentity() {
        val lists = SessionSlotBuilder.build(
            videoCount = 2,
            playbackSpeed = 1f,
            offsetsBySlot = emptyMap(),
            volumesBySlot = emptyMap(),
            mutedBySlot = emptyMap(),
            names = emptyList(),
            displayOrder = listOf(0, 0), // 重复下标 → 非法
            removed = emptySet(),
        )
        assertEquals(listOf(0, 1), lists.displayOrder)
    }
}
