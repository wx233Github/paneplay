package com.guanlan.compare.feature.home

import com.guanlan.compare.media.library.LibraryVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.junit.Test

/**
 * 目录树纯逻辑门（`LibraryFolderTree`）。
 *
 * 判据里最重要的是**中间层级不能消失**：只有 `A/B/c.mp4` 时若不建出 `A`，树会断成两截、
 * `A` 下的其它内容再也点不到。这条不写门就只在「刚好有 A 层直属视频」时才碰巧成立。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryFolderTreeTest {

    private fun video(id: Long, name: String, folder: String) = LibraryVideo(
        id = id,
        uri = android.net.Uri.parse("content://media/external/video/media/$id"),
        displayName = name,
        durationMs = 1000L,
        sizeBytes = 100L,
        dateModifiedMs = 1L,
        folderPath = folder,
        width = 1920,
        height = 1080,
    )

    @Test
    fun intermediateLevelsSurviveEvenWithoutDirectVideos() {
        val tree = LibraryFolderTree.build(listOf(video(1, "c.mp4", "A/B")))

        assertEquals(1, tree.size)
        val a = tree.single()
        assertEquals("A", a.name)
        assertEquals("A", a.path)
        assertEquals("中间层没有直属视频，但必须建出来", 0, a.directCount)
        assertEquals(1, a.totalCount)

        val b = a.children.single()
        assertEquals("A/B", b.path)
        assertEquals(1, b.directCount)
        assertEquals(1, b.depth, )
    }

    @Test
    fun totalCountIncludesDescendantsWhileDirectCountDoesNot() {
        val tree = LibraryFolderTree.build(
            listOf(
                video(1, "top.mp4", "A"),
                video(2, "in-b.mp4", "A/B"),
                video(3, "in-c.mp4", "A/C"),
            ),
        )

        val a = tree.single()
        assertEquals(1, a.directCount)
        assertEquals(3, a.totalCount)
        assertEquals(listOf("B", "C"), a.children.map { it.name })
    }

    @Test
    fun childrenAreSortedCaseInsensitively() {
        val tree = LibraryFolderTree.build(
            listOf(video(1, "x.mp4", "beta"), video(2, "y.mp4", "Alpha")),
        )

        assertEquals(listOf("Alpha", "beta"), tree.map { it.name })
    }

    @Test
    fun visibleRowsHideCollapsedSubtreeAndIndentVideosOneLevelDeeper() {
        val tree = LibraryFolderTree.build(
            listOf(video(1, "top.mp4", "A"), video(2, "deep.mp4", "A/B")),
        )
        val a = tree.single()
        val b = a.children.single()

        // 折叠态：只有根层那一行
        val collapsed = LibraryFolderTree.visibleRows(tree, expanded = emptySet())
        assertEquals(1, collapsed.size)
        assertTrue((collapsed.single() as TreeRow.Folder).node.path == "A")

        // 展开 A：A 的**子目录在前、本级视频在后**（视频没有可展开的东西，压后面）
        val expandedA = LibraryFolderTree.visibleRows(tree, expanded = setOf("A"))
        assertEquals(3, expandedA.size)
        assertEquals("A/B", (expandedA[1] as TreeRow.Folder).node.path)
        val videoRow = expandedA[2] as TreeRow.Video
        assertEquals("top.mp4", videoRow.video.displayName)
        assertEquals("视频行必须比所属目录深一级", a.depth + 1, videoRow.depth)

        // 再展开 B：顺序是「A → A/B → A/B 的视频 → A 的视频」——
        // 子目录整棵排在**本级视频之前**（我注释里写的「先子目录、后本级视频」就是这个意思，
        // 递归下去时 B 自己的视频也归在 B 后面），不是「A 的视频紧跟 A」。
        val expandedAB = LibraryFolderTree.visibleRows(tree, expanded = setOf("A", "A/B"))
        assertEquals(4, expandedAB.size)
        assertEquals("deep.mp4", (expandedAB[2] as TreeRow.Video).video.displayName)
        assertEquals(b.depth + 1, expandedAB[2].depth)
        assertEquals("top.mp4", (expandedAB[3] as TreeRow.Video).video.displayName)
        assertEquals(a.depth + 1, expandedAB[3].depth)
    }

    @Test
    fun allPathsCoversEveryNodeForExpandAllAndGates() {
        val tree = LibraryFolderTree.build(
            listOf(video(1, "x.mp4", "A/B"), video(2, "y.mp4", "C")),
        )

        assertEquals(listOf("A", "A/B", "C"), LibraryFolderTree.allPaths(tree).sorted())
    }
}
