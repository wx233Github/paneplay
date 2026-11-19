package com.guanlan.compare.feature.home

import com.guanlan.compare.media.library.DurationBackfill
import com.guanlan.compare.media.library.LibraryVideo
import com.guanlan.compare.stripComments
import com.guanlan.compare.ui.videoinfo.libraryVideoFileRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * 视频库的「没有时长」不能停在 MediaStore 上（用户 2026-11-14：两条录屏显示不出时长，
 * 但能正常播放）。
 *
 * 判据只能落在源码层：真正的读数要真机 MediaStore 才拿得到，Robolectric 里既没有那条
 * 「DURATION 为空」的行、也没有可信的 `MediaMetadataRetriever`。这里钉的是**接线**：
 * 行的时长必须经过兜底入口，且读不到时不许编成 0:00。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DurationBackfillTest {

    private val tab = File("src/main/java/com/guanlan/compare/feature/home/VideoLibraryTab.kt").readText()

    @Test
    fun theRowFallsBackWhenTheStoreHasNoDuration() {
        assertTrue(
            "缩略图那一行必须走 rememberEffectiveDurationMs（否则 MediaStore 没写时长的行永远没有角标）",
            stripComments(tab).contains("val durationMs = rememberEffectiveDurationMs(video)"),
        )
        assertTrue(
            "角标与进度条都要用兜底后的值，不许各读各的",
            stripComments(tab).contains("DisplayFormat.duration(durationMs)") &&
                stripComments(tab).contains("thumbnailProgressFraction(progressMs, durationMs)"),
        )
    }

    /**
     * 详情面板必须用**同一档**兜底时长。
     *
     * 不接线的话，列表角标是 1:02、点开详情却是「—」，同一条视频两处读数打架；
     * 而这里是纯参数默认值在兜（`durationMs: Long = video.durationMs`），漏传不会编译失败，
     * 只能靠门钉住「传了兜底值」。
     */
    @Test
    fun theInfoPanelUsesTheSameBackfilledDuration() {
        val sheet = stripComments(
            File("src/main/java/com/guanlan/compare/ui/videoinfo/VideoInfoSheet.kt").readText(),
        )
        assertTrue(
            "详情面板必须走 rememberEffectiveDurationMs（否则点开还是「—」）",
            sheet.contains("val durationMs = rememberEffectiveDurationMs(video)"),
        )
        assertTrue(
            "文件段与平均码率都要吃兜底值",
            sheet.contains("libraryVideoFileRows(video, durationMs)") &&
                sheet.contains("averageBitrateText(video, durationMs)"),
        )
        assertTrue(
            "不许再退回只用 video.durationMs 的旧调用",
            !sheet.contains("libraryVideoFileRows(video)") &&
                !sheet.contains("averageBitrateText(video)"),
        )
        // 行为侧：喂一个兜底值就得显示出来（防止把参数接了却仍读 video.durationMs）
        val video = LibraryVideo(
            id = 7,
            uri = android.net.Uri.parse("content://media/external/video/7"),
            displayName = "录屏.mp4",
            durationMs = 0,
            sizeBytes = 2_000_000,
            dateModifiedMs = 0,
            folderPath = "Movies",
            width = 1920,
            height = 1080,
        )
        val rows = libraryVideoFileRows(video, 62_000)
        assertEquals("1:02", rows.first { it.first == "时长" }.second)
        // 读不到就是 null（面板按「—」渲染），不许编成 0:00
        assertNull(libraryVideoFileRows(video).first { it.first == "时长" }.second)
    }

    @Test
    fun anUnknownDurationStaysUnknown() {
        DurationBackfill.clearForTest()
        assertTrue("没读过的一支必须返回 0（而不是编一个值）", DurationBackfill.peek("content://never/1") == 0L)
    }
}
