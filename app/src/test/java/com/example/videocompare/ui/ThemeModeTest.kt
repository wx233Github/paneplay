package com.example.videocompare.ui

import com.example.videocompare.ui.theme.ThemeMode
import com.example.videocompare.ui.theme.resolveDark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModeTest {
    @Test
    fun unknownStoredValueFallsBackToSystem() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStoredValue("unknown"))
    }

    /** 五档必须齐全且顺序稳定：`.name` 是持久化键，改名会让老存档回落 SYSTEM。 */
    @Test
    fun storesFiveModesInStableOrder() {
        assertEquals(
            listOf("SYSTEM", "LIGHT", "CREAM", "DARK", "AMOLED"),
            ThemeMode.entries.map { it.name },
        )
        ThemeMode.entries.forEach {
            assertEquals(it, ThemeMode.fromStoredValue(it.name))
        }
    }

    /**
     * 标签要短。判据是**视觉宽度**而非字符数：半角字符按 0.5 计。
     *
     * 为什么不再卡「2 字」：出现真正的截断由 `ThemeModeChoiceRow` 的自适应处理
     * （放不下就横向滚动），所以这里只要防「有人填一整句话」。上限 4.0 容许
     * 「跟随系统」这类 4 全角写法（它会走滚动分支）与 `AMOLED`（6 半角 = 3.0）。
     */
    @Test
    fun labelsStayShort() {
        fun visualWidth(label: String) = label.sumOf { c ->
            if (c.code < 0x2E80) 0.5 else 1.0 // 半角（含 ASCII / 全角标点简化按宽算）
        }
        ThemeMode.entries.forEach { mode ->
            val w = visualWidth(mode.label)
            assertTrue("${mode.name} 的 label「${mode.label}」视觉宽度 $w 超过 4，会挤掉其他选项", w <= 4.0)
            assertTrue("${mode.name} 的 label 不能为空或含空白", mode.label.isNotBlank() && mode.label.none { it.isWhitespace() })
        }
    }

    /** 明暗归属的单一判定点：奶油色属于浅色分支、纯黑属于深色分支。 */
    @Test
    fun resolvesDarkForEveryMode() {
        assertEquals(false, ThemeMode.CREAM.resolveDark(systemDark = true))
        assertEquals(true, ThemeMode.AMOLED.resolveDark(systemDark = false))
        assertEquals(false, ThemeMode.LIGHT.resolveDark(systemDark = true))
        assertEquals(true, ThemeMode.DARK.resolveDark(systemDark = false))
        assertEquals(true, ThemeMode.SYSTEM.resolveDark(systemDark = true))
        assertEquals(false, ThemeMode.SYSTEM.resolveDark(systemDark = false))
    }
}
