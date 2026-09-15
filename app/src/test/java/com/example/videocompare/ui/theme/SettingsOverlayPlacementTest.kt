package com.example.videocompare.ui.theme

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 覆盖层**位置**门（源码级）：设置页的 `AnimatedVisibility` 必须写在页面级条件之外。
 *
 * 真机报障「设置页无法从项目页进入、从播放页可以」的根因：覆盖层被写进了
 * `if (selectedUris.size >= 2 && appDestination != PROJECTS) { CompareScreen(...) }` 块**内部**，
 * 项目库页该条件为假 → 覆盖层压根不在页面树里 → 点设置键把开关置 true 也没人渲染。
 * 编译期完全发现不了（作用域合法、参数齐全），出图门也发现不了（出图直接调 `SettingsScreen`），
 * 只有「在真实宿主里点一下」或本门这种结构断言能拦——故两道都留：
 * `HomeSettingsEntryTest`（真点击）守项目库宿主，本门守覆盖层没被再塞回任何条件块。
 */
class SettingsOverlayPlacementTest {
    private val lines get() = File("src/main/java/com/example/videocompare/MainActivity.kt")
        .readText().lines()

    @Test
    fun overlayIsNotInsideGuardedBlock() {
        val overlayLine = lines.indexOfFirst { it.contains("设置整屏页（顶层覆盖层）") }
        assertTrue("MainActivity 里找不到设置覆盖层", overlayLine > 0)

        // 从文件头到覆盖层，逐行做花括号配平：只要它前面有「未闭合的 if/块」，就说明被塞进了某个条件里。
        // 计数前先剥掉行注释与字符串字面量（两者都可能带括号）。
        var depth = 0
        val stringLiteral = Regex("\"(?:[^\"\\\\]|\\\\.)*\"")
        for (i in 0 until overlayLine) {
            val l = stringLiteral.replace(lines[i].substringBefore("//"), "\"\"")
            depth += l.count { it == '{' } - l.count { it == '}' }
        }
        // 常驻外壳恰好 4 层：class MainActivity / fun onCreate / setContent / VideoCompareTheme。
        // 覆盖层直挂第 4 层的内容根 → 与所有页面级 `if` 平级；被任何条件包住都会 ≥5。
        assertTrue(
            "设置覆盖层必须直挂根层（期望前缀未闭合块数 4，实际 $depth）——" +
                "被条件包住时项目库页打不开设置（真机报障过一次）",
            depth == 4,
        )
    }
}
