package com.guanlan.compare.feature.compare

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 区间录制判据的门（纯逻辑，直接测生产代码）。
 *
 * 判据从**用户拍板的交互**推导，不从实现反推：
 *  · 面板「录制」键 → 关面板 → 工具栏 A/X/B 打点
 *  · B 确认后 X 变打勾，点打勾＝加入列表并立即循环；X 变叉＝丢弃
 *  · 点 X 后走离场动画，草稿要在动画期间保留（否则进度带会先塌掉再淡出）
 *
 * 本类重点守两条最容易写错的：
 *  1. **EXITING 不可交互**——离场那 260ms 里手指还可能落在刚滑走的键上，
 *     判成可交互会重复提交出一个多余区间。
 *  2. **进度带宽度不出负值**——区间宽度直接喂 `fillMaxWidth(fraction)`，
 *     负值会抛异常（循环跳回 A 点后位置短暂小于 A 就会踩到）。
 */
class LoopRecordingPolicyTest {

    // ── 相位语义 ────────────────────────────────────────────────────────────

    @Test
    fun sessionIsActiveWhileRecordingAndExiting() {
        assertFalse("IDLE 不该有三键区/进度带", LoopRecordingPolicy.isSessionActive(LoopRecordingPhase.IDLE))
        assertTrue(LoopRecordingPolicy.isSessionActive(LoopRecordingPhase.RECORDING))
        assertTrue(
            "EXITING 必须算会话进行中：三键区与进度带都要留着把离场动画播完",
            LoopRecordingPolicy.isSessionActive(LoopRecordingPhase.EXITING),
        )
    }

    @Test
    fun onlyRecordingPhaseIsInteractive() {
        assertTrue(LoopRecordingPolicy.isInteractive(LoopRecordingPhase.RECORDING))
        assertFalse(LoopRecordingPolicy.isInteractive(LoopRecordingPhase.IDLE))
        assertFalse(
            "EXITING 必须不可交互：手指落在刚滑走的键上不能重复提交出一个多余区间",
            LoopRecordingPolicy.isInteractive(LoopRecordingPhase.EXITING),
        )
    }

    /**
     * 两个判据必须**真的不同**。历史上很容易把它们合成一个布尔——那样要么离场动画被截断
     * （可见性跟着交互一起关），要么离场期还能重复点（交互跟着可见性一起留）。
     * 这条断言就是那个「不许合并」的守门。
     */
    @Test
    fun exitingPhaseDistinguishesTheTwoPredicates() {
        assertTrue(LoopRecordingPolicy.isSessionActive(LoopRecordingPhase.EXITING))
        assertFalse(LoopRecordingPolicy.isInteractive(LoopRecordingPhase.EXITING))
    }

    // ── B 键可用性 ──────────────────────────────────────────────────────────

    @Test
    fun endCanOnlyBeMarkedAfterStart() {
        assertFalse("起点未打时 B 必须禁用", LoopRecordingPolicy.canMarkEnd(-1L))
        assertTrue("起点已打后 B 可用", LoopRecordingPolicy.canMarkEnd(0L))
        assertTrue(LoopRecordingPolicy.canMarkEnd(12_000L))
    }

    // ── X 的两种形态（打勾 / 叉） ────────────────────────────────────────────

    @Test
    fun commitRequiresBothEndpointsWithEndAfterStart() {
        assertTrue(LoopRecordingPolicy.canCommit(1_000L, 5_000L))
        assertFalse("只有 A：X 必须是叉（取消）", LoopRecordingPolicy.canCommit(1_000L, -1L))
        assertFalse("只有 B：不成立", LoopRecordingPolicy.canCommit(-1L, 5_000L))
        assertFalse("B == A 是无长度区间", LoopRecordingPolicy.canCommit(3_000L, 3_000L))
        assertFalse("B < A 逆序区间", LoopRecordingPolicy.canCommit(5_000L, 3_000L))
        assertFalse("两端都没打", LoopRecordingPolicy.canCommit(-1L, -1L))
    }

    /** A 打在第 0 毫秒是合法的（视频开头），不能被 `>= 0` 之外的判据误杀。 */
    @Test
    fun startAtZeroIsValid() {
        assertTrue(LoopRecordingPolicy.canMarkEnd(0L))
        assertTrue(LoopRecordingPolicy.canCommit(0L, 1L))
    }

