package com.guanlan.compare.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoContainerMimeTest {
    @Test
    fun transportStreamGetsExplicitMimeType() {
        assertEquals("video/mp2t", VideoContainerMime.fromFileName("capture.ts"))
    }

    /**
     * `isMpegTs` 必须覆盖全部三种 TS 扩展名，且**不得**把其他容器误判成 TS。
     *
     * 缩略图读取靠它跳过「系统 MMR 必然读不出元数据」的那次探测（真机实测每次白花约 2.2 秒）。
     * 判错两个方向都有代价：漏判（`.m2ts` 返回 false）→ 继续白花 2.2 秒；
     * 误判（`.mp4` 返回 true）→ 本该走 MMR 的 MP4 被迫走较慢的 `:thumb` 路径。
     */
    @Test
    fun mpegTsPredicateCoversAllExtensionsWithoutFalsePositives() {
        assertTrue("capture.ts", VideoContainerMime.isMpegTs("capture.ts"))
        assertTrue("capture.m2ts", VideoContainerMime.isMpegTs("capture.m2ts"))
        assertTrue("capture.mts", VideoContainerMime.isMpegTs("capture.mts"))
        assertFalse(".mp4 不得被判成 TS", VideoContainerMime.isMpegTs("source.mp4"))
        assertFalse(".mkv 不得被判成 TS", VideoContainerMime.isMpegTs("source.mkv"))
        assertFalse("null 不得被判成 TS", VideoContainerMime.isMpegTs(null))
        assertFalse("无扩展名不得被判成 TS", VideoContainerMime.isMpegTs("noext"))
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

    /** 扩展的容器：都必须在 ExoPlayer 1.11 的 extractor 清单里有对应实现。 */
    @Test
    fun additionalExoplayerSupportedContainersAreAccepted() {
        assertEquals("video/x-flv", VideoContainerMime.fromFileName("capture.flv"))
        assertEquals("video/ogg", VideoContainerMime.fromFileName("capture.ogv"))
        assertEquals("video/3gpp", VideoContainerMime.fromFileName("capture.3gp"))
        assertEquals("video/3gpp2", VideoContainerMime.fromFileName("capture.3g2"))
        assertEquals("video/mp4", VideoContainerMime.fromFileName("capture.f4v"))
        assertEquals("video/mpeg", VideoContainerMime.fromFileName("capture.vob"))
        assertEquals("video/mpeg", VideoContainerMime.fromFileName("capture.m2p"))
    }

    /**
     * ExoPlayer 没有对应 extractor 的容器必须继续被拒。
     *
     * 收了它们只会让文件通过准入、到播放才失败，比直接不收更难排查。
     * `.ogg` 单独列出：它通常是纯音频（`audio/ogg`），只有 `.ogv` 专指 Ogg 视频。
     */
    @Test
    fun containersWithoutExoplayerExtractorStayRejected() {
        assertNull(VideoContainerMime.fromFileName("capture.wmv"))
        assertNull(VideoContainerMime.fromFileName("capture.asf"))
        assertNull(VideoContainerMime.fromFileName("capture.rmvb"))
        assertNull(VideoContainerMime.fromFileName("capture.mxf"))
        assertNull(VideoContainerMime.fromFileName("capture.ogg"))
    }
}
