package com.guanlan.compare.feature.player

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 拖动重排的落点判据（`playlistDropIndex`）。
 *
 * 这是纯函数门：真正的拖动要真机手指才走得动，但「拖过一行到底该落在第几位」可以机器判。
 * 判据是**中心距离最近** —— 只比「纵向范围相交」分不出「还在原来那行」与「已经越过去了」。
 */
class PlayerPlaylistOrderTest {

    private val fiveRows = List(5) { 80f }

    @Test
    fun draggingPastTheNextRowLandsOnIt() {
        assertEquals(
            "从第 0 行往下拖一整个行高，落点应该是第 1 行",
            1,
            playlistDropIndex(from = 0, dragY = 80f, itemHeights = fiveRows),
        )
    }

    @Test
    fun draggingUpLandsTowardsTheTop() {
        assertEquals(
            "从第 3 行往上拖两个行高，落点应该是第 1 行",
            1,
            playlistDropIndex(from = 3, dragY = -160f, itemHeights = fiveRows),
        )
    }

    @Test
    fun aSmallWobbleKeepsTheOriginalPosition() {
        assertEquals(
            "还没拖过半行就松手，必须留在原位（否则轻按一下就换位）",
            2,
            playlistDropIndex(from = 2, dragY = 10f, itemHeights = fiveRows),
        )
    }

    @Test
    fun draggingBeyondTheLastRowStopsAtTheLastRow() {
        assertEquals(
            "拖到底也只在最后一行（越界不产生非法下标）",
            4,
            playlistDropIndex(from = 4, dragY = 1000f, itemHeights = fiveRows),
        )
    }

    @Test
    fun unmeasuredRowsFallBackToTheMeasuredAverage() {
        // 还没进视口的行高度是 0；用已量到的平均值兜底，落点才不会跳到列表末尾
        assertEquals(
            2,
            playlistDropIndex(from = 0, dragY = 160f, itemHeights = listOf(80f, 0f, 0f, 80f)),
        )
    }

    @Test
    fun anEmptyListOrAnOutOfRangeIndexIsANoOp() {
        assertEquals("空列表原地不动", 0, playlistDropIndex(from = 0, dragY = 100f, itemHeights = emptyList()))
        assertEquals("下标越界原地不动", 9, playlistDropIndex(from = 9, dragY = 100f, itemHeights = fiveRows))
    }
}
