package com.guanlan.compare.feature.player

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 播放列表卡片高度的门（用户 2026-11-07 定 D 方案：「按行数自适应」）。
 *
 * 三挡尺寸代入的就是稿页里量过的三个场景，数值直接取自 `PlayerPanelCard` 的算账：
 * 标题栏 66dp（16 + 10 + 40 的返回键触点）、行高 56dp（64dp 缩略图按 16:10 是 40dp，
 * 两行文字 20 + 16 更矮，取缩略图那一项再加 8 + 8 的内边距）、行距 2dp、列表上下内边距 6dp。
 */
class PlayerPanelHeightTest {

    private val header = 66f
    private val row = 56f

    /** 目标高 = 标题栏 + 6 行 + 列表内边距 = 66 + 6×58 + 6。 */
    private val target = header + 6 * (row + 2f) + 6f

    @Test
    fun portraitTakesSixRowsInsteadOfTheOldFortyFivePercent() {
        // 390×844：可用高 = 844 − 安全区(24 + 48) − 外边距(12 + 12) = 748
        val height = playerPanelCardHeightDp(
            availableHeightDp = 748f,
            headerHeightDp = header,
            rowHeightDp = row,
            landscape = false,
        )
        assertEquals("竖屏必须长到 6 行（420dp），而不是原来那 337dp 的 45%", 420f, height, 0.5f)
    }

    @Test
    fun portraitStopsAtTheSeventyPercentCap() {
        // 大屏竖屏（可用 1600dp）：6 行才 420，但下限 45% 是 720 → 以下限为准，且不越过 70%
        val height = playerPanelCardHeightDp(
            availableHeightDp = 1600f,
            headerHeightDp = header,
            rowHeightDp = row,
            landscape = false,
        )
        // 目标 420 < 下限 45%×1600 = 720 → 取下限；上限 70%×1600 = 1120 没被碰到
        assertEquals("45% 是下限：比它还矮就没有「一屏几行」可言", 720f, height, 0.5f)
        assertEquals("下限本身也不得越过 70% 的顶（可用高很小时两者会打架）", 1600f * 0.45f, height, 0.5f)
    }

    @Test
    fun phoneLandscapeKeepsTheFullHeightItAlreadyHad() {
        // 844×390：可用高 = 390 − 安全区(0 + 24) − 外边距(12 + 12) ≈ 342 —— 比 6 行还矮
        val height = playerPanelCardHeightDp(
            availableHeightDp = 342f,
            headerHeightDp = header,
            rowHeightDp = row,
            landscape = true,
        )
        assertEquals("手机横屏本来就只有 4.7 行可用，取满高即与改造前一致", 342f, height, 0.5f)
    }

    @Test
    fun tabletLandscapeBecomesASixRowCardInsteadOfAFullColumn() {
        // 1280×800：可用高 ≈ 728 —— 比 6 行高，横屏不压 70% 顶，于是收成一张 420dp 的卡
        val height = playerPanelCardHeightDp(
            availableHeightDp = 728f,
            headerHeightDp = header,
            rowHeightDp = row,
            landscape = true,
        )
        assertEquals("平板横屏：6 行即止，不再通栏到底", 420f, height, 0.5f)
        assertEquals("与竖屏同一个目标高（同一行高、同一行数）", target, height, 0.5f)
    }

    @Test
    fun tinyAvailableHeightNeverProducesNegativeHeight() {
        assertEquals(
            "可用高为 0（折叠/测量未到）时不许返回负数，否则 Modifier.height 直接崩",
            0f,
            playerPanelCardHeightDp(0f, header, row, landscape = false),
            0.0001f,
        )
    }
}
