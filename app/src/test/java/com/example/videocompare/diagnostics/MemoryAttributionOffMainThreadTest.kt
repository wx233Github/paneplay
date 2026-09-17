package com.example.videocompare.diagnostics

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 内存归因读数不得在主线程算（源码级门）。
 *
 * 真机日志实锤：`memoryAttributionLine()` 出现在主线程采样热点里
 * （`memoryAttributionLine ⟸ MainActivity$access$memoryAttributionLine ⟸
 * MainActivity$startPositionUpdates$1.invokeSuspend`，占 8~9%）——
 * 它读 `Debug.getMemoryInfo`（/proc/self/smaps），是纯诊断字符串、没有任何东西等它。
 *
 * 旁证（不足以下因果定论，仅作背景）：`mem` 行前的那段主线程空洞是 42~44ms，
 * 落在 124ms 重帧内但只占其中一部分；`mem` 行本身横跨不到 124ms。
 * 直接证据是上面的采样栈，不是伴随关系。
 *
 * ⚠ 这是**位置**判据而不是「有没有调」判据：函数还在、调用点也还在，只是必须落在 IO 线程里。
 * 写成「判字符串出现次数」会重犯数量类判据的错（删掉调用点也能变绿）。
 */
class MemoryAttributionOffMainThreadTest {

    private val src by lazy {
        File("src/main/java/com/example/videocompare/MainActivity.kt").readText()
    }

    /**
     * 剥掉**整行注释**（行首为行注释符或块注释起始符）后的源码。
     *
     * ⚠ 不要写「消解块注释」那种逐字符配对的版本：源码里有字符串字面量里的块注释起始符，
     * 配对会把后面整个文件当成注释吃掉，门就永远看着空文件。本项目已有同类实测教训
     * ——注释里的字面量把源码门骗绿 5 次。只剥整行、不碰行内 `//`（那会误削带 `https://` 的字符串）。
     */
    private fun code(src: String): String = src
        .lines()
        .joinToString("\n") { line ->
            val t = line.trimStart()
            if (t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")) "" else line
        }

    @Test
    fun memoryAttributionLineIsComputedOnIoDispatcher() {
        val stripped = code(src)
        // 调用点形如 memoryAttributionLine(playerCount)；定义处是 `fun memoryAttributionLine(`
        val callSites = stripped.lines()
            .withIndex()
            .filter { (_, l) -> l.contains("memoryAttributionLine(") && !l.contains("fun memoryAttributionLine(") }
        assertTrue(
            "memoryAttributionLine() 必须恰好有一处调用点（找到 ${callSites.size} 处）",
            callSites.size == 1,
        )
        val idx = callSites.first().index
        // 取调用点前后的一段（含调用点本身），确认它被 Dispatchers.IO 的 launch + runCatching 包住
        val all = stripped.lines()
        val window = all.subList(maxOf(0, idx - 6), minOf(all.size, idx + 2)).joinToString("\n")
        assertTrue(
            "memoryAttributionLine() 必须在 Dispatchers.IO 里算：主线程采样点名了它" +
                "（memoryAttributionLine ⟸ startPositionUpdates，占 8~9%），" +
                "而 Debug.getMemoryInfo 读 /proc/self/smaps 很慢。\n上下文：\n$window",
            window.contains("Dispatchers.IO"),
        )
        assertTrue(
            "诊断行抛异常会崩掉整个 App，调用点必须 runCatching 包住。\n上下文：\n$window",
            window.contains("runCatching"),
        )
    }
}
