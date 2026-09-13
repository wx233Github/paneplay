package com.example.videocompare.feature.compare

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 手势覆盖门（源码级）：**每种布局路径都必须提供手势层**。
 *
 * 真机报障「亮度手势没生效」的一个未排除分支：裁剪/整帧走 `CroppedVideoPane`，
 * 而它**只有 ROI 手势**，没有音量/亮度/进度/双击任何手势——切到裁剪模式后手势全失效。
 * 逐路路径（`VideoPane`）有 15 处手势修饰符，裁剪路径只有 1 处（ROI）。
 *
 * 本门锁住「CroppedVideoPane 必须复用 VideoPane 的手势层或显式声明不支持」，
 * 避免以后再加手势时又漏掉这条路径。
 */
class DetachedGestureCoverageTest {
    private val cds = File("src/main/java/com/example/videocompare/feature/compare/ComparisonDisplaySurface.kt").readText()

    @Test
    fun croppedPaneHasGestureLayer() {
        val src = cds.substringAfter("private fun CroppedVideoPane(")
            .substringBefore("\n@Composable")
        val handlers = Regex("""detectDragGestures|detectTapGestures|transformable""")
            .findAll(src).count()
        assertTrue(
            "CroppedVideoPane 只有 $handlers 个手势处理器——裁剪/整帧模式下音量/亮度/进退/双击全部失效。",
            handlers >= 2,
        )
    }
}
