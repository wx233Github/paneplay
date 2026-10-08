package com.guanlan.compare.ui.format

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 视频库列表读数格式化的门（纯函数，不需要设备与 Robolectric）。
 *
 * 判据从**截图形态**推导：时长角标 `26:02`、副标题 `1018.1MB · 2024/3/16`。
 * 每条断言都能区分两态（反向验证见各 message）。
 */
class DisplayFormatTest {

    @Test
    fun durationUsesMinutesBelowOneHour() {
        assertEquals("26 分 2 秒必须显示成 26:02（截图形态）", "26:02", DisplayFormat.duration(1_562_000L))
        assertEquals("不足一分钟要补零（9 秒是 0:09，不是 0:9）", "0:09", DisplayFormat.duration(9_000L))
        assertEquals("恰好一小时走 h:mm:ss 分支", "1:00:00", DisplayFormat.duration(3_600_000L))
        assertEquals("跨小时的分钟段必须补零（1:05:03）", "1:05:03", DisplayFormat.duration(3_903_000L))
        assertEquals("毫秒向下取整（59.9 秒仍是 0:59，不进位成 1:00）", "0:59", DisplayFormat.duration(59_900L))
    }

    @Test
    fun durationIsNullWhenUnknown() {
        assertNull("时长 0 = 系统没索引到，必须不画角标（画 0:00 是假读数）", DisplayFormat.duration(0L))
        assertNull("负值同样当读不出", DisplayFormat.duration(-1L))
    }

    @Test
    fun sizeUsesBinaryUnits() {
        // 1_067_554_458 B = 1018.1 MB（进制 1048576）。用精确值而不是近似值：
        // 差 1 字节就会落到 1018.0，门会变成「测的是四舍五入的边界」而不是「进制对不对」。
        assertEquals("1018.1MB 形态（一位小数）", "1018.1MB", DisplayFormat.size(1_067_554_458L))
        assertEquals("满 1024MB 进 GB", "2.0GB", DisplayFormat.size(2_147_483_648L))
        assertEquals("KB 档不带小数", "512KB", DisplayFormat.size(524_288L))
        assertEquals("不足 1KB 直接给字节", "512B", DisplayFormat.size(512L))
        assertNull("体积 0 = 读不出，不画", DisplayFormat.size(0L))
    }

    @Test
    fun subtitleJoinsSizeAndDate() {
        assertEquals(
            "副标题 = 体积 · 日期（截图形态）",
            "1018.1MB · 2024/3/16",
            DisplayFormat.subtitle(1_067_554_458L, dateMs(2024, 3, 16)),
        )
        assertEquals("只有日期时不留前导分隔符", "2024/3/16", DisplayFormat.subtitle(0L, dateMs(2024, 3, 16)))
        assertEquals("只有体积时不留尾随分隔符", "12.0MB", DisplayFormat.subtitle(12_582_912L, 0L))
        assertNull("两者都读不出时返回 null（整行只剩名称，不留空行）", DisplayFormat.subtitle(0L, 0L))
    }

    @Test
    fun dateIsNullWhenUnknown() {
        assertNull("日期 0 = 读不出，不画（不显示 1970/1/1）", DisplayFormat.date(0L))
    }

    /** 用系统时区的当日 12:00 构造毫秒值，避免跨时区把日期算到前后一天。 */
    private fun dateMs(year: Int, month: Int, day: Int): Long {
        val calendar = java.util.Calendar.getInstance()
        calendar.clear()
        calendar.set(year, month - 1, day, 12, 0, 0)
        return calendar.timeInMillis
    }
}
