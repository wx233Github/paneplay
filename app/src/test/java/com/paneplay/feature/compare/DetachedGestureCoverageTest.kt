package com.paneplay.feature.compare

import com.paneplay.hasSnippet
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 手势覆盖门（源码级）：**裁剪/整帧路径必须复用逐路那份单指拖动手势**。
 *
 * 历史：这条路径曾**没有任何手势层**（音量/亮度/进退/双击/缩放/长按全缺），本门当时以
 * `@Ignore` 记着「已知未修」。用户 2026-10-04 拍板「五布局全功能」后，拖动块已抽成共用实现
 * `paneDragGestures` 并接到裁剪路径的每一格上，故本门转为**活门**。
 *
 * 分工：**行为**由端到端门 `CroppedPaneGestureTest` 判（真实裁剪格竖滑/横滑 ⇒ 回调真的被调到，
 * 且带「开关关掉就不响」的对照组）；本门只钉住「接线点没有掉、没有各写一份」。
 * 尚未接进裁剪档的：双指缩放、双击分区进退、长按变速、手势提示浮层（见 `AGENTS.md` §9）。
 */
class DetachedGestureCoverageTest {
    private val cds = File("src/main/java/com/paneplay/feature/compare/ComparisonDisplaySurface.kt").readText()

    @Test
    fun croppedPaneReusesSharedDragGestures() {
        val surface = cds.substringAfter("private fun CroppedComparisonSurface(")
        assertTrue(
            "裁剪/整帧的每格必须挂上共用的拖动块 paneDragGestures（否则音量/亮度/进退在这一档失效）",
            surface.hasSnippet("paneDragGestures("),
        )
        assertTrue(
            "裁剪/整帧不得自己再写一份 drag 检测器（同一手势只允许一份实现，否则改一处漏一处）",
            !surface.hasSnippet("detectDragGestures("),
        )
        assertTrue(
            "拖动块必须拿到真实的 gestures（传一份空设置等于开关全部失效）",
            surface.hasSnippet("gestures = gestures,"),
        )
    }
}
