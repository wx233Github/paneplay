package com.guanlan.compare.feature.home

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 视频库页系统返回的优先级表（纯函数门）。
 *
 * 真机报障「在文件夹里按返回到桌面」= 这一页压根没有处理返回，事件掉给了 Activity 的默认 `finish()`。
 * 加处理之后要防的是**优先级写反**：搜索态与下钻态同时成立时，返回必须先关搜索。
 */
class LibraryBackPolicyTest {

    @Test
    fun backInsideAFolderLeavesTheFolder() {
        assertEquals(
            "下钻态下返回必须退回文件夹总览（不是退出 App）",
            LibraryBackAction.EXIT_FOLDER,
            libraryBackAction(openedFolderPath = "Movies/2024", searchActive = false),
        )
    }

    @Test
    fun searchWinsOverFolderExit() {
        assertEquals(
            "搜索框还开着时返回先关搜索：否则会一步退回总览、把关键词留在框里",
            LibraryBackAction.NONE,
            libraryBackAction(openedFolderPath = "Movies/2024", searchActive = true),
        )
    }

    @Test
    fun flatListBackIsNotHandledHere() {
        assertEquals(
            "平铺列表（没有下钻态）返回不归这一页管：让给宿主，否则首页返回被吞掉",
            LibraryBackAction.NONE,
            libraryBackAction(openedFolderPath = null, searchActive = false),
        )
    }

    @Test
    fun searchInFlatListIsOnlySearchesBusiness() {
        assertEquals(
            "平铺列表的搜索态同上：由搜索那枚处理",
            LibraryBackAction.NONE,
            libraryBackAction(openedFolderPath = null, searchActive = true),
        )
    }
}
