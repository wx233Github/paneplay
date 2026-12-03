package com.paneplay.media.library

import android.net.Uri
import com.paneplay.hasSnippet
import com.paneplay.stripComments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * 视频库纯逻辑门：排序 / 搜索 / 文件夹归组 / 路径派生。
 *
 * 走 Robolectric 只为一件事：`android.net.Uri.parse` 在裸 JUnit 下是 stub（会抛）。
 * 判据本身全部是纯函数，不碰 MediaStore、不需要设备。
 *
 * 排序的次级键（同值项按名称）是**判据的一部分**，不是实现细节：没有它，同日期/同体积项的
 * 先后由游标顺序决定，每次查询都可能不同，列表会自己跳 —— 故断言写成逐项精确顺序。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VideoLibraryQueryTest {
    /**
     * 三道收尾判据只许有一份实现：全量与增量两条取数路径都调 `refineCandidates`。
     *
     * 判据在这里而不是在行为层的原因：这两条路径都直接查 MediaStore / 遍历文件系统，
     * Robolectric 下拿不到真实 provider，行为门只能测到纯函数。真正会复发的缺陷是
     * 「增量路径又自己写一遍过滤」——一处改了另一处没改，表现为全量刷新剔掉的假 TS
     * 在下次观察者回调时被塞回列表。
     */
    @Test
    fun bothQueryPathsShareOneRefinementPipeline() {
        val src = stripComments(
            File("src/main/java/com/paneplay/media/library/VideoLibraryQuery.kt").readText(),
        )
        assertEquals(
            "refineCandidates 的调用点必须是 2（query + queryByIds），多一处就是又有路径自己写过滤",
            2,
            Regex("refineCandidates\\(").findAll(src).count() - 1, // 减去定义本身
        )
        assertEquals(
            "「确认已删」判据只许出现一次（共用流水线内部）",
            1,
            Regex("isConfirmedGoneByFile\\(").findAll(src).count() - 1,
        )
        assertEquals(
            "容器内容复核只许出现一次",
            1,
            Regex("looksLikeRealVideoContainer\\(").findAll(src).count() - 1,
        )
    }

    /**
     * 回收站/写入中的行必须被查询层过滤掉：`.trashed-` 由文件系统扫描层跳过，而 MediaStore 里的
     * IS_TRASHED / IS_PENDING 行需要 selection 显式排除，否则「删掉的视频还会留在库里」。
     */
    @Test
    fun visibleAndHiddenQueriesExcludeTrashedAndPendingRows() {
        val src = stripComments(
            File("src/main/java/com/paneplay/media/library/VideoLibraryQuery.kt").readText(),
        )
        assertTrue("可见集必须走 trashAndPendingSelection()", src.hasSnippet("selection = trashAndPendingSelection()"))
        val occurrences = src.split("trashAndPendingSelection()").size - 1
        assertTrue("可见集与隐藏集都要拼它（至少两处调用）", occurrences >= 2)
        assertTrue("R 起过滤 IS_TRASHED", src.hasSnippet("MediaStore.MediaColumns.IS_TRASHED"))
        assertTrue("过滤 IS_PENDING", src.hasSnippet("MediaStore.MediaColumns.IS_PENDING"))
    }

    /** 回收站残留判定：`.trashed-`/`.pending-` 文件名，或位于 `.MediaTrash` 等目录。 */
    @Test
    fun trashArtifactsAreRecognised() {
        assertTrue(
            VideoLibraryQuery.isTrashArtifact(
                video(1L, "a.mp4", filePath = "/storage/emulated/0/Download/.trashed-17-a.mp4"),
            ),
        )
        assertTrue(
            VideoLibraryQuery.isTrashArtifact(
                video(2L, "b.mp4", filePath = "/storage/emulated/0/.MediaTrash/b.mp4"),
            ),
        )
        assertTrue(
            VideoLibraryQuery.isTrashArtifact(
                video(3L, ".pending-9-c.mp4", filePath = null),
            ),
        )
        assertFalse(
            VideoLibraryQuery.isTrashArtifact(
                video(4L, "d.mp4", filePath = "/storage/emulated/0/Movies/d.mp4"),
            ),
        )
    }

    /** 查询层必须按「回收站判定 + 文件是否还在」清理陈旧行；存在性校验要挂在权限之下。 */
    @Test
    fun queryPrunesTrashAndGoneFilesBehindPermissionGate() {
        val src = stripComments(
            File("src/main/java/com/paneplay/media/library/VideoLibraryQuery.kt").readText(),
        )
        assertTrue("必须按形态剔除回收站残留", src.hasSnippet("isTrashArtifact("))
        assertTrue("必须只剔「确认已删」（父目录可读但文件不在）", src.hasSnippet("isConfirmedGoneByFile("))
        assertTrue(
            "存在性校验必须挂在 AllFilesAccess 之下，否则无权限时会把整库误清空",
            src.hasSnippet("AllFilesAccess.isGranted(context)"),
        )
    }

    /** 增量查询必须分片 + 失败返回 null（区分「已删除」与「读不到」）。 */
    @Test
    fun queryByIdsChunksAndSignalsFailure() {
        val src = stripComments(
            File("src/main/java/com/paneplay/media/library/VideoLibraryQuery.kt").readText(),
        )
        assertTrue("queryByIds 必须按 IDS_PER_QUERY 分批，避免 SQLite 变量上限", src.hasSnippet("idList.chunked(IDS_PER_QUERY)"))
        assertTrue(
            "查询失败必须返回 Failed（不能当空结果，否则一次 provider 抖动会被读成「这些行都被删了」）",
            src.hasSnippet("getOrElse { return LibraryQueryOutcome.Failed }"),
        )
        assertTrue("IDS_PER_QUERY 必须定义且合理", src.hasSnippet("IDS_PER_QUERY = 500"))
    }

    @Test
    fun filesystemScanIsOptionalForFastRefresh() {
        val src = stripComments(
            File("src/main/java/com/paneplay/media/library/VideoLibraryQuery.kt").readText(),
        )
        assertTrue("query 必须可关闭文件系统扫描（自动刷新快路径）", src.hasSnippet("includeFilesystemScan: Boolean = true"))
        assertTrue(
            "扫描要同时受开关与权限双重门控",
            src.hasSnippet("includeFilesystemScan && AllFilesAccess.isGranted(context)"),
        )
    }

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
    fun groupByFolderAggregatesCountNewestSizeAndDuration() {
        val videos = listOf(
            video(id = 1, name = "a.mp4", folderPath = "Movies/sub", dateMs = 10L, size = 100L, duration = 1_000L),
            video(id = 2, name = "b.mp4", folderPath = "Movies/sub", dateMs = 30L, size = 200L, duration = 2_000L),
            video(id = 3, name = "c.mp4", folderPath = "Movies", dateMs = 20L, size = 400L, duration = 3_000L),
        )

        // 按名字排，才能稳定地逐项比对（默认档是日期降序，见下一条门）
        val folders = VideoLibraryQuery.groupByFolder(videos, VideoSort(VideoSortField.NAME, ascending = true))

        assertEquals(listOf("Movies", "sub"), folders.map { it.name })
        assertEquals(listOf(1, 2), folders.map { it.videoCount })
        assertEquals(listOf(20L, 30L), folders.map { it.newestMs })
        // 合计值：大小与时长都按组内求和（用户 2026-11-17 定「取合计值」）
        assertEquals(listOf(400L, 300L), folders.map { it.totalSizeBytes })
        assertEquals(listOf(3_000L, 3_000L), folders.map { it.totalDurationMs })
    }

    /**
     * 文件夹总览必须**跟随用户选的排序档**。
     *
     * 真机报障（2026-11-17）：「文件夹模式的排序没效果」。根因是这里原先写死按名字升序，
     * 把用户选的档整层覆盖 —— 这条门逐档断言，任一只剩「按名字」就会红。
     */
    @Test
    fun groupByFolderFollowsTheChosenSortFieldAndDirection() {
        val videos = listOf(
            video(id = 1, name = "a.mp4", folderPath = "Small", dateMs = 10L, size = 100L, duration = 1_000L),
            video(id = 2, name = "b.mp4", folderPath = "Big", dateMs = 90L, size = 900L, duration = 9_000L),
            video(id = 3, name = "c.mp4", folderPath = "Mid", dateMs = 50L, size = 500L, duration = 5_000L),
        )

        fun order(field: VideoSortField, ascending: Boolean) =
            VideoLibraryQuery.groupByFolder(videos, VideoSort(field, ascending)).map { it.name }

        assertEquals("日期升序", listOf("Small", "Mid", "Big"), order(VideoSortField.DATE, ascending = true))
        assertEquals("日期降序", listOf("Big", "Mid", "Small"), order(VideoSortField.DATE, ascending = false))
        assertEquals("大小升序", listOf("Small", "Mid", "Big"), order(VideoSortField.SIZE, ascending = true))
        assertEquals("大小降序", listOf("Big", "Mid", "Small"), order(VideoSortField.SIZE, ascending = false))
        assertEquals("时长升序", listOf("Small", "Mid", "Big"), order(VideoSortField.DURATION, ascending = true))
        assertEquals("时长降序", listOf("Big", "Mid", "Small"), order(VideoSortField.DURATION, ascending = false))
        assertEquals("名字升序", listOf("Big", "Mid", "Small"), order(VideoSortField.NAME, ascending = true))
        assertEquals("名字降序", listOf("Small", "Mid", "Big"), order(VideoSortField.NAME, ascending = false))
        // 「位置」档对文件夹这一层没有意义，退化成名字序（不是原样不动）
        assertEquals("位置档退化成名字升序", listOf("Big", "Mid", "Small"), order(VideoSortField.FOLDER, ascending = true))
    }

    /**
     * 同值时必须用名字兜底：没有兜底键时，两个同大小/同日期的文件夹每次刷新都可能换位置
     * （`groupBy` 的 Map 迭代顺序不保证稳定）。用户 2026-11-17 明确同意这条口径。
     */
    @Test
    fun groupByFolderBreaksTiesByName() {
        val videos = listOf(
            video(id = 1, name = "a.mp4", folderPath = "Zeta", dateMs = 10L, size = 100L),
            video(id = 2, name = "b.mp4", folderPath = "Alpha", dateMs = 10L, size = 100L),
        )

        assertEquals(
            "大小相同时按名字升序兜底",
            listOf("Alpha", "Zeta"),
            VideoLibraryQuery.groupByFolder(videos, VideoSort(VideoSortField.SIZE, ascending = false)).map { it.name },
        )
        assertEquals(
            "名字档本身是降序，故方向跟着走（兜底只在主键相等时才生效）",
            listOf("Zeta", "Alpha"),
            VideoLibraryQuery.groupByFolder(videos, VideoSort(VideoSortField.NAME, ascending = false)).map { it.name },
        )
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

    /**
     * `.ts` 家族必须按容器内容复核：伪装成 `.ts` 的文本被剔，真 TS 保留，非 TS 不看内容，无路径不可校验则保留。
     */
    @Test
    fun tsFamilyIsVerifiedByContainerNotByExtension() {
        val dir = File(System.getProperty("java.io.tmpdir"), "tsverify-${System.nanoTime()}").apply { mkdirs() }
        try {
            val realTs = File(dir, "real.ts").apply {
                val bytes = ByteArray(188 * 6)
                for (i in 0 until 6) bytes[i * 188] = 0x47
                writeBytes(bytes)
            }
            val fakeTs = File(dir, "vite.config.ts").apply { writeText("export default {}\n".repeat(20)) }
            assertTrue(
                "真 TS（包边界 0x47）应保留",
                VideoLibraryQuery.looksLikeRealVideoContainer(video(1L, "real.ts", filePath = realTs.absolutePath)),
            )
            assertFalse(
                "文本伪装 .ts 应被剔",
                VideoLibraryQuery.looksLikeRealVideoContainer(video(2L, "vite.config.ts", filePath = fakeTs.absolutePath)),
            )
            assertTrue(
                "非 TS 不看内容直接保留",
                VideoLibraryQuery.looksLikeRealVideoContainer(video(3L, "a.mp4", filePath = "/nonexistent/a.mp4")),
            )
            assertTrue(
                "无绝对路径无法校验 → 保留",
                VideoLibraryQuery.looksLikeRealVideoContainer(video(4L, "x.ts", filePath = null)),
            )
        } finally {
            dir.deleteRecursively()
        }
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
            File("src/main/java/com/paneplay/media/library/VideoLibraryQuery.kt").readText(),
        )
        assertFalse(
            "隐藏分支不得用 `LibraryFolderPath.isHidden` 反推：`relative_path`/`_data` 在隐藏行上" +
                "可能取不到（判出空串 → 整批静默丢掉，真机就是「打开开关没作用」），" +
                "而 selection 里的 `media_type=0` 本身已是扫描器打上的隐藏标记",
            source.hasSnippet("!LibraryFolderPath.isHidden("),
        )
    }

    @Test
    fun incrementalMergeReplacesChangedRowsAndDropsDeleted() {
        val previous = listOf(
            video(id = 1, name = "a.mp4", dateMs = 10, filePath = "/v/a.mp4"),
            video(id = 2, name = "b.mp4", dateMs = 20, filePath = "/v/b.mp4"),
            video(id = 3, name = "c.mp4", dateMs = 30, filePath = "/v/c.mp4"),
        )
        // 2 被改名/改写；3 被删除（不在 currentRows）；4 是新增
        val current = listOf(
            video(id = 2, name = "b-renamed.mp4", dateMs = 25, filePath = "/v/b.mp4"),
            video(id = 4, name = "d.mp4", dateMs = 40, filePath = "/v/d.mp4"),
        )
        val merged = VideoLibraryQuery.applyChangedRows(previous, setOf(2L, 3L, 4L), current)
        assertEquals(
            "变更行替换、删除行移除、新增行加入",
            listOf(1L, 2L, 4L),
            merged.map { it.id }.sorted(),
        )
        assertEquals("b-renamed.mp4", merged.first { it.id == 2L }.displayName)
        assertTrue("id=3 已删除必须消失", merged.none { it.id == 3L })
    }

    @Test
    fun incrementalMergeDropsScannedTwinWhenStoreRowArrives() {
        // y.mp4 之前只有文件系统扫描行（合成 id），现在 MediaStore 收录了同路径（新 id 31）→ 旧扫描行让位
        val previous = listOf(
            video(id = 7, name = "x.mp4", filePath = "/v/x.mp4"),
            video(id = 9_000_000_00031L, name = "y.mp4", filePath = "/v/y.mp4"),
        )
        val current = listOf(video(id = 31, name = "y.mp4", filePath = "/v/y.mp4"))
        val merged = VideoLibraryQuery.applyChangedRows(previous, setOf(31L), current)
        assertEquals(listOf(7L, 31L), merged.map { it.id }.sorted())
        assertEquals(
            "同一路径只能留一行（MediaStore 行让扫描行让位）",
            1,
            merged.count { it.filePath == "/v/y.mp4" },
        )
    }
}
