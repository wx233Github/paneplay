package com.guanlan.compare.feature.home

import com.guanlan.compare.media.library.LibraryVideo
import com.guanlan.compare.session.RecentVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 历史行副标题的**纯函数门**（照参考实现图七的字段：相对时间 · 体积 · 分辨率）。
 *
 * 为什么必须单独判：这三项来自**两个来源**（时间在 `RecentVideo`、体积/分辨率在库里的
 * `LibraryVideo`），拼错了界面上看着仍然"像那么回事"（比如分辨率取宽而不是高、体积按 1000 进制）。
 * 这个函数此前只有 KDoc 说"抽出来是为了能直接判"，却**没有任何门** —— 这里把它补上。
 */
@RunWith(RobolectricTestRunner::class)
class HistorySubtitleTest {

    private val now = 1_700_000_000_000L

    private fun video(playedAtMs: Long = now) = RecentVideo(
        uri = "content://media/external/video/media/1",
        displayName = "影片甲.mp4",
        lastPlayedAtMs = playedAtMs,
    )

    private fun libraryVideo(sizeBytes: Long, width: Int, height: Int) = LibraryVideo(
        id = 1L,
        uri = android.net.Uri.parse("content://media/external/video/media/1"),
        displayName = "影片甲.mp4",
        durationMs = 60_000L,
        sizeBytes = sizeBytes,
        dateModifiedMs = now,
        folderPath = "",
        width = width,
        height = height,
    )

    @Test
    fun relativeTimeUsesTheCoarsestSensibleUnit() {
        assertEquals("刚刚", relativePlayedAt(now, now - 30_000L))
        assertEquals("5 分钟前", relativePlayedAt(now, now - 5 * 60_000L))
        assertEquals("3 小时前", relativePlayedAt(now, now - 3 * 3_600_000L))
        assertEquals("2 天前", relativePlayedAt(now, now - 2 * 86_400_000L))
    }

    @Test
    fun relativeTimeFallsBackToADateAfterAMonth() {
        // 「37 天前」不如直接给日期有用；日期取自 SessionPresentation 的统一格式。
        // 判**形状**而不是写死某一天：写死日期等于把运行环境的时区也钉进断言（第一版就这么错了）。
        val text = relativePlayedAt(now, now - 40L * 86_400_000L)
        assertTrue(
            "超过 30 天要回落成 yyyy-MM-dd，实际=$text",
            Regex("""\d{4}-\d{2}-\d{2}""").matches(text),
        )
    }

    @Test
    fun relativeTimeSurvivesClockSkewAndMissingRecords() {
        assertEquals("未播放", relativePlayedAt(now, 0L))
        assertEquals(
            "时钟回拨/未来时间按刚刚处理（画「-3 分钟前」比不画更糟）",
            "刚刚",
            relativePlayedAt(now, now + 3 * 60_000L),
        )
    }

    @Test
    fun subtitleCarriesTimeSizeAndHeightPerFigureSeven() {
        assertEquals(
            "字段与顺序照图七：相对时间 · 体积 · 分辨率（取**高**）",
            "刚刚 · 1.0MB · 1080p",
            // 体积走 1024 进制（DisplayFormat 的既定口径，见 DisplayFormatTest）
            historySubtitle(video(), libraryVideo(1_048_576L, 1920, 1080), now),
        )
    }

    @Test
    fun subtitleDegradesWhenTheLibraryNoLongerHasTheVideo() {
        assertEquals(
            "库里找不到那支（被删/移走）时只出时间，不编体积与分辨率",
            "刚刚",
            historySubtitle(video(), libraryVideo = null, nowMs = now),
        )
        assertEquals(
            "宽或高为 0 时不画分辨率（免得出现「0p」）",
            "刚刚",
            historySubtitle(video(), libraryVideo(0L, 0, 0), now),
        )
    }
}
