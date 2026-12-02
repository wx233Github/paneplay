package com.paneplay.ui.theme

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.paneplay.hasSnippet

/**
 * 「模态遮罩只有一个真源」的门。
 *
 * 挡的是已经发生过的分叉：预测返回的层间压暗是 0.5，而面板吃 `Dialog` 系统默认 0.6
 * （真机截图实测：面板底色 244、面板外 100 → 反推 0.59）。两处都偏重，且互不相干。
 */
class ScrimWiringTest {

    private fun strip(text: String): String = text.lineSequence()
        .filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }
        .joinToString("\n")

    @Test
    fun modalScrimIsThirtyTwoPercent() {
        assertEquals(
            "模态遮罩强度必须是 0.32（对齐 Material 3 scrim）",
            0.32f,
            Scrim.Modal,
            0.0001f,
        )
    }

    @Test
    fun predictiveBackScrimUsesTheSharedConstant() {
        val src = strip(
            File("src/main/java/com/paneplay/navigation/PredictiveBackMotion.kt").readText(),
        )
        assertTrue(
            "返回手势的层间压暗必须引用 Scrim.Modal，不许再写自己的字面量",
            src.hasSnippet("BACKGROUND_SCRIM_MAX = com.paneplay.ui.theme.Scrim.Modal"),
        )
    }

    @Test
    fun panelsSetWindowDimExplicitly() {
        val src = strip(File("src/main/java/com/paneplay/ui/glass/BottomPanel.kt").readText())
        assertTrue(
            "面板的 dim 必须是形参、默认值取 Scrim.Modal（DialogProperties 没有 dim 参数，不设就吃系统默认 0.6）",
            src.hasSnippet("dim: Float = Scrim.Modal"),
        )
        assertTrue(
            "dim 要真的落到窗口上，且夹在 0..1",
            src.hasSnippet("setDimAmount(dim.coerceIn(0f, 1f))"),
        )
        assertTrue(
            "dim = 0f 时必须连 FLAG_DIM_BEHIND 一起摘（只设 0f 而留着 flag，某些版本仍压一层）",
            src.hasSnippet("clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)"),
        )
        assertTrue(
            "「点面板外关闭」的透明点击层必须保留（它跟遮罩强度无关）",
            src.hasSnippet("onClick = onDismiss"),
        )
    }

    @Test
    fun overlayScrimIsDrivenByTheHostsOwnProgress() {
        val host = strip(
            File("src/main/java/com/paneplay/navigation/PredictivePageBackHost.kt").readText(),
        )
        assertTrue(
            "层间压暗必须由宿主自己的进度驱动（全局 depth/层号注册表已退役）",
            host.hasSnippet("backgroundScrimAlpha(") && host.hasSnippet("state.progress.floatValue"),
        )
        listOf(
            "ui/theme/SettingsDialog.kt",
            "feature/home/HomeScreen.kt",
            "feature/home/FolderScopeSheet.kt",
        ).forEach { path ->
            val src = strip(File("src/main/java/com/paneplay/$path").readText())
            assertFalse(
                "$path 不许再自己算压暗/补位（那是宿主的三层结构）",
                src.hasSnippet("backgroundScrimAlpha(") || src.hasSnippet("backgroundShiftPx("),
            )
        }
    }
}
