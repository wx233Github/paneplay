package com.paneplay.ui.theme

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.paneplay.hasSnippet

/**
 * 设置页**摆放位置**门（源码级）。
 *
 * 真机报障「设置页无法从项目页进入、从播放页可以」的根因：覆盖层被写进了页面级条件**内部**，
 * 项目库页该条件为假 → 覆盖层压根不在页面树里 → 点设置键把开关置 true 也没人渲染。
 *
 * 2026-11-15 起设置页是**首页内容区的一个目的地**（`HomeDestination.SETTINGS`），与三个 tab 平级、
 * 走同一台 `AnimatedContent`，不再是一条压在首页之上的宿主页。本门钉住这三件事：
 * 它只在常驻外壳里渲染、它只有一份整窗（另一份只能是 0 尺寸预热）、返回语义是回原 tab。
 * 行为面由 `HomeSettingsEntryTest`（真实点击项目库页的设置入口）守。
 */
class SettingsOverlayPlacementTest {

    private val home: String
        get() = File("src/main/java/com/paneplay/feature/home/HomeScreen.kt").readText()

    @Test
    fun settingsPageLivesInTheAlwaysComposedShell() {
        val src = home
        assertTrue(
            "设置必须是内容区的一个目的地（不是压在首页之上的宿主页）",
            src.hasSnippet("HomeDestination.SETTINGS -> Surface(") &&
                !src.hasSnippet("name = \"settings\""),
        )
        // 目的地由 `settingsOpen` 推导：外壳无条件组合，设置页只在目的地等于它时才画 ——
        // 因此它不可能因为某个页面级条件为假而"根本不在树里"（真机报障的那个形态）。
        assertTrue(
            "目的地必须由 settingsOpen 推导（外壳无条件在场，页面级条件管不到它）",
            src.hasSnippet("val destination = if (settingsOpen) HomeDestination.SETTINGS else HomeDestination.of(activeTab)"),
        )
        // 两处：① 目的地分支里那份整窗；② 0 尺寸的空闲预热副本（组合一帧即撤）
        assertTrue(
            "settingsContent 只许两处（整窗目的地 + 0 尺寸预热）",
            src.split("settingsContent(").size - 1 == 2 &&
                src.hasSnippet("Box(Modifier.size(0.dp)) { settingsContent("),
        )
        assertTrue(
            "设置是内容区里的一项，**不许**自己拦返回：停在分组列表按返回要交给系统（回桌面、播 back-to-home 动画）。" +
                "真机 2026-10-28 报过「设置首页无法直接返回桌面」——病根就是这里多了一枚 BackHandler(settingsOpen)",
            !src.hasSnippet("BackHandler(enabled = settingsOpen)") &&
                !src.hasSnippet("switchTab(settingsBackTab)"),
        )
        assertFalse(
            "不许再用「底栏目的地」那套宿主 kind 来画设置（它已随宿主页一起撤除）",
            src.hasSnippet("PredictivePageKind.Destination"),
        )
    }

    @Test
    fun homeShellIsCalledUnconditionally() {
        val main = File("src/main/java/com/paneplay/MainActivity.kt").readText()
        // 首页外壳（以及它内部常驻的设置容器）必须无条件渲染：被任何页面级条件包住时，
        // 项目库页就点不开设置（真机报障过一次）
        assertTrue("宿主必须把设置内容交给首页外壳", main.hasSnippet("settingsContent = {"))
        assertTrue(
            "首页外壳必须存在且只有一处（实际 ${main.split("HomeScreen(").size - 1} 处）",
            main.split("HomeScreen(").size - 1 == 1,
        )
    }
}
