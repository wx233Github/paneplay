package com.guanlan.compare.media

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * `Player.currentTracks` / `VideoMetadata` → 中性 [VideoTrackInfo] 的**纯函数门**。
 *
 * 为什么不靠集成门：这几条分支（没有选中项 / 自适应多组 / `NO_VALUE` 码率 / 元数据兜底）
 * 在真播放器上很难稳定复现，而它们又是「播放页视频信息画什么」的唯一来源 —— 直接造 [Tracks]
 * 装置最可靠。走 Robolectric 是因为 `Format.Builder().build()` 会碰 android 类（裸 JUnit 是 stub）。
 *
 * 挂 Robolectric 的另一个理由：`Tracks.Group.getType()` 由**格式的 MIME** 推出（不是由我们传的
 * support 数组），所以「视频组/音频组」在装置里只能靠格式区分 —— 这正好也验证了生产侧依赖的假设。
 */
@RunWith(RobolectricTestRunner::class)
class VideoTrackInfoMappingTest {

    private fun videoFormat(
        mime: String = "video/hevc",
        width: Int = 3840,
        height: Int = 2160,
        frameRate: Float = 59.94f,
    ) = Format.Builder()
        .setSampleMimeType(mime)
        .setWidth(width)
        .setHeight(height)
        .setFrameRate(frameRate)
        .build()

    private fun audioFormat(mime: String = "audio/mp4a-latm") =
        Format.Builder().setSampleMimeType(mime).build()

    private fun group(format: Format, selected: Boolean = true) = Tracks.Group(
        TrackGroup(format),
        /* adaptiveSupported= */ false,
        intArrayOf(C.FORMAT_HANDLED),
        booleanArrayOf(selected),
    )

    private fun tracks(vararg groups: Tracks.Group) = Tracks(groups.toList())

    // ---------- 播放器轨道 ----------

    @Test
    fun missingOrEmptyTracksGiveNoInfo() {
        assertNull("拿不到 tracks 时必须回 null（界面走失败态），不能编一份空读数", videoTrackInfoFromPlayerTracks(null))
        assertNull(videoTrackInfoFromPlayerTracks(Tracks.EMPTY))
    }

    @Test
    fun audioOnlyTracksGiveNoInfo() {
        assertNull(
            "只有音频组时没有视频可报（回 null 画失败态，而不是画一张只有音频的空面板）",
            videoTrackInfoFromPlayerTracks(tracks(group(audioFormat()))),
        )
    }

    @Test
    fun videoAndAudioGroupsAreBothRead() {
        val info = videoTrackInfoFromPlayerTracks(
            tracks(group(videoFormat()), group(audioFormat("audio/opus"))),
        )!!
        assertEquals("video/hevc", info.videoMime)
        assertEquals(3840, info.width)
        assertEquals(2160, info.height)
        assertEquals(59.94f, info.frameRate!!, 0.001f)
        assertEquals("音频轨要一起读出来（图三有这一行）", "audio/opus", info.audioMime)
    }

    @Test
    fun selectedGroupWinsWhenAdaptiveStreamsProvideSeveral() {
        val low = videoFormat(mime = "video/avc", width = 640, height = 360)
        val high = videoFormat(mime = "video/hevc", width = 3840, height = 2160)
        // 自适应下多个视频组只有一个在播：选了高档就必须报高档，不能报第一个
        val info = videoTrackInfoFromPlayerTracks(
            tracks(group(low, selected = false), group(high, selected = true)),
        )!!
        assertEquals("video/hevc", info.videoMime)
        assertEquals(3840, info.width)
    }

    @Test
    fun firstGroupIsUsedWhenNothingIsSelectedYet() {
        val first = videoFormat(mime = "video/avc", width = 1280, height = 720)
        val second = videoFormat(mime = "video/hevc", width = 1920, height = 1080)
        // 刚起播可能还没有选中项：这时退回第一组（有读数好过画失败态）
        val info = videoTrackInfoFromPlayerTracks(
            tracks(group(first, selected = false), group(second, selected = false)),
        )!!
        assertEquals("video/avc", info.videoMime)
        assertEquals(1280, info.width)
    }

    @Test
    fun averageBitrateIsUsedWhenDeclaredBitrateIsAbsent() {
        val withAverage = Format.Builder()
            .setSampleMimeType("video/hevc")
            .setAverageBitrate(8_000_000)
            .build()
        assertEquals(
            "轨道只给平均码率时要用它（否则这一行整行不画，白白丢信息）",
            8_000_000L,
            videoTrackInfoFromPlayerTracks(tracks(group(withAverage)))!!.bitrateBps,
        )
    }

    @Test
    fun noValueBitrateBecomesNullInsteadOfMinusOne() {
        // 默认 Format 的 bitrate / averageBitrate 都是 Format.NO_VALUE(-1)：必须落成 null，
        // 否则面板会画「比特率 -1.0 Mbps」
        assertNull(videoTrackInfoFromPlayerTracks(tracks(group(videoFormat())))!!.bitrateBps)
    }

    // ---------- 元数据兜底 ----------

    @Test
    fun emptyMetadataGivesNoInfo() {
        assertNull(videoTrackInfoFromMetadata(null))
        assertNull(
            "元数据什么都没有时必须回 null（回一份全空的对象会让面板画成空表）",
            videoTrackInfoFromMetadata(VideoMetadata(width = 0, height = 0, mimeType = null)),
        )
    }

    @Test
    fun metadataFillsInWhatThePlayerHasNotReportedYet() {
        val info = videoTrackInfoFromMetadata(
            VideoMetadata(
                width = 1440,
                height = 3168,
                mimeType = "video/hevc",
                codecString = "hev1.1.6.L93.B0",
                frameRate = 54.809f,
                bitrateBps = 5_000_000L,
            ),
        )!!
        assertEquals("video/hevc", info.videoMime)
        assertEquals(1440, info.width)
        assertEquals(3168, info.height)
        assertEquals(54.809f, info.frameRate!!, 0.001f)
        assertEquals(5_000_000L, info.bitrateBps)
        assertEquals("hev1.1.6.L93.B0", info.codecsString)
        assertNull("音频轨名称元数据给不了，必须留 null（整行不画）", info.audioMime)
    }
}
