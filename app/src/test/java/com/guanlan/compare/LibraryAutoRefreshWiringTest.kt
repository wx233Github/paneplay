package com.guanlan.compare

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 媒体库自动更新的接线门：只证明「观察者注册了、变更会触发重查、销毁会反注册」。
 * 真机运行时行为（新增视频是否真的出现在列表）另行验证。
 */
class LibraryAutoRefreshWiringTest {
    private fun read(relative: String): String {
        val f = File("src/main/java/com/guanlan/compare/$relative")
        assertTrue("找不到源文件 ${f.path}（工作目录=${File(".").absolutePath}）", f.exists())
        return f.readText()
    }

    @Test
    fun libraryWatchesMediaStoreAndRefreshes() {
        val code = read("MainActivity.kt")
        assertTrue(
            "必须注册 MediaStore 内容观察者，才能自动发现新增视频",
            code.contains("registerContentObserver(") &&
                code.contains("MediaStore.Files.getContentUri(") &&
                code.contains("libraryContentObserver"),
        )
        assertTrue(
            "观察者收到变更后必须触发媒体库刷新",
            code.contains("refreshLibrary(showIndicator = false)"),
        )
        assertTrue(
            "Activity 销毁时必须反注册观察者，避免泄漏",
            code.contains("unregisterContentObserver("),
        )
    }

    @Test
    fun autoRefreshUsesFastStorePath() {
        val code = read("MainActivity.kt")
        assertTrue(
            "自动刷新必须走 MediaStore 快路径（传 deepScan = false 跳过文件系统全量扫描），否则外部增删要等好几秒",
            code.contains("refreshLibrary(showIndicator = false, deepScan = false)"),
        )
        assertTrue(
            "去抖要足够短，否则反应比 Only Player 慢",
            code.contains("postDelayed(libraryObserverRefresh, 250L)"),
        )
    }

    @Test
    fun autoRefreshSyncsOnlyChangedIds() {
        val code = read("MainActivity.kt")
        assertTrue(
            "观察者要把变更 URI 的 _ID 收集起来（pendingChangedIds），按 ID 增量重查，而不是每次整表重扫",
            code.contains("pendingChangedIds") &&
                code.contains("lastPathSegment") &&
                code.contains("pendingFullRefresh"),
        )
        assertTrue(
            "增量重查必须走 queryByIds + refreshLibraryIncremental（对齐 only_player 的 syncMediaStoreItem）",
            code.contains("VideoLibraryQuery.queryByIds(") &&
                code.contains("refreshLibraryIncremental("),
        )
    }
}
