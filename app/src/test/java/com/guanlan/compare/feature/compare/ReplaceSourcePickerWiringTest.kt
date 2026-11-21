package com.guanlan.compare.feature.compare

import com.guanlan.compare.stripComments
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「更换该路视频」入口的接线门（源码扫描）。
 *
 * 锁两件事：
 * 1. 点击「更换该路视频」不再直接拉起系统文件选择器，而是先弹视频库选择面板
 *    （`replacePickerIndex = idx`）；
 * 2. 面板里有「从文件管理器选择」入口，且列表用视频库缩略图渲染。
 *
 * 这些是编译器管不到的接线（漏一根线仍能编译通过、但功能失效），故用源码门兜住。
 */
class ReplaceSourcePickerWiringTest {

    private fun read(path: String) = File("src/main/java/com/guanlan/compare/$path").readText()

    private val mainActivity by lazy { stripComments(read("MainActivity.kt")) }
    private val sheet by lazy { stripComments(read("feature/compare/ReplaceSourceSheet.kt")) }

    @Test
    fun replaceEntryOpensLibrarySheetInsteadOfSystemPickerDirectly() {
        assertTrue(
            "更换入口应先设置 replacePickerIndex 弹面板",
            mainActivity.contains("if (idx in selectedUris.indices) replacePickerIndex = idx"),
        )
        assertTrue(
            "MainActivity 应渲染 ReplaceSourceSheet",
            mainActivity.contains("ReplaceSourceSheet("),
        )
        assertTrue(
            "replacePickerIndex 需是 state，变更才能触发重组",
            mainActivity.contains("replacePickerIndex by mutableStateOf<Int?>(null)"),
        )
    }

    @Test
    fun sheetHasFileManagerEntryAndLibraryList() {
        assertTrue(sheet.contains("onOpenFileManager"))
        assertTrue(sheet.contains("从文件管理器选择"))
        assertTrue("列表用视频库缩略图", sheet.contains("LibraryVideoThumbnail("))
    }
}
