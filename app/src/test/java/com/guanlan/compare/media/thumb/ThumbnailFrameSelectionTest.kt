package com.guanlan.compare.media.thumb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「片头黑场」选帧逻辑的离线门：亮度计算与候选帧挑选。
 *
 * 为什么必须有：判错**不会抛异常**，只表现为「黑缩略图依旧黑」（阈值给太低/选帧取错下标）
 * 或「暗调画面被反复重取、抓帧变慢」（阈值给太高）。本机没有 adb，真机验证一次要用户手动
 * 装包回传日志，靠肉眼发现成本极高。
 */
class ThumbnailFrameSelectionTest {

    /** 纯黑 → 0；纯白 → 255。两端定标必须准，否则阈值 16 的语义就漂了。 */
    @Test
    fun averageLuminanceCalibratesAtBothEnds() {
        val black = IntArray(100) { 0xFF000000.toInt() }
        val white = IntArray(100) { 0xFFFFFFFF.toInt() }
        assertEquals(0, ThumbnailFrameSelection.averageLuminance(black))
        assertEquals(255, ThumbnailFrameSelection.averageLuminance(white))
    }

    /** BT.601 权重：纯绿最亮、纯蓝最暗（用整通道色验证权重没写反）。 */
    @Test
    fun averageLuminanceFollowsBt601Weights() {
        val green = ThumbnailFrameSelection.averageLuminance(IntArray(10) { 0xFF00FF00.toInt() })
        val red = ThumbnailFrameSelection.averageLuminance(IntArray(10) { 0xFFFF0000.toInt() })
        val blue = ThumbnailFrameSelection.averageLuminance(IntArray(10) { 0xFF0000FF.toInt() })
        assertEquals(149, green) // 587/1000
        assertEquals(76, red) //  299/1000
        assertEquals(29, blue) // 114/1000
        assertTrue("绿 > 红 > 蓝", green > red && red > blue)
    }

    /** 空数组不得抛异常（已回收的 Bitmap 会走到这条路），按 0 计。 */
    @Test
    fun emptyPixelsYieldZero() {
        assertEquals(0, ThumbnailFrameSelection.averageLuminance(IntArray(0)))
    }

    /**
     * 首帧够亮时必须选首帧 —— 这是**短路语义**的判据：正常视频不该因为这套筛选而变慢。
     */
    @Test
    fun brightFirstFrameWins() {
        val index = ThumbnailFrameSelection.selectFrameIndex(listOf(120, 200, 210, 205))
        assertEquals("首帧已达标就该用它", 0, index)
    }

    /**
     * 首帧黑、后面有亮帧 → 必须跳过黑的。
     *
     * 这正是「视频开头是黑的」那个 bug 的判据：旧实现固定取第 0 帧，永远拿到黑的。
     */
    @Test
    fun darkFirstFrameIsSkipped() {
        val index = ThumbnailFrameSelection.selectFrameIndex(listOf(3, 5, 140))
        assertEquals("必须跳到第一个够亮的帧", 2, index)
    }

    /**
     * 全都不达标时**取最亮的**，不得返回 -1。
     *
     * 为什么锁这条：返回 -1 会让本来能出图（虽然偏暗）的视频**彻底没有缩略图**，
     * 比给一张偏暗的图更糟。
     */
    @Test
    fun allDarkPicksBrightestInsteadOfGivingUp() {
        val index = ThumbnailFrameSelection.selectFrameIndex(listOf(2, 11, 7))
        assertEquals("全暗时取最亮的那张", 1, index)
    }

    /** 阈值边界：恰好等于阈值算达标（避免「差 1」导致多抓一帧）。 */
    @Test
    fun thresholdIsInclusive() {
        val threshold = ThumbnailFrameSelection.BLACK_LUMINANCE_THRESHOLD
        assertEquals(0, ThumbnailFrameSelection.selectFrameIndex(listOf(threshold, 255)))
        assertEquals(1, ThumbnailFrameSelection.selectFrameIndex(listOf(threshold - 1, 255)))
    }

    /** 候选取值必须单调递增且不含 0（首帧本就是第一个候选，重复会白抓一次）。 */
    @Test
    fun candidatesAreAscendingAndExcludeZero() {
        val c = ThumbnailFrameSelection.candidateTimestampsMs()
        assertTrue("候选不得为空，否则黑首帧无从挽救", c.isNotEmpty())
        assertTrue("不含 0：首帧已是第一个候选", 0L !in c)
        assertEquals("必须递增", c.sorted(), c)
        assertTrue("候选不得重复", c.distinct().size == c.size)
    }

    /**
     * 候选点**必须覆盖到 8 秒以上**。
     *
     * 2026-09-23 真机读数（`guanlan-thumb-diag_0923-2344_1.txt`）：杜比视界演示片
     * `Dolby OnOff (Dolby Vision).mp4` 在 0/1/2/3 秒四个候选点上**全部** `lum=0`，
     * 用户确认这类片子的片头黑场约 **3~5 秒** —— 旧候选（止于 3 秒）整段落在黑场里，筛选等于没做。
     *
     * 判据取 8 秒：必须**严格越过**实测的 5 秒黑场，留出余量；只判「比 3 大」会放过
     * 「扩到 4 秒」这种仍然救不了实测样本的写法。
     */
    @Test
    fun candidatesCoverLongBlackIntro() {
        val max = ThumbnailFrameSelection.candidateTimestampsMs().max()
        assertTrue(
            "候选最远时间点必须 ≥ 8000ms（实测 DV 片头黑场 3~5 秒，旧值止于 3 秒整段落在黑场里），实际 ${max}ms",
            max >= 8_000L,
        )
    }

    /**
     * GPU 路径采样终止判据：采够次数**或**用完预算，任一满足即停。
     *
     * 用「或」是为让两种极端都能及时收手：高帧率下次数先到、慢解码下预算先到。
     * 若写成「与」，慢解码时会一直等到次数凑满 —— 而每帧可能间隔很久，直接拖过客户端超时。
     */
    @Test
    fun samplingStopsOnSamplesOrBudget() {
        val sel = ThumbnailFrameSelection
        assertTrue("刚开始且预算充裕 → 继续", sel.shouldContinueSampling(1, 0, 10, 6_000))
        assertFalse("采够次数 → 停（即便预算还有剩）", sel.shouldContinueSampling(10, 100, 10, 6_000))
        assertFalse("用完预算 → 停（即便次数还没到）", sel.shouldContinueSampling(2, 6_000, 10, 6_000))
        assertTrue("边界内仍继续", sel.shouldContinueSampling(9, 5_999, 10, 6_000))
    }

    /** 全空输入返回 -1（无帧可选），调用方据此回落占位图。 */
    @Test
    fun emptyLuminancesYieldMinusOne() {
        assertEquals(-1, ThumbnailFrameSelection.selectFrameIndex(emptyList()))
    }
}
