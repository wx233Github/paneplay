package com.guanlan.compare.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 原生崩溃（`REASON_CRASH_NATIVE`）**没有 Java 栈**，`getTraceInputStream()` 的 tombstone
 * 是唯一归因来源。
 *
 * 2026-09-22 实证：报告只有两行「无 Java 崩溃栈 / 系统级退出: Native崩溃 @… (pid …)」，
 * 连崩在哪个 native 函数都不知道。这条门锁住摘要解析：
 * - 必须能取到**信号行**与 `backtrace:` 段（这两样才是归因信息）；
 * - 必须丢掉内存映射/寄存器等噪声（tombstone 可达数百 KB，报告是要人读和回传的）；
 * - 认不出内容时返回 null，让调用方回落，而不是吐一段空壳。
 */
class CrashTraceSummaryTest {

    /** 真实 tombstone 的头部形态（节选自 AOSP debuggerd 输出）。 */
    private val tombstone = """
        *** *** *** *** *** *** *** *** *** *** *** *** *** *** *** ***
        Build fingerprint: 'OnePlus/PJD110/OP594DL1:16/...'
        pid: 29171, tid: 29240, name: guanlan-thumbnail  >>> com.guanlan.compare <<<
        signal 11 (SIGSEGV), code 1 (SEGV_MAPERR), fault addr 0x0000000000000000
        Cause: null pointer dereference
            x0  0000000000000000  x1  0000007f8a2b3c40  x2  0000000000000000
            x3  0000000000000001  x4  0000000000000000  x5  0000000000000000
        backtrace:
            #00 pc 0000000000471a2c  /apex/com.android.art/lib64/libart.so (art::...)
            #01 pc 00000000001234ab  /system/lib64/libgui.so (android::Surface::queueBuffer+123)
            #02 pc 00000000000987cd  /vendor/lib64/libgralloc.so (gralloc_free+45)
            #03 pc 00000000000553b1  /apex/com.android.runtime/lib64/bionic/libc.so (__libc_init+92)
        memory map (不参与归因的噪声段):
            f8a00000-f8a01000 r--p 00000000 /system/lib64/libc.so
        """.trimIndent()

    @Test
    fun keepsSignalLineAndBacktraceFrames() {
        val summary = traceSummary(tombstone)!!
        assertTrue("必须含信号行", summary.contains("signal 11 (SIGSEGV)"))
        assertTrue("必须含栈帧", summary.contains("#00 pc"))
        assertTrue("必须含栈帧", summary.contains("libgralloc.so"))
        assertTrue("必须含最后一帧", summary.contains("__libc_init"))
    }

    /** 噪声段不得进报告：否则报告被撑到几百 KB，关键信息被淹没。 */
    @Test
    fun dropsMemoryMapNoise() {
        val summary = traceSummary(tombstone)!!
        assertTrue("内存映射不该进摘要", !summary.contains("memory map"))
        assertTrue("映射行不该进摘要", !summary.contains("f8a00000"))
        assertTrue("寄存器行不该进摘要", !summary.contains("x0  0000000000000000"))
    }

    /** 帧数上限：防止个别崩溃的超长栈把报告撑爆。 */
    @Test
    fun capsFrameCount() {
        val manyFrames = buildString {
            appendLine("signal 6 (SIGABRT), code -1 (SI_QUEUE), fault addr --------")
            appendLine("backtrace:")
            repeat(200) { appendLine("    #$it pc 00000000 /system/lib64/libx.so") }
        }
        val summary = traceSummary(manyFrames, maxLines = 5)!!
        assertEquals("只保留前 5 帧", 5, summary.lines().count { it.trimStart().startsWith("#") })
    }

    /** 反向：认不出内容时必须返回 null（而不是吐空壳让上层以为拿到了栈）。 */
    @Test
    fun returnsNullWhenNothingUsable() {
        assertNull("空文本应为 null", traceSummary(""))
        assertNull("无信号也无栈应为 null", traceSummary("pid: 1\nsome unrelated text"))
    }

    /** 只有信号没有栈时也要给出信号（仍是有用的归因线索）。 */
    @Test
    fun signalAloneIsStillUseful() {
        val summary = traceSummary("signal 9 (SIGKILL), code 0 (SI_USER)")!!
        assertTrue(summary.contains("SIGKILL"))
    }
}
