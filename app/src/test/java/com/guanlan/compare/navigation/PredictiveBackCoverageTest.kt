package com.guanlan.compare.navigation

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 预测返回的**覆盖面**门：挡住「开关打开后没人接管返回」这一类功能性缺口。
 *
 * 真机/代码审计发现的两处缺口，各自都有明确的失败形态：
 * ① 设置页停在**分组列表**（`currentGroup == null`）时按返回：宿主的普通 BackHandler 带
 *    `!predictiveBackEnabled` 已让位，二级页处理器又只认 `currentGroup != null` → 落到系统默认，
 *    表现是「按返回直接退出 App」；
 * ② 「全部会话」整页覆盖层只有普通 BackHandler → 开预测返回后没有跟手预览，与库页下钻不一致。
 *
 * 这类门只能判源码结构（Compose 手势无法在 JVM 单测里真滑），所以断言的是**接线**：
 * 处理器存在、enabled 条件正确、落地调用了关闭。
 */
class PredictiveBackCoverageTest {

    private fun strip(text: String): String = text.lineSequence()
        .filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }
        .joinToString("\n")

    @Test
    fun settingsRootHasPredictiveBackThatClosesThePage() {
        val src = strip(File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText())
        assertTrue(
            "设置页根层必须有预测返回处理器（否则开关打开后按返回会退出 App）",
            src.contains("PredictiveBackHandler(enabled = overlayVisible && currentGroup == null && predictiveBackEnabled)"),
        )
        assertTrue(
            "落地必须真的关页，且在补间期间复核「还停在分组列表」",
            src.contains("if (currentGroup == null) onCloseSettings()"),
        )
        assertTrue(
            "取消路径必须滑回原位（不能停在半路）",
            src.contains("animateSubPage(rootProgress, rootFling, 0f)"),
        )
        assertTrue(
            "根层离场必须用**统一变换**（位移 + 缩 0.9 + 设备圆角），" +
                "不许自己写「淡出 + 轻微缩小」——用户指出过「返回效果和设置页的不一样」",
            src.contains(".predictivePageBack(rootProgress, rootFling, rootDeviceCorner)"),
        )
    }

    @Test
    fun hostPassesTheCloseCallbackIntoSettings() {
        val src = strip(File("src/main/java/com/guanlan/compare/MainActivity.kt").readText())
        assertTrue(
            "宿主必须把 closeSettings 传进设置页：漏传时根层预测返回无处落地（有默认值就会静默失效，故不给默认值）",
            src.contains("onCloseSettings = ::closeSettings"),
        )
    }

    @Test
    fun allSessionsPageHasPredictiveBack() {
        val src = strip(File("src/main/java/com/guanlan/compare/feature/home/HomeScreen.kt").readText())
        assertTrue(
            "「全部会话」整页必须接预测返回（与库页下钻同级）",
            src.contains("PredictiveBackHandler(enabled = active && predictiveBackEnabled)"),
        )
        assertTrue(
            "普通返回与预测返回必须按开关互斥，否则一次返回被处理两次",
            src.contains("BackHandler(enabled = active && !predictiveBackEnabled) { onDismiss() }"),
        )
        assertTrue(
            "离场必须用统一变换（与设置页同一套）",
            src.contains(".predictivePageBack(backProgress, backFling, backDeviceCorner)"),
        )
    }

    @Test
    fun folderScopePageHasPredictiveBack() {
        val src = strip(File("src/main/java/com/guanlan/compare/feature/home/FolderScopeSheet.kt").readText())
        assertTrue(
            "显示范围/管理文件夹（媒体库下的整页）必须接预测返回：它与设置页二级页同形",
            src.contains("PredictiveBackHandler(enabled = predictiveBackEnabled)"),
        )
        assertTrue(
            "普通返回必须让位给预测返回（否则一次返回被处理两次）",
            src.contains("BackHandler(enabled = !predictiveBackEnabled) { onDismiss() }"),
        )
        assertTrue(
            "离场用统一变换",
            src.contains(".predictivePageBack(backProgress, backFling, backDeviceCorner)"),
        )
    }

    @Test
    fun allSessionsPageKeepsNoDuplicateBackHandler() {
        val src = strip(File("src/main/java/com/guanlan/compare/feature/home/HomeScreen.kt").readText())
        assertTrue(
            "不许留旧的「无条件 BackHandler」写法（那会让预测返回永远不生效）",
            !src.contains("BackHandler(enabled = active) { onDismiss() }"),
        )
    }
}
