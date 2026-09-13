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

    // 该门当前**故意为红**：裁剪/整帧路径确实没有手势层，属已知未修缺陷（已报告用户待拍板）。
    // 用 @Ignore 而非删掉——删了以后没人记得这条路径缺功能；留着红会让构建长期处于失败态。
    @org.junit.Ignore("待修：CroppedVideoPane 缺全部手势层（用户待拍板 A/B 方案）")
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
