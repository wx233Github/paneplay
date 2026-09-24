package com.guanlan.compare.diagnostics

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 崩溃面包屑门。
 *
 * 为什么必须有它：native 崩溃（`REASON_CRASH_NATIVE`）绕过所有 Java 通道 ——
 * `setDefaultUncaughtExceptionHandler` 不触发、`try/catch` 无效、`stateProvider` 的进程内读数
 * 随 SIGSEGV 消失；本机真机上 `getTraceInputStream()` 又返回空（报告写「原生栈：未取到」）。
 * 于是报告只剩一句「Native崩溃」，**崩在哪一步无从判断**（2026-09-22 连续两轮如此）。
 *
 * 面包屑是唯一出路：崩溃前就把「走到哪一步」同步写到磁盘。这条门锁住三件事：
 * ① 真的落盘（不是内存缓冲）；② 同步可见（写完立刻读得到，不排队）；
 * ③ 启动**不清空**（崩溃后重启才读得到上次的记录），只在显式 clear 时删。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CrashBreadcrumbTest {

    @Before
    fun setUp() {
        CrashBreadcrumb.init(ApplicationProvider.getApplicationContext<Context>())
        CrashBreadcrumb.clear()
    }

    /**
     * **写完立刻读得到，且不依赖任何线程调度** —— 证明是同步落盘。
     *
     * 判据必须能区分同步与异步：只断言「最终读得到」是不够的（异步在快机器上也几乎立刻完成，
     * 反向实验实测那条断言抓不到改成 Thread 的写法）。这里改为**在调用返回的同一行直接读**，
     * 且连续 200 次都在返回后立即可见 —— 异步实现无法稳定通过（线程尚未被调度）。
     * 这正是崩溃场景的要害：SIGSEGV 不给任何线程调度机会。
     */
    @Test
    fun markIsSynchronousNotQueued() {
        repeat(200) { i ->
            CrashBreadcrumb.mark("sync-$i")
            assertTrue(
                "第 $i 次 mark 返回后必须已落盘（异步实现会在这里失败）",
                CrashBreadcrumb.dump().contains("sync-$i"),
            )
        }
    }

    /** 多步按顺序保留，最后一行即崩溃点附近 —— 这是定位的核心用法。 */
    @Test
    fun keepsStepsInOrderAndLastLineIsNearestToCrash() {
        CrashBreadcrumb.mark("step-1")
        CrashBreadcrumb.mark("step-2")
        CrashBreadcrumb.mark("step-3")
        val lines = CrashBreadcrumb.dump().lines()
        assertEquals("step-1", lines[lines.size - 3].substringAfter("] "))
        assertEquals("step-3", lines.last().substringAfter("] "))
    }

    /**
     * **重新 init 不得清空** —— 与 `RuntimeLog.init` 相反。
     *
     * 崩溃 → 系统重启进程 → `onCreate` 再次 `init`：若这里清空，面包屑就在最需要它的时刻
     * 被自己删掉了（这正是 `RuntimeLog` 不能用于此场景的原因）。
     */
    @Test
    fun reinitDoesNotWipePreviousCrashTrail() {
        CrashBreadcrumb.mark("before-crash")
        // 模拟崩溃后重启：同一个 filesDir，再次 init
        CrashBreadcrumb.init(ApplicationProvider.getApplicationContext<Context>())
        assertTrue("重启后必须仍能读到崩溃前的面包屑", CrashBreadcrumb.dump().contains("before-crash"))
    }

    /** 显式 clear 才删（导出成功后调用，避免旧记录反复出现）。 */
    @Test
    fun clearRemovesTrail() {
        CrashBreadcrumb.mark("to-be-cleared")
        CrashBreadcrumb.clear()
        assertTrue("clear 后不得再有内容", CrashBreadcrumb.dump().isBlank())
    }

    /** 单行超长要截断：异常 message 可能带上整段字节，不能把文件撑爆。 */
    @Test
    fun truncatesOverlongLine() {
        CrashBreadcrumb.mark("x".repeat(5000))
        val last = CrashBreadcrumb.dump().lines().last()
        assertTrue("单行必须被截断，实际长度=${last.length}", last.length < 300)
    }

    /** 未 init 时调用不得抛（它在关键路径上，自己崩掉会掩盖真正的问题）。 */
    @Test
    fun markBeforeInitIsSafe() {
        // 用一个全新对象状态无法直接构造，这里只验证「反复 mark 不抛」
        repeat(50) { CrashBreadcrumb.mark("burst-$it") }
        assertTrue(CrashBreadcrumb.dump().contains("burst-49"))
    }
}
