package com.guanlan.compare.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 轨道读数的人读标签门（`videoCodecLabel` / `containerLabel`）。
 *
 * 判据的取向是**回落**：映射表没覆盖的 MIME 必须原样吐回去，而不是显示「未知」占位 ——
 * 前者至少能拿去搜，后者一点信息都没有。这条不写门，将来加编码器时很容易顺手写成 `else -> null`，
 * 于是新编码器的视频在面板上直接不显示编码器行。
 */
class VideoTrackInfoLabelTest {

    @Test
    fun knownVideoCodecsMapToHumanReadableNames() {
        assertEquals("H.264 / AVC", videoCodecLabel("video/avc"))
        assertEquals("H.265 / HEVC", videoCodecLabel("video/hevc"))
        assertEquals("AV1", videoCodecLabel("video/av01"))
        assertEquals("VP9", videoCodecLabel("video/x-vnd.on2.vp9"))
        assertEquals("Dolby Vision", videoCodecLabel("video/dolby-vision"))
    }

    @Test
    fun unknownCodecsFallBackToTheRawMimeInsteadOfAHidingPlaceholder() {
        assertEquals("video/x-ms-wmv", videoCodecLabel("video/x-ms-wmv"))
        assertNull("没有 MIME 才回 null", videoCodecLabel(null))
    }

    @Test
    fun containerLabelsCoverTheFormatsWeActuallySee() {
        assertEquals("MP4", containerLabel("video/mp4"))
        assertEquals("QuickTime / MOV", containerLabel("video/quicktime"))
        assertEquals("Matroska / MKV", containerLabel("video/x-matroska"))
        assertEquals("MPEG-TS", containerLabel("video/mp2t"))
        assertEquals("video/ogg", containerLabel("video/ogg"))
        assertNull(containerLabel(null))
    }
}
