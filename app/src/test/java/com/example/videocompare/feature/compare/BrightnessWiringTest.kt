package com.example.videocompare.feature.compare

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 亮度接线门（源码级）。
 *
 * 为什么需要它：亮度手势读的是 `PerVideoControls.brightness` / `.onBrightnessChange`，
 * 而这两项是 data class 的**默认值**（1f / 空实现）——MainActivity 构造 controls 时漏传过
 * 一整个版本，亮度手势就成了没接线的空转，而编译器不会报错、既有测试也不覆盖。
 *
 * 门做两件事：① controls 构造块必须传这两项；② 亮度只允许一个写入出口
 * （`applyBrightness`），否则工具栏弹层与手势会各写各的、状态漂移。
 */
class BrightnessWiringTest {
    private val main = File("src/main/java/com/example/videocompare/MainActivity.kt").readText()

    @Test
    fun perVideoControlsPassesBrightness() {
        val block = block("controls = PerVideoControls(", main)
        assertTrue(
            "PerVideoControls 必须传 brightness（否则手势读到的是默认值 1f）",
            Regex("""^\s*brightness\s*=""", RegexOption.MULTILINE).containsMatchIn(block),
        )
        assertTrue(
            "PerVideoControls 必须传 onBrightnessChange（否则亮度手势是空实现）",
            Regex("""^\s*onBrightnessChange\s*=""", RegexOption.MULTILINE).containsMatchIn(block),
        )
    }

    @Test
    fun brightnessHasSingleWriteExit() {
        val writes = Regex("""window\.attributes\s*=\s*window\.attributes\.apply""")
            .findAll(main).count()
        assertEquals("亮度写入必须只有一处出口（applyBrightness），实际 $writes 处", 1, writes)
    }

    /** 取出以 [head] 开头的那段括号配平文本。 */
    private fun block(head: String, src: String): String {
        val start = src.indexOf(head)
        assertTrue("找不到 $head", start >= 0)
        var depth = 0
        for (i in start until src.length) {
            when (src[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) return src.substring(start, i + 1)
                }
            }
        }
        error("括号未配平: $head")
    }
}
