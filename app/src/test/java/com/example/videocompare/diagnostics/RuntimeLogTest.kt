package com.example.videocompare.diagnostics

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 运行日志的计数语义门。
 *
 * 这些数字直接决定诊断页 UI（容量条）与导出头的可信度，所以必须机器判：
 * 丢行数不报 → 导出的是「看起来完整、实际漏行」的日志，比没有日志更误导。
 */
class RuntimeLogTest {

    @Before
    fun setUp() {
        RuntimeLog.clear()
        RuntimeLog.enabled = true
    }

    @After
    fun tearDown() {
        RuntimeLog.clear()
    }

    /** 缓冲满了之后，淘汰的旧行必须计入丢行数——否则「只有 2000 行」看不出前面被冲掉了。 */
    @Test
    fun evictedLinesAreCountedAsDropped() {
        val overflow = 5
        repeat(RuntimeLog.CAP + overflow) { RuntimeLog.log("line-$it") }

        assertEquals("缓冲必须停在 CAP", RuntimeLog.CAP, RuntimeLog.bufferedCount())
        assertEquals("记录总数应含被淘汰的行", (RuntimeLog.CAP + overflow).toLong(), RuntimeLog.recordedCount())
        assertEquals("淘汰的行必须计入丢行数", overflow.toLong(), RuntimeLog.droppedCount())
    }

    /**
     * 导出按钮的判据：**关掉开关不等于内容没了**。
     *
     * 这是本项目实打实的坑：`RuntimeLog` 关开关不删文件（只有导出后的 `clear()` 才删），
     * 于是「数据在、按钮却灰着」——手滑关一下开关就再也导不出来。
     */
    @Test
    fun contentSurvivesDisabling() {
        RuntimeLog.log("keep-me")
        assertTrue("刚记过就该可导出", RuntimeLog.hasContent())

        RuntimeLog.enabled = false
        assertTrue("关开关不得让已有内容不可导出", RuntimeLog.hasContent())
        assertTrue("关开关后内容必须还在缓冲里", RuntimeLog.bufferedCount() > 0)
    }

    /** 关开关后不再记录新行（开关语义），但也不清空已有内容。 */
    @Test
    fun disabledStopsRecordingWithoutClearing() {
        RuntimeLog.log("before")
        RuntimeLog.enabled = false
        RuntimeLog.log("after")
        assertFalse("关掉后不得再记录", RuntimeLog.dump().contains("after"))
        assertTrue("关掉前的行必须保留", RuntimeLog.dump().contains("before"))
    }

    /** `clear()` 是「停止并清空」：三个计数全部归零，开关也关。 */
    @Test
    fun clearResetsEveryCounter() {
        repeat(RuntimeLog.CAP + 3) { RuntimeLog.log("x") }
        RuntimeLog.clear()

        assertEquals(0, RuntimeLog.bufferedCount())
        assertEquals(0L, RuntimeLog.recordedCount())
        assertEquals(0L, RuntimeLog.droppedCount())
        assertFalse("clear 后应无可导出内容", RuntimeLog.hasContent())
        assertFalse("clear 后开关应关闭", RuntimeLog.enabled)
    }

    /** 未记录过任何行时不可导出（按钮要是灰的）。 */
    @Test
    fun emptyLogHasNoContent() {
        assertFalse(RuntimeLog.hasContent())
        assertEquals(0, RuntimeLog.bufferedCount())
    }
}