    // ── 打点钳制 ────────────────────────────────────────────────────────────

    @Test
    fun markAtClampsIntoDuration() {
        assertEquals(5_000L, LoopRecordingPolicy.markAt(5_000L, 10_000L))
        assertEquals("超过时长钳到时长", 10_000L, LoopRecordingPolicy.markAt(99_000L, 10_000L))
        assertEquals("负位置钳到 0", 0L, LoopRecordingPolicy.markAt(-500L, 10_000L))
        assertEquals(0L, LoopRecordingPolicy.markAt(0L, 10_000L))
    }

    /**
     * 时长未知（还在 prepare）时返回 -1 而不是 0：返回 0 会让 A 看起来「打上了」，
     * B 跟着变可点，但那个 0 没有时间轴可依——用户按到 B 才发现什么都没发生。
     * 返回 -1 则 A 保持未设、B 维持禁用，「打不了点」在界面上直接可见。
     */
    @Test
    fun markAtIsInvalidWhenDurationUnknown() {
        assertEquals(-1L, LoopRecordingPolicy.markAt(5_000L, 0L))
        assertEquals(-1L, LoopRecordingPolicy.markAt(5_000L, -1L))
    }

    // ── 进度带几何 ──────────────────────────────────────────────────────────

    @Test
    fun draftBandIsNullWithoutStartOrDuration() {
        assertNull("无起点不画", LoopRecordingPolicy.draftBand(-1L, 5_000L, 10_000L))
        assertNull("时长未知不画", LoopRecordingPolicy.draftBand(1_000L, 5_000L, 0L))
    }

    @Test
    fun draftBandGrowsWithCurrentPosition() {
        val band = LoopRecordingPolicy.draftBand(2_000L, 7_000L, 10_000L)
        assertNotNull(band)
        assertEquals(0.2f, band!!.start, 1e-4f)
        assertEquals(0.7f, band.endInclusive, 1e-4f)
        assertEquals("宽度 = 当前 - 起点", 0.5f, band.endInclusive - band.start, 1e-4f)
    }

    /**
     * 当前位置早于 A 时退化为零宽，**绝不返回负宽**。
     *
     * 循环跳回 A 点后的那一拍、或用户往回拖进度条时 `current < start` 是真实会发生的；
     * 负宽直接喂给 `fillMaxWidth(fraction)` 会抛异常。
     */
    @Test
    fun draftBandNeverGoesNegative() {
        val band = LoopRecordingPolicy.draftBand(8_000L, 3_000L, 10_000L)
        assertNotNull(band)
        assertEquals(0.8f, band!!.start, 1e-4f)
        assertEquals(0.8f, band.endInclusive, 1e-4f)
        assertEquals("零宽而不是负宽", 0f, band.endInclusive - band.start, 1e-4f)
        assertTrue(band.endInclusive >= band.start)
    }

    @Test
    fun draftBandClampsBothEndsIntoUnitRange() {
        val band = LoopRecordingPolicy.draftBand(5_000L, 99_000L, 10_000L)
        assertNotNull(band)
        assertEquals(0.5f, band!!.start, 1e-4f)
        assertEquals("超过时长钳到 1f", 1f, band.endInclusive, 1e-4f)
        assertTrue(band.start in 0f..1f && band.endInclusive in 0f..1f)
    }

    /** 整段已录满：A=0、当前=时长 → 整条带宽 1f。 */
    @Test
    fun draftBandCoversFullWidthWhenWholeClipRecorded() {
        val band = LoopRecordingPolicy.draftBand(0L, 10_000L, 10_000L)
        assertNotNull(band)
        assertEquals(0f, band!!.start, 1e-4f)
        assertEquals(1f, band.endInclusive, 1e-4f)
    }

    // ── 离场时长 ────────────────────────────────────────────────────────────

    /**
     * 离场时长必须有可感知的量级：它同时是「草稿清空时机」与全部离场动画的时长。
     * 被改成 0（或很小的值）会让「点击确认后动画离场」这条需求静默失效。
     */
    @Test
    fun exitDurationIsPerceptible() {
        assertTrue("离场时长必须为正", LoopRecordingPolicy.EXIT_MS > 0L)
        assertTrue(
            "离场时长至少 200ms，否则动画肉眼不可见（需求：点击确认后要走动画离场）",
            LoopRecordingPolicy.EXIT_MS >= 200L,
        )
    }
}
