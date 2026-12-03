package com.paneplay

import com.paneplay.hasSnippet
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 媒体库自动更新的接线门：只证明「观察者注册了、变更会触发重查、销毁会反注册」。
 * 真机运行时行为（新增视频是否真的出现在列表）另行验证。
 *
 * 2026-11-20 重构（评审候选 2）：观察者 + 去抖从 `MainActivity` 抽到了
 * `media/library/MediaStoreChangeWatcher.kt`，故注册/反注册/去抖/按 ID 收集改查该文件；
 * 刷新分流（快路径 / 增量）仍在 `MainActivity` 侧。
 */
class LibraryAutoRefreshWiringTest {
    private fun read(relative: String): String {
        val f = File("src/main/java/com/paneplay/$relative")
        assertTrue("找不到源文件 ${f.path}（工作目录=${File(".").absolutePath}）", f.exists())
        return f.readText()
    }

    private val watcher by lazy { read("media/library/MediaStoreChangeWatcher.kt") }

    /**
     * 「查询失败」不能当成「库里是空的」。
     *
     * 原先两条取数路径失败都返回空表，调用方据此把列表覆盖成空、还把空表写进冷启动播种缓存
     * ——一次 provider 抖动就表现成「视频突然全没了，重启也没恢复」。
     * 现在失败是单独的 `LibraryQueryOutcome.Failed`，刷新必须保留旧列表并跳过写盘。
     */
    @Test
    fun failedQueryKeepsTheListAndSkipsTheCacheWrite() {
        val code = read("MainActivity.kt")
        assertTrue(
            "全量刷新的失败分支必须提前 return（否则会继续覆盖列表）",
            code.hasSnippet("lib:refresh query-failed keep=") && code.hasSnippet("return@launch"),
        )
        val failedBranch = code.substringAfter("LibraryQueryOutcome.Failed -> {")
            .substringBefore("return@launch")
        assertTrue("失败分支里不许出现覆盖列表的写入", !failedBranch.contains("libraryVideos = rows"))
        // 写盘只在拿到 Rows 之后：失败分支提前 return，因此不会走到这里
        val saveAt = code.indexOf("libraryVideoCache.save(rows)")
        val rowsAt = code.indexOf("LibraryQueryOutcome.Rows -> outcome.rows")
        assertTrue("落盘必须晚于「拿到 Rows」这一步", saveAt > rowsAt && rowsAt >= 0)
    }

    @Test
    fun libraryWatchesMediaStoreAndRefreshes() {
        assertTrue(
            "必须注册 MediaStore 内容观察者，才能自动发现新增视频",
            watcher.hasSnippet("registerContentObserver(") &&
                watcher.hasSnippet("MediaStore.Files.getContentUri("),
        )
        val code = read("MainActivity.kt")
        assertTrue(
            "MainActivity 要用这个观察者并启动它",
            code.hasSnippet("MediaStoreChangeWatcher(") && code.hasSnippet(".also { it.start() }"),
        )
        assertTrue(
            "显示内容变更后必须触发媒体库刷新（快路径）",
            code.hasSnippet("refreshLibrary(showIndicator = false, deepScan = false)"),
        )
        assertTrue(
            "观察者必须有反注册（stop），Activity 销毁时调用，避免泄漏",
            watcher.hasSnippet("unregisterContentObserver("),
        )
        assertTrue("Activity 销毁时必须停掉观察者", code.hasSnippet("mediaWatcher?.stop()"))
    }

    @Test
    fun autoRefreshUsesFastStorePath() {
        val code = read("MainActivity.kt")
        assertTrue(
            "自动刷新必须走 MediaStore 快路径（传 deepScan = false 跳过文件系统全量扫描），否则外部增删要等好几秒",
            code.hasSnippet("refreshLibrary(showIndicator = false, deepScan = false)"),
        )
        assertTrue(
            "去抖要足够短（250ms），否则反应比 Only Player 慢",
            watcher.hasSnippet("windowMs: Long = 250L") && watcher.hasSnippet("postDelayed(fire, windowMs)"),
        )
    }

    @Test
    fun autoRefreshSyncsOnlyChangedIds() {
        assertTrue(
            "观察者要把变更 URI 的 _ID 收集起来（ids），并按标记区分「说不清哪条 → 整表重查」",
            watcher.hasSnippet("lastPathSegment") &&
                watcher.hasSnippet("ids.add(") &&
                watcher.hasSnippet("full = true"),
        )
        val code = read("MainActivity.kt")
        assertTrue(
            "增量重查必须走 queryByIds + refreshLibraryIncremental（对齐 only_player 的 syncMediaStoreItem）",
            code.hasSnippet("VideoLibraryQuery.queryByIds(") &&
                code.hasSnippet("refreshLibraryIncremental(") &&
                code.hasSnippet("planLibraryRefresh("),
        )
    }
}
