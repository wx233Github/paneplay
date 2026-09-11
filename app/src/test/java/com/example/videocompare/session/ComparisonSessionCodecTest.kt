package com.example.videocompare.session

import org.junit.Assert.assertEquals
import org.junit.Test

class ComparisonSessionCodecTest {
    @Test
    fun encodeThenDecodeKeepsAllComparisonSettings() {
        val session = ComparisonSession(
            videoUris = listOf("content://video/1", "content://video/2"),
            referenceSource = "video-1",
            audioSource = "video-0",
            offsetsMs = listOf(0L, 320L),
            stepMs = 100L,
            audioVolumePercent = 35L,
            frameStepMode = true,
            performanceOverlayEnabled = true,
            roi = listOf(0.1f, 0.2f, 0.8f, 0.9f),
            inspectionMode = "HEATMAP",
            alignmentMode = "AUTOMATIC",
            advancedMetricsExpanded = true,
            blinkIntervalMs = 800L,
            loopStartMs = 5_000L,
            loopEndMs = 12_000L,
            muted = true,
            displayMode = "SAME_CANVAS",
            // 实时闪烁已删除（2026-09-11），字段仅为 codec 位置索引用；这里模拟旧存档
            liveComparisonMode = "BLINK",
            sourceVolumes = listOf(100, 80),
            perSourceMuted = listOf(false, true),
            sourceSpeeds = listOf(1.0f, 1.25f),
            videoOverlayEnabled = false,
            loops = listOf(LoopRange(5_000L, 12_000L), LoopRange(30_000L, 45_000L)),
            lastPositions = listOf(1_000L, 2_000L),
            detachedSources = listOf("video-1"),
            lastPlaying = true,
            autoReplay = true,
            asyncMode = true,
        )

        assertEquals(session, ComparisonSessionCodec.decode(ComparisonSessionCodec.encode(session)))
    }

    @Test
    fun legacySessionWithoutLoopFlagsDefaultsToOff() {
        // 新字段追加末尾：老会话缺 autoReplay/asyncMode 按默认关读，不误开循环
        val legacy = ComparisonSession(
            videoUris = listOf("content://video/1", "content://video/2"),
            referenceSource = "video-0",
            audioSource = "video-0",
            offsetsMs = listOf(0L, 0L),
            stepMs = 500L,
            audioVolumePercent = 100L,
        )

        val decoded = ComparisonSessionCodec.decode(
            ComparisonSessionCodec.encode(legacy).substringBeforeLast("|")
                .substringBeforeLast("|").substringBeforeLast("|").substringBeforeLast("|"),
        )

        assertEquals(false, decoded.autoReplay)
        assertEquals(false, decoded.asyncMode)
    }

    @Test
    fun legacySingleLoopMigratesToFirstLoopRange() {
        // codec ≤29 的单组区间在解码侧迁移为 loops 首项，不丢失
        val legacy = ComparisonSession(
            videoUris = listOf("content://video/1", "content://video/2"),
            referenceSource = "video-0",
            audioSource = "video-0",
            offsetsMs = listOf(0L, 0L),
            stepMs = 500L,
            audioVolumePercent = 100L,
            loopStartMs = 5_000L,
            loopEndMs = 12_000L,
        )

        val withoutLoopsField = ComparisonSessionCodec.encode(legacy)
            // codec ≤29 无 loops 字段也无 stepFrames：一次剥离只剩 stepFrames，会留下空 loops 字段抑制迁移，须剥两层
            .substringBeforeLast("|")
            .substringBeforeLast("|")
        val decoded = ComparisonSessionCodec.decode(withoutLoopsField)

        assertEquals(listOf(LoopRange(5_000L, 12_000L)), decoded.loops)
        assertEquals(5_000L, decoded.loopStartMs)
        assertEquals(12_000L, decoded.loopEndMs)
    }

    @Test
    fun legacySessionWithoutFocusedFieldsUsesDefaults() {
        val legacy = ComparisonSession(
            videoUris = listOf("content://video/1", "content://video/2"),
            referenceSource = "video-0",
            audioSource = "video-0",
            offsetsMs = listOf(0L, 0L),
            stepMs = 500L,
            audioVolumePercent = 100L,
        )

        val decoded = ComparisonSessionCodec.decode(
            ComparisonSessionCodec.encode(legacy).substringBeforeLast("|")
                .substringBeforeLast("|"),
        )

        assertEquals(false, decoded.performanceOverlayEnabled)
        assertEquals(null, decoded.roi)
        assertEquals("SPLIT", decoded.inspectionMode)
        assertEquals("STRICT", decoded.alignmentMode)
        assertEquals(false, decoded.advancedMetricsExpanded)
        assertEquals(500L, decoded.blinkIntervalMs)
        assertEquals(-1L, decoded.loopStartMs)
        assertEquals(-1L, decoded.loopEndMs)
        assertEquals(false, decoded.muted)
        assertEquals("SPLIT", decoded.displayMode)
        assertEquals("SYNC", decoded.liveComparisonMode)
    }
}
