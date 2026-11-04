package com.guanlan.compare.media.library

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 刷新判据与排序稳定性的门。
 *
 * 挡的是两条真机报障：
 * ① 冷启动时「缓存播种的那份」与「本次查询结果」只要**顺序不同**就被判成内容变了 → 每次启动播一次淡入（闪一下）；
 * ② 名字/日期同值的项相对顺序随底层顺序变 → 列表里的项自己换位置（位置跳一下）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryContentSameTest {

    private fun video(id: Long, name: String = "v$id", date: Long = 1_000L) = LibraryVideo(
        id = id,
        uri = Uri.parse("content://media/external/video/media/$id"),
        displayName = name,
        durationMs = 10_000L,
        sizeBytes = 1_024L,
        dateModifiedMs = date,
        folderPath = "Movies",
        width = 1920,
        height = 1080,
    )

    @Test
    fun sameSetInDifferentOrderCountsAsUnchanged() {
        val a = listOf(video(1), video(2), video(3))
        val b = listOf(video(3), video(1), video(2))
        assertTrue(
            "同一批视频只是顺序不同 → 不算内容变化（否则每次冷启动都播淡入）",
            VideoLibraryQuery.sameContent(a, b),
        )
    }

    @Test
    fun differentFieldCountsAsChanged() {
        val a = listOf(video(1), video(2))
        val b = listOf(video(1), video(2).copy(displayName = "改名了"))
        assertFalse("字段真的变了 → 必须判变了", VideoLibraryQuery.sameContent(a, b))
    }

    @Test
    fun differentCountOrMembersCountAsChanged() {
        val a = listOf(video(1), video(2))
        assertFalse("少一行 → 变了", VideoLibraryQuery.sameContent(a, listOf(video(1))))
        assertFalse("换了一行 → 变了", VideoLibraryQuery.sameContent(a, listOf(video(1), video(9))))
    }

    @Test
    fun frameRateOnlyDifferenceIsNotAContentChange() {
        // 缓存不落盘 frameRate：冷启动两侧必然一边 null 一边有值（真机日志 changed=true sameSet=true 的来源）
        val cached = listOf(video(1), video(2))
        val fresh = listOf(video(1).copy(frameRate = 60f), video(2))
        assertTrue(
            "只有派生字段 frameRate 不同 → 不算内容变化（否则每次冷启动都播一次淡入＝闪一下）",
            VideoLibraryQuery.sameContent(fresh, cached),
        )
        // 反向也不能因为补了帧率就误判
        assertTrue(VideoLibraryQuery.sameContent(cached, fresh))
    }

    @Test
    fun duplicateIdsFallBackToOrderedComparison() {
        val a = listOf(video(1), video(1).copy(displayName = "x"))
        val b = listOf(video(1).copy(displayName = "x"), video(1))
        // 重复 id 时按 id 建表会丢行，此时退化为有序比较：顺序不同即判变了（宁可多播一次，不误判没变）
        assertFalse(VideoLibraryQuery.sameContent(a, b))
    }

    /**
     * 「哪几行是刚刷进来的」：只认**这一次**真新增的 id，且冷启动一律不算。
     *
     * 为什么必须判三态：
     * ① 冷启动 `previous` 为空 —— 库里每一行对它都是"新的"，若上报全部新增，屏幕上整页亮一遍，
     *    正是用户报的「闪一下」换了个样子回来；
     * ② 只是顺序/派生字段变了 —— `sameContent` 已判「没变」，这里也必须空集，否则版本号不升、
     *    高亮却亮一次（两个开关对不上）；
     * ③ 真的多了一条 —— 只上报那一条，不能把已有的也带上。
     */
    @Test
    fun addedUrisReportsOnlyGenuinelyNewItems() {
        val previous = listOf(video(1), video(2), video(3))
        assertEquals(
            "冷启动（没有上一次的列表）不算新增",
            emptySet<String>(),
            VideoLibraryQuery.addedUris(emptyList(), previous),
        )
        assertEquals(
            "新增一条时只上报那一条",
            setOf("content://media/external/video/media/4"),
            VideoLibraryQuery.addedUris(previous, previous + video(4)),
        )
        assertEquals(
            "只是顺序不同 → 没有新增",
            emptySet<String>(),
            VideoLibraryQuery.addedUris(previous, listOf(video(3), video(1), video(2))),
        )
        assertEquals(
            "掉了几行（不是新增）→ 空集，别把留下的判成新的",
            emptySet<String>(),
            VideoLibraryQuery.addedUris(previous, listOf(video(1), video(2))),
        )
    }

    @Test
    fun sortIsIndependentOfInputOrderForEqualKeys() {
        // 同名同日期同体积：只靠 id 次级键才能定序
        val items = listOf(
            video(3, "same").copy(durationMs = 1L, sizeBytes = 1L),
            video(1, "same").copy(durationMs = 1L, sizeBytes = 1L),
            video(2, "same").copy(durationMs = 1L, sizeBytes = 1L),
        )
        VideoSortField.entries.forEach { field ->
            listOf(true, false).forEach { ascending ->
                val sort = VideoSort(field, ascending)
                val ordered = VideoLibraryQuery.sort(items, sort).map { it.id }
                val shuffled = VideoLibraryQuery.sort(items.shuffled(), sort).map { it.id }
                assertTrue(
                    "$field/$ascending 的输出必须与输入顺序无关：$ordered vs $shuffled",
                    ordered == shuffled,
                )
            }
        }
    }
}
