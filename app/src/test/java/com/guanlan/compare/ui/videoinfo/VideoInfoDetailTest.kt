package com.guanlan.compare.ui.videoinfo

import com.guanlan.compare.media.VideoTrackInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 视频信息面板与「更多信息」独立页的门（2026-10：短的并排、长的整行 + 右上角入口 + 复制键）。
 *
 * 为什么这门要分纯函数与源码两段：
 * - 纯函数段判「复制出来的文本 = 画面同一份字段」（两处各写一遍字段是这类页面最常见的漂移）；
 * - 源码段判两件编译器管不到的事：长值要独占整行、独立页的入口与复制键真的接上了。
 */
class VideoInfoDetailTest {

    private val fileRows = listOf(
        "文件名" to "第六集.mp4",
        "位置" to "/storage/emulated/0/Download/Nagram/第六集.mp4",
        "格式" to "MP4",
        "比特率" to null,
    )

    private val info = VideoTrackInfo(
        videoMime = "video/avc",
        width = 1280,
        height = 720,
        frameRate = 24f,
        audioMime = "audio/mp4a-latm",
        audioSampleRate = 44100,
        audioChannelCount = 2,
    )

    @Test
    fun theCopyTextCarriesTheSameFieldsAsTheScreen() {
        val text = videoInfoPlainText("第六集.mp4", videoInfoSections(fileRows, info, null, null))

        assertTrue("文件名要进复制文本", text.contains("文件名：第六集.mp4"))
        assertTrue("长值（绝对路径）不能因为排版被漏掉", text.contains("位置：/storage/emulated/0/Download/Nagram/第六集.mp4"))
        assertTrue("分辨率要进复制文本", text.contains("分辨率：1280 × 720"))
        assertTrue("音频段要进复制文本", text.contains("采样率：44100 Hz"))
        assertTrue("段落要有标题，否则复制出来读不出结构", text.contains("【视频轨道】") && text.contains("【音频轨道】"))
        assertFalse("空值字段不写进文本（不画占位）", text.contains("比特率：null"))
    }

    @Test
    fun theAudioSectionDisappearsWhenThereIsNoAudioTrack() {
        val noAudio = info.copy(audioMime = null)
        val sections = videoInfoSections(fileRows, noAudio, null, null)

        assertTrue("没有音轨就整段不画（不画空壳）", sections.none { it.first == "音频轨道" })
        assertTrue("文件段与视频段必须在", sections.map { it.first }.containsAll(listOf("文件", "视频轨道")))
    }

    @Test
    fun theGridPairsShortCellsAndGivesWideCellsAFullRow() {
        val source = java.io.File("src/main/java/com/guanlan/compare/ui/videoinfo/VideoInfoSheet.kt").readText()
        val code = com.guanlan.compare.stripComments(source)

        assertTrue(
            "短的并排、长的独占整行（参考实现的排法）：一律两列会把「位置」这类长值折成三四行",
            code.contains("WideCellValueLength") && code.contains("val pairUp = second != null && !isWideCell(first) && !isWideCell(second)"),
        )
        assertTrue(
            "长值那行走 fillMaxWidth（走 weight 只会拿到半宽，等于没独占）",
            code.contains("InfoCell(first, Modifier.fillMaxWidth())"),
        )
        assertTrue(
            "面板右上角要有「更多信息」入口（进独立页）",
            code.contains("contentDescription = \"更多信息\"") && code.contains("onOpenDetail = { detail = true }"),
        )
        assertTrue(
            "独立页要有复制键，且复制的是与画面同一份内容",
            code.contains("contentDescription = \"复制\"") &&
                code.contains("clipboard.setText(AnnotatedString(videoInfoPlainText(header, sections)))"),
        )
        assertTrue(
            "两侧（列表 / 播放页）都要能进独立页",
            code.contains("onOpenDetail = onOpenDetail") &&
                Regex("detail = true").findAll(code).count() >= 2,
        )
    }
}
