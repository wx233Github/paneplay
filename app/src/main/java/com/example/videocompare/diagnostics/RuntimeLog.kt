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
            // 队列上界：默认的 LinkedBlockingQueue 是**无界**的，写盘跟不上就无限积压。
            // 满了直接丢新行（诊断日志丢行可接受，OOM 不可接受）。
            writerExecutor = java.util.concurrent.ThreadPoolExecutor(
                1,
                1,
                0L,
                java.util.concurrent.TimeUnit.MILLISECONDS,
                java.util.concurrent.ArrayBlockingQueue(256),
            ) { r ->
                Thread(r, "runtime-log-writer").apply { isDaemon = true }
            }.apply { setRejectedExecutionHandler(java.util.concurrent.ThreadPoolExecutor.DiscardPolicy()) }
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

    /**
     * 内存态读；**不隐藏落盘队列的积压**（做诊断探针时最容易漏的一环）。
     *
     * 真机上开日志后 OOM，两次栈都落在 GC 后的分配失败（`<1% of heap free after GC`）。
     * 「谁在占堆」的第一嫌疑是这个单线程写盘队列：日志 3.1 行/秒 + 每次 `f.appendText`
     * 都新建一个 FileOutputStream/Writer 并打开关闭文件，在低内存设备上跟随不上就积压；
     * R8 下只看到 `Log.i` 说明末尾那批是播放器内部打的，积压时它也跟着进来。
     */
    fun queueDepth(): Int = writerExecutor?.let { ex -> (ex as? java.util.concurrent.ThreadPoolExecutor)?.queue?.size ?: 0 } ?: 0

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
        // 关日志时必须把积压排空：积压的是待写行的闭包，留着就是占堆对象，而且
        // 会继续往刚删掉的文件里写。clear 语义 = 停止并清空（设置页「导出后停止」）。
        (writerExecutor as? java.util.concurrent.ThreadPoolExecutor)?.queue?.clear()
        logFile?.delete()
        enabled = false
    }
}