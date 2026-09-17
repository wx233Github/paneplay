package com.example.videocompare.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 帧窗口聚合门。
 *
 * 挡的是一类**同源缺陷**：慢帧阈值读「上一窗」刷新率、行尾打印的 Hz 读「本窗」主导刷新率。
 * 真机日志实锤过标签写 `60Hz`、`p99=22ms` 却 `slow=107/189`——按本窗 60Hz 阈值（31ms）
 * 最多 2 帧能算慢，只有按上一窗的 120Hz 阈值（15ms）才解释得通。进/退播放页恰好是
 * 切 60↔120Hz 的两拍，所以那两个窗口的 `slow=` 一直是废数。
 */
class FrameJankWindowTest {

    @Test
    fun thresholdAndReportedRefreshRateComeFromTheSameWindow() {
        // 一整窗都是 120Hz 的帧：阈值必须是 120Hz 的 15ms，而不是上一窗 60Hz 的 31ms
        val w = FrameJankWindow()
        repeat(100) { w.add(durMs = 8, surface = "workspace", refreshHz = 120) }
        val s = w.summarize()

        assertEquals(120, s.effectiveRefreshHz)
        // 8ms 的帧在两种阈值下都不算慢；关键是阈值本身报对了
        assertEquals(15, s.slowThresholdMs)
        assertEquals(0, s.slowCount)
    }

    @Test
    fun switchingFrom120To60DoesNotCountEveryFrameAsSlow() {
        // 旧实现：本窗主导 60Hz 用于打印，但阈值还是上一窗的 120Hz(15ms)
        // → 60Hz 下每帧本来就 16ms，全被判成慢帧（真机现象 slow=151/151）
        val w = FrameJankWindow()
        repeat(150) { w.add(durMs = 16, surface = "workspace", refreshHz = 60) }
        val s = w.summarize()

        assertEquals(60, s.effectiveRefreshHz)
        assertEquals(31, s.slowThresholdMs)
        assertEquals("60Hz 下 16ms 是标准帧，不是慢帧", 0, s.slowCount)
    }

    @Test
    fun slowCountMatchesTheReportedThresholdAndSplitsBySurface() {
        val w = FrameJankWindow()
        // workspace：10 帧正常 + 3 帧明显超阈值
        repeat(10) { w.add(durMs = 8, surface = "workspace", refreshHz = 120) }
        repeat(3) { w.add(durMs = 40, surface = "workspace", refreshHz = 120) }
        // settings：2 帧超阈值
        repeat(2) { w.add(durMs = 33, surface = "settings", refreshHz = 120) }
        val s = w.summarize()

        assertEquals(5, s.slowCount)
        assertEquals("逐界面分解必须与总数自洽", 5, s.surfaces.sumOf { it.slowCount })
        val workspace = s.surfaces.first { it.tag == "workspace" }
        assertEquals(3, workspace.slowCount)
        assertEquals(40, workspace.maxMs)
        assertEquals(2, s.surfaces.first { it.tag == "settings" }.slowCount)
    }

    @Test
    fun noRefreshSamplesFallsBackTo60AndStillReports() {
        // 刷新率采样偶发拿不到（Binder 失败）：阈值走回退值，行尾 Hz 报回退值，
        // 不能出现「阈值用回退、Hz 报 0」这种对不上的组合
        val w = FrameJankWindow()
        repeat(20) { w.add(durMs = 8, surface = "workspace", refreshHz = 0) }
        val s = w.summarize()

        assertEquals(60, s.effectiveRefreshHz)
        assertEquals(31, s.slowThresholdMs)
        assertEquals(0, s.slowCount)
    }

    @Test
    fun mixedRateWindowJudgesEachFrameByItsOwnRefreshRate() {
        // 真机窗口实例：`disp=120Hz75%+60Hz24%` 时旧实现报 slow=37/243，
        // 而那 24% 的 60Hz 帧标准帧长就是 16ms > 15ms 阈值，一帧不落全被记成慢帧。
        val w = FrameJankWindow()
        repeat(180) { w.add(durMs = 8, surface = "workspace", refreshHz = 120) }
        repeat(60) { w.add(durMs = 16, surface = "workspace", refreshHz = 60) }
        val s = w.summarize()

        assertEquals("60Hz 的 16ms 是标准帧，不得计慢", 0, s.slowCount)
        assertEquals(240, s.frameCount)
    }

    @Test
    fun mixedRateWindowStillCatchesTheRealStallOnTheSlowerRate() {
        // 反向：不能因为「多口径」就把 60Hz 下的真长帧一起放过（阈值分支写错成恒 31 或恒 15 都会红）
        val w = FrameJankWindow()
        repeat(100) { w.add(durMs = 8, surface = "workspace", refreshHz = 120) }
        repeat(100) { w.add(durMs = 16, surface = "workspace", refreshHz = 60) }
        // 120Hz 口径下 40ms 是慢帧（>15）；60Hz 口径下 40ms 也是慢帧（>31）
        repeat(2) { w.add(durMs = 40, surface = "workspace", refreshHz = 120) }
        repeat(3) { w.add(durMs = 40, surface = "workspace", refreshHz = 60) }
        val s = w.summarize()

        assertEquals(5, s.slowCount)
        assertEquals("逐界面分解必须与总数自洽", 5, s.surfaces.sumOf { it.slowCount })
        assertEquals(
            "多口径窗口要能点名每口径各自的慢帧数",
            mapOf(120 to 2, 60 to 3),
            s.slowByRate,
        )
    }

    @Test
    fun singleRateWindowHasExactlyOneRateEntry() {
        // 单口径窗口只有一种阈值，读数不应退化成多行噪音
        val w = FrameJankWindow()
        repeat(50) { w.add(durMs = 8, surface = "workspace", refreshHz = 120) }
        repeat(4) { w.add(durMs = 40, surface = "workspace", refreshHz = 120) }
        assertEquals(4, w.summarize().slowCount)
        assertEquals(mapOf(120 to 4), w.summarize().slowByRate)
    }

    @Test
    fun emptyWindowSummarizesWithoutCrashing() {
        val s = FrameJankWindow().summarize()
        assertEquals(0, s.frameCount)
        assertEquals(0, s.slowCount)
        assertEquals(0, s.maxMs)
        assertTrue(s.surfaces.isEmpty())
    }

    @Test
    fun resetClearsEverything() {
        val w = FrameJankWindow()
        repeat(50) { w.add(durMs = 40, surface = "workspace", refreshHz = 120) }
        w.reset()
        val s = w.summarize()
        assertEquals(0, s.frameCount)
        assertEquals(0, s.slowCount)
        assertTrue(s.surfaces.isEmpty())
    }
}
