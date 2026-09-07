package com.example.videocompare.diagnostics

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 运行日志：内存环形缓冲 + 异步落盘双份。
 * - 内存 deque 保留最近 [CAP] 条，供 dump 即时读；
 * - 异步 append 到文件（跨重启/超长会话不丢），dump 优先读文件尾部（保顺序）。
 * 设置页「诊断 → 运行日志」开关，导出后停止并清空。
 */
object RuntimeLog {
    /** 手动记录开关：默认关，设置页开启；重启后默认关。 */
    @Volatile
    var enabled: Boolean = false

    const val CAP = 2000
    private const val FILE_NAME = "runtime.log"

    private val lines = ArrayDeque<String>(CAP)
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    private val lock = Any()
    private var logFile: File? = null
    private var writerExecutor: ExecutorService? = null

    /** 在 App onCreate 注入一次：清旧文件、准备异步写盘。 */
    fun init(appContext: Context) {
        synchronized(lock) {
            if (logFile != null) return
            val f = File(appContext.filesDir, FILE_NAME)
            // 手动开关语义=每会话重来：启动清空历史文件
            runCatching { f.delete() }
            logFile = f
            writerExecutor = Executors.newSingleThreadExecutor { r ->
                Thread(r, "runtime-log-writer").apply { isDaemon = true }
            }
        }
    }

    @Synchronized
    fun log(event: String) {
        if (!enabled) return
        val thread = Thread.currentThread().name.ifEmpty { "?" }.take(20)
        val line = "${fmt.format(Date())} [$thread] $event"
        synchronized(lock) {
            if (lines.size >= CAP) lines.pollFirst()
            lines.addLast(line)
        }
        // 写盘不阻塞生产方
        writerExecutor?.execute {
            val f = logFile ?: return@execute
            runCatching {
                f.appendText(line + "\n")
            }
        }
    }

    /** 读文件尾部 [CAP] 行（保顺序）；文件不存在退回内存。 */
    fun dump(): String {
        val f = logFile
        if (f != null && f.exists()) {
            val tail = ArrayDeque<String>(CAP)
            runCatching {
                f.bufferedReader().useLines { seq ->
                    seq.forEach { line ->
                        if (tail.size >= CAP) tail.pollFirst()
                        tail.addLast(line)
                    }
                }
            }
            if (tail.isNotEmpty()) return tail.joinToString(separator = "\n")
        }
        synchronized(lock) { return lines.joinToString(separator = "\n") }
    }

    /** 清空内存与文件；设置页导出成功后调用，并关开关。 */
    fun clear() {
        synchronized(lock) { lines.clear() }
        logFile?.delete()
        enabled = false
    }
}