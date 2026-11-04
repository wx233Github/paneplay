package com.guanlan.compare.ui.theme

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 设置页**摆放位置**门（源码级）。
 *
 * 真机报障「设置页无法从项目页进入、从播放页可以」的根因：覆盖层被写进了
 * `if (selectedUris.size >= 2 && appDestination != PROJECTS) { CompareScreen(...) }` 块**内部**，
 * 项目库页该条件为假 → 覆盖层压根不在页面树里 → 点设置键把开关置 true 也没人渲染。
 * 编译期完全发现不了（作用域合法、参数齐全）。
 *
 * 2026-10-28 起设置页住在**首页外壳的常驻容器栈**里（`HomeScreen`，`settingsContent` 只此一处），
 * 不再由 `MainActivity` 在页面级条件后面直接渲染 —— 本门判「它落在常驻栈里、且是整窗 Surface」，
 * 行为面由 `HomeSettingsEntryTest`（真实点击项目库页的设置入口）守。
 */
class SettingsOverlayPlacementTest {

    private val home: String
        get() = File("src/main/java/com/guanlan/compare/feature/home/HomeScreen.kt").readText()

    @Test
    fun settingsPageLivesInTheAlwaysComposedShell() {
        val src = home
        val hostLine = src.indexOf("name = \"settings\"")
        assertTrue("HomeScreen 里找不到设置页的宿主页（name = \"settings\"）", hostLine > 0)

        // ① 设置页必须落在「收藏夹」宿主的**底页**里（= 容器栈的常驻层，宿主不激活时也组合）
        assertTrue(
            "设置页必须在容器栈的底页里（早于收藏夹宿主的前景层）",
            src.indexOf("name = \"favorite-folder\"") in 1 until hostLine,
        )
        // ② settingsContent 只许一处，且在该层内
        assertTrue(
            "settingsContent 只许渲染一处，且在设置页整窗 Surface 里",
            src.split("settingsContent(").size - 1 == 1 &&
                src.indexOf("settingsContent(snackbarHostState)") > hostLine,
        )
        // ③ 该层必须夹在宿主的 `backdrop = {` 与它的 `content = {` 之间（= 常驻底页，
        //    不是某个条件/分支里的兄弟节点）。结构比"有没有 id"更难被误判：宿主不激活时
        //    backdrop 照常组合，页面不会因为开关为假而从树里消失（真机报障的形态）。
        val firstContent = src.indexOf("content = { closeAnimated ->")
        assertTrue(
            "设置页必须是容器的常驻底页（应夹在 backdrop 与 content 之间）",
            firstContent > hostLine && hostLine > src.indexOf("backdrop = {"),
        )
        // ④ 它是**底栏目的地**而不是压出来的层级页：整屏滑、不接管返回（返回仍回桌面）
        assertTrue(
            "设置页必须声明 kind = PredictivePageKind.Destination",
            src.contains("kind = PredictivePageKind.Destination"),
        )
    }

    @Test
    fun homeShellIsCalledUnconditionally() {
        val main = File("src/main/java/com/guanlan/compare/MainActivity.kt").readText()
        // 首页外壳（以及它内部常驻的设置容器）必须无条件渲染：被任何页面级条件包住时，
        // 项目库页就点不开设置（真机报障过一次）
        assertTrue("宿主必须把设置内容交给首页外壳", main.contains("settingsContent = {"))
        assertTrue(
            "首页外壳必须存在且只有一处（实际 ${main.split("HomeScreen(").size - 1} 处）",
            main.split("HomeScreen(").size - 1 == 1,
        )
    }
}
