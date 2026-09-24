package com.guanlan.compare.diagnostics

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 崩溃面包屑：**同步落盘**的关键路径记录。
 *
 * 为什么需要它（2026-09-22 连续两轮真机无据可查）：
 * native 崩溃（`REASON_CRASH_NATIVE`）**绕过所有 Java 通道** —— `setDefaultUncaughtExceptionHandler`
 * 不触发、`try/catch`/`runCatching` 无效、`CrashReporter.stateProvider` 也是进程内的读数
 * （SIGSEGV 后不复存在）。而 `getTraceInputStream()` 在本机真机上返回空
 * （报告里写「原生栈：未取到」）。于是报告只剩一句「Native崩溃」，**崩在哪一步完全无从判断**。
 *
 * 唯一可靠的办法是在崩溃前就把「走到哪一步」写到磁盘上：SIGSEGV 只毁内存，不毁已落盘的文件。
 *
 * 与其他诊断设施的区别（三者都替代不了它）：
 * - [RuntimeLog]：首行 `if (!enabled) return`（默认关、要用户手动拨开），且异步写盘
 *   （崩溃时队列里的内容还没落盘）→ 对「启动后几秒就崩」完全无效。
 * - [CrashReporter.stateProvider]：进程内读数，崩溃即消失。
 * - 本类：**不受开关控制、同步 append、启动不清空**（这样崩溃后重启仍能读到上次的记录）。
 *
 * 开销：每步一次 `File.appendText`（约 0.1ms 级），且只在关键节点调用，量级与抽帧同阶。
 * 上限 [MAX_BYTES]，超了就截尾，不会无限增长。
 */
object CrashBreadcrumb {

    private const val FILE_NAME = "crash-breadcrumb.log"

    /** 单文件上限；超出后只保留尾部 [KEEP_TAIL_BYTES]，防止长期运行无限增长。 */
    private const val MAX_BYTES = 64 * 1024L
    private const val KEEP_TAIL_BYTES = 32 * 1024

    /** 单行上限，防止某步把超长字符串（如异常 message 带整段字节）写进来。 */
    private const val MAX_LINE = 200

    private val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private val lock = Any()

    @Volatile
    private var file: File? = null

    /**
     * 在 App onCreate 注入一次。
     *
     * ⚠ **刻意不删旧文件**（与 [RuntimeLog.init] 相反）：崩溃后面包屑必须还在，
     * 用户下次启动导出报告时才读得到「上次崩在哪」。清理只发生在导出成功后（[clear]）。
     */
    fun init(appContext: Context) {
        synchronized(lock) {
            if (file != null) return
            file = File(appContext.filesDir, FILE_NAME)
        }
    }

    /**
     * 记一步。**必须廉价且绝不抛**：它在关键路径上，自己崩掉会掩盖真正的问题。
     *
     * `appendText` 内部 `FileOutputStream(append=true)` + close，是同步落盘；不排队。
     */
    fun mark(event: String) {
        val f = file ?: return
        runCatching {
            val thread = Thread.currentThread().name.ifEmpty { "?" }.take(16)
            val line = "${fmt.format(Date())} [$thread] ${event.take(MAX_LINE)}"
            synchronized(lock) {
                if (f.length() > MAX_BYTES) {
                    f.writeText(f.readText().takeLast(KEEP_TAIL_BYTES))
                }
                f.appendText(line + "\n")
            }
        }
    }

    /** 读尾部若干行；无内容返回空串（调用方据此决定是否打这一段）。 */
    fun dump(maxLines: Int = 60): String {
        val f = file ?: return ""
        return runCatching {
            if (!f.exists()) return ""
            f.readLines().takeLast(maxLines).joinToString("\n")
        }.getOrDefault("")
    }

    /** 导出成功后清理：与 [RuntimeLog.clear] 同一时机（避免同一份旧记录反复出现在后续报告里）。 */
    fun clear() {
        synchronized(lock) { runCatching { file?.delete() } }
    }
}
