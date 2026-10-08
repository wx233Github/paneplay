package com.guanlan.compare.media.library

import android.net.Uri
import com.guanlan.compare.stripComments
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 视频库纯逻辑门：排序 / 搜索 / 文件夹归组 / 路径派生。
 *
 * 走 Robolectric 只为一件事：`android.net.Uri.parse` 在裸 JUnit 下是 stub（会抛）。
 * 判据本身全部是纯函数，不碰 MediaStore、不需要设备。
 *
 * ⚠ 排序的次级键（同值项按名称）是**判据的一部分**，不是实现细节：没有它，同日期/同体积项的
 * 先后由游标顺序决定，每次查询都可能不同，列表会自己跳 —— 故断言写成逐项精确顺序。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VideoLibraryQueryTest {

    // ── 排序 ────────────────────────────────────────────────────────────────

    @Test
    fun everySortTierProducesTheDocumentedOrder() {
        val videos = listOf(
            video(id = 1, name = "Bravo.mp4", dateMs = 200_000L, size = 100L, duration = 10L),
            video(id = 2, name = "alpha.mp4", dateMs = 100_000L, size = 300L, duration = 30L),
            video(id = 3, name = "Charlie.mp4", dateMs = 300_000L, size = 200L, duration = 20L),
            video(id = 4, name = "delta.mp4", dateMs = 100_000L, size = 100L, duration = 20L),
        )

        assertEquals(
            listOf("Charlie.mp4", "Bravo.mp4", "alpha.mp4", "delta.mp4"),
            VideoLibraryQuery.sort(videos, VideoSort(VideoSortField.DATE, ascending = false)).map { it.displayName },
        )
        assertEquals(
            listOf("alpha.mp4", "delta.mp4", "Bravo.mp4", "Charlie.mp4"),
            VideoLibraryQuery.sort(videos, VideoSort(VideoSortField.DATE, ascending = true)).map { it.displayName },
        )
        // 大小写不敏感：若实现退回 `sortedBy { it.displayName }`，'B'(66) 会排到 'a'(97) 前面 → 红
        assertEquals(
            listOf("alpha.mp4", "Bravo.mp4", "Charlie.mp4", "delta.mp4"),
            VideoLibraryQuery.sort(videos, VideoSort(VideoSortField.NAME, ascending = true)).map { it.displayName },
        )
        assertEquals(
            listOf("delta.mp4", "Charlie.mp4", "Bravo.mp4", "alpha.mp4"),
            VideoLibraryQuery.sort(videos, VideoSort(VideoSortField.NAME, ascending = false)).map { it.displayName },
        )
        assertEquals(
            listOf("alpha.mp4", "Charlie.mp4", "Bravo.mp4", "delta.mp4"),
            VideoLibraryQuery.sort(videos, VideoSort(VideoSortField.SIZE, ascending = false)).map { it.displayName },
        )
        assertEquals(
            listOf("alpha.mp4", "Charlie.mp4", "delta.mp4", "Bravo.mp4"),
            VideoLibraryQuery.sort(videos, VideoSort(VideoSortField.DURATION, ascending = false)).map { it.displayName },
        )
    }

    @Test
    fun sortDoesNotMutateTheInputList() {
        val videos = listOf(
            video(id = 1, name = "b.mp4", dateMs = 1L),
            video(id = 2, name = "a.mp4", dateMs = 2L),
        )

        VideoLibraryQuery.sort(videos, VideoSort(VideoSortField.NAME, ascending = true))

        // 不改入参：调用方拿的是界面持有的原始表，原地排序会让「切换排序」多一次额外重组
        assertEquals(listOf("b.mp4", "a.mp4"), videos.map { it.displayName })
    }

    @Test
    fun unknownSortValueFallsBackToTheDefault() {
        assertEquals(VideoSortField.DATE, VideoSortField.fromStoredValue(null))
        assertEquals(VideoSortField.DATE, VideoSortField.fromStoredValue("NOT_A_FIELD"))
        // 枚举名才是存档形态（改名=老设置静默回落，故这里按 name 断言）
        assertEquals(VideoSortField.NAME, VideoSortField.fromStoredValue("NAME"))

        // 两个键各自缺失时各回落各的默认；方向缺失 = 降序（= 旧默认 DATE_DESC 的方向）
        assertEquals(VideoSort.DEFAULT, VideoSort.fromStored(field = null, ascending = null))
        assertEquals(
            VideoSort(VideoSortField.NAME, ascending = false),
            VideoSort.fromStored(field = "NAME", ascending = null),
        )
    }

    /** 「位置」字段：同目录聚成一段（参考实现的 `By.PATH`）。 */
    @Test
    fun folderFieldGroupsVideosByTheirDirectory() {
        val videos = listOf(
            video(id = 1, name = "a.mp4", folderPath = "Zed"),
            video(id = 2, name = "b.mp4", folderPath = "Alpha"),
            video(id = 3, name = "c.mp4", folderPath = "Alpha"),
        )

        assertEquals(
            listOf("b.mp4", "c.mp4", "a.mp4"),
            VideoLibraryQuery.sort(videos, VideoSort(VideoSortField.FOLDER, ascending = true))
                .map { it.displayName },
        )
        assertEquals(
            listOf("a.mp4", "b.mp4", "c.mp4"),
            VideoLibraryQuery.sort(videos, VideoSort(VideoSortField.FOLDER, ascending = false))
                .map { it.displayName },
        )
    }

    // ── 搜索 ────────────────────────────────────────────────────────────────

    @Test
    fun searchMatchesFileNameIgnoringCase() {
        val videos = listOf(
            video(id = 1, name = "Bravo.mp4", folderPath = "Movies"),
            video(id = 2, name = "alpha.mp4", folderPath = "Movies"),
        )

        assertEquals(
            listOf("Bravo.mp4"),
            VideoLibraryQuery.search(videos, "brav").map { it.displayName },
        )
        assertEquals(
            listOf("Bravo.mp4"),
            VideoLibraryQuery.search(videos, "BRAVO.mp4").map { it.displayName },
        )
    }

    @Test
    fun blankKeywordReturnsEveryVideo() {
        val videos = listOf(
            video(id = 1, name = "a.mp4"),
            video(id = 2, name = "b.mp4"),
        )

        // 清空搜索框不该把列表变成空表
        assertEquals(2, VideoLibraryQuery.search(videos, "").size)
        assertEquals(2, VideoLibraryQuery.search(videos, "   ").size)
    }

    @Test
    fun folderNameMatchingIsSwitchable() {
        // 文件名里没有 "sub"，只有文件夹名有
        val videos = listOf(video(id = 1, name = "clip.mp4", folderPath = "Movies/sub"))

        assertEquals(1, VideoLibraryQuery.search(videos, "sub", matchFolderName = true).size)
        // 关掉后应命中 0：这一条是「开关真的接上了」的反向判据
        assertEquals(0, VideoLibraryQuery.search(videos, "sub", matchFolderName = false).size)
    }

    // ── 文件夹归组与路径派生 ────────────────────────────────────────────────

    @Test
    fun groupByFolderAggregatesCountAndNewestTimestamp() {
        val videos = listOf(
            video(id = 1, name = "a.mp4", folderPath = "Movies/sub", dateMs = 10L),
            video(id = 2, name = "b.mp4", folderPath = "Movies/sub", dateMs = 30L),
            video(id = 3, name = "c.mp4", folderPath = "Movies", dateMs = 20L),
        )

        val folders = VideoLibraryQuery.groupByFolder(videos)

        // 文件夹名升序：Movies < sub（按 code point）
        assertEquals(listOf("Movies", "sub"), folders.map { it.name })
        assertEquals(listOf(1, 2), folders.map { it.videoCount })
        assertEquals(listOf(20L, 30L), folders.map { it.newestMs })
    }

    @Test
    fun groupByFolderNamesTheStorageRoot() {
        val folders = VideoLibraryQuery.groupByFolder(
            listOf(video(id = 1, name = "a.mp4", folderPath = "")),
        )

        assertEquals(listOf(LibraryFolderPath.ROOT_NAME), folders.map { it.name })
    }

    @Test
    fun folderPathPrefersRelativePathAndFallsBackToAbsoluteParent() {
        // 相对路径优先（去掉首尾斜杠）
        assertEquals("Movies/sub", LibraryFolderPath.of("Movies/sub/", "/storage/emulated/0/Movies/sub/a.mp4"))
        // 相对路径缺失 → 绝对父目录，**保留**开头的斜杠，与相对形态分属两个取值空间
        assertEquals("/storage/emulated/0/Movies", LibraryFolderPath.of(null, "/storage/emulated/0/Movies/a.mp4"))
        assertEquals("/storage/emulated/0/Movies", LibraryFolderPath.of("", "/storage/emulated/0/Movies/a.mp4"))
        // 裸文件名 + 无相对路径 → 空串（根目录）
        assertEquals("", LibraryFolderPath.of(null, "a.mp4"))
        assertEquals("", LibraryFolderPath.of(null, null))
    }

    @Test
    fun folderNameIsTheLastSegment() {
        assertEquals("sub", LibraryFolderPath.nameOf("Movies/sub"))
        assertEquals("Movies", LibraryFolderPath.nameOf("Movies"))
        assertEquals("Movies", LibraryFolderPath.nameOf("Movies/"))
        assertEquals(LibraryFolderPath.ROOT_NAME, LibraryFolderPath.nameOf(""))
    }

    @Test
    fun hiddenIsDecidedByDotPrefixedSegmentOrFileName() {
        assertTrue(LibraryFolderPath.isHidden("Movies/.private", "clip.mp4"))
        assertTrue(LibraryFolderPath.isHidden("", ".clip.mp4"))
        // 目录里含点号但段首不是点 → 不是隐藏（否则 "My.Movies" 会被整组误判）
        assertFalse(LibraryFolderPath.isHidden("My.Movies", "clip.mp4"))
        assertFalse(LibraryFolderPath.isHidden("Movies", "clip.mp4"))
    }

    // ── 装置 ────────────────────────────────────────────────────────────────

    private fun video(
        id: Long,
        name: String,
        folderPath: String = "Movies",
        dateMs: Long = 0L,
        size: Long = 0L,
        duration: Long = 0L,
        filePath: String? = null,
    ) = LibraryVideo(
        id = id,
        uri = Uri.parse("content://media/external/video/media/$id"),
        displayName = name,
        durationMs = duration,
        sizeBytes = size,
        dateModifiedMs = dateMs,
        folderPath = folderPath,
        width = 1920,
        height = 1080,
        filePath = filePath,
    )

    // ── MediaStore 与文件系统扫描的合流（接入「所有文件访问」之后的主要风险面） ──

    /**
     * 同一文件在两条取数路径里都会出现：合流必须收成**一行**，且保留 MediaStore 那条
     *（它带时长/宽高，扫描行只有体积与 mtime）。
     */
    @Test
    fun mergeFilesystemDropsScannedRowsAlreadyInMediaStore() {
        val stored = video(1L, "a.mp4", filePath = "/storage/emulated/0/Movies/a.mp4", duration = 5_000L)
        val scanned = listOf(
            video(2L, "a.mp4", folderPath = "Movies", filePath = "/storage/emulated/0/Movies/a.mp4"),
            video(3L, "only-in-scan.mp4", folderPath = ".hidden", filePath = "/storage/emulated/0/.hidden/only-in-scan.mp4"),
        )

        val merged = VideoLibraryQuery.mergeFilesystem(listOf(stored), scanned)

        assertEquals("两条路径命中的同一文件只能出现一行", 2, merged.size)
        assertEquals(
            "留下的必须是 MediaStore 那条（带时长），扫描行没有媒体列",
            1L,
            merged.first().id,
        )
        assertEquals(5_000L, merged.first().durationMs)
    }

    /** `_data` 取不到（真机上隐藏行可能如此）时退回「同名 + 同体积」判重。 */
    @Test
    fun mergeFallsBackToNameAndSizeWhenPathIsMissing() {
        val noPath = video(1L, "a.mp4", size = 2048L, filePath = null)
        val scanned = listOf(
            video(2L, "a.mp4", size = 2048L, filePath = "/storage/emulated/0/Movies/a.mp4"),
            video(3L, "a.mp4", size = 4096L, filePath = "/storage/emulated/0/Movies/other/a.mp4"),
        )

        val merged = VideoLibraryQuery.mergeFilesystem(listOf(noPath), scanned)

        assertEquals("同名同体积视作同一文件", 2, merged.size)
        assertEquals(
            "同名但体积不同的必须留下（是不同的文件）",
            listOf(1L, 3L),
            merged.map { it.id },
        )
    }

    @Test
    fun mergeWithoutScannedRowsIsIdentity() {
        val stored = listOf(video(1L, "a.mp4", filePath = "/x/a.mp4"))
        assertEquals("扫描行为空时必须原样返回（没授权时的路径不能顺手改动列表）", stored, VideoLibraryQuery.mergeFilesystem(stored, emptyList()))
    }

    // ── 隐藏分支的一票否决（源码级） ──────────────────────────────────────────

    /**
     * 隐藏分支**不得**再按路径二次判定隐藏。
     *
     * 为什么这条必须源码判：它坏掉的表现是「开关打开没作用」——列表只是没变化，
     * 没有任何异常、没有任何日志级别升高，纯函数门也够不到（判据在 `ContentResolver` 那条路上，
     * 而 Robolectric 装不了这个 URI 的假游标：`ShadowContentResolver.setCursor` 在这个 URI 上
     * 不生效，返回的是平台真实 schema 的空游标，装置控制不住被测路径，试过已弃用）。
     *
     * 反向实验（把 `if (requireHidden && !LibraryFolderPath.isHidden(folderPath, displayName)) continue`
     * 加回 `readVideos`）→ 本条红。
     */
    @Test
    fun hiddenBranchDoesNotSecondGuessTheScannerMark() {
        val source = stripComments(
            File("src/main/java/com/guanlan/compare/media/library/VideoLibraryQuery.kt").readText(),
        )
        assertFalse(
            "隐藏分支不得用 `LibraryFolderPath.isHidden` 反推：`relative_path`/`_data` 在隐藏行上" +
                "可能取不到（判出空串 → 整批静默丢掉，真机就是「打开开关没作用」），" +
                "而 selection 里的 `media_type=0` 本身已是扫描器打上的隐藏标记",
            source.contains("!LibraryFolderPath.isHidden("),
        )
    }
}
