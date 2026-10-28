package com.guanlan.compare.ui.theme

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
            File("src/main/java/com/guanlan/compare/navigation/PredictiveBackMotion.kt").readText(),
        )
        assertTrue(
            "返回手势的层间压暗必须引用 Scrim.Modal，不许再写自己的字面量",
            src.contains("BACKGROUND_SCRIM_MAX = com.guanlan.compare.ui.theme.Scrim.Modal"),
        )
    }

    @Test
    fun panelsSetWindowDimExplicitly() {
        val src = strip(File("src/main/java/com/guanlan/compare/ui/glass/BottomPanel.kt").readText())
        assertTrue(
            "面板必须显式设 dim（DialogProperties 没有 dim 参数，不设就吃系统默认 0.6）",
            src.contains("setDimAmount(com.guanlan.compare.ui.theme.Scrim.Modal)"),
        )
        assertTrue(
            "「点面板外关闭」的透明点击层必须保留（它跟遮罩强度无关）",
            src.contains("onClick = onDismiss"),
        )
    }

    @Test
    fun overlayBackdropTakesThePagesOwnStateObjects() {
        val src = strip(
            File("src/main/java/com/guanlan/compare/navigation/OverlayBackBackdrop.kt").readText(),
        )
        assertTrue(
            "begin 必须接收页面自己的状态对象（只传层号会让下层永远读到 0）",
            src.contains("backdropLayer: Int,") && src.contains("progress: MutableFloatState"),
        )
        listOf(
            "src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt" to "begin(1, 0, rootProgress, rootFling)",
            "src/main/java/com/guanlan/compare/feature/home/HomeScreen.kt" to "2, backdropLayer, backProgress, backFling,",
            "src/main/java/com/guanlan/compare/feature/home/FolderScopeSheet.kt" to "begin(3, 1, backProgress, backFling)",
        ).forEach { (path, expected) ->
            assertTrue(
                "$path 必须把本页状态对象交给共享层",
                strip(File(path).readText()).contains(expected),
            )
        }
    }
}
