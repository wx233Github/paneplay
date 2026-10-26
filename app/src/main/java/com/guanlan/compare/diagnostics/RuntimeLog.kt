package com.guanlan.compare.diagnostics

import android.content.Context
import android.content.SharedPreferences
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService

/**
 * 运行日志：内存环形缓冲 + 异步落盘双份。
 * - 内存 deque 保留最近 [CAP] 条，供 dump 即时读；
 * - 异步 append 到文件（跨重启/超长会话不丢），dump 优先读文件尾部（保顺序）。
 * 设置页「诊断 → 运行日志」开关，导出后停止并清空。
 */
object RuntimeLog {
    /**
     * 手动记录开关：默认关，设置页开启。
     *
     * **跨重启保留**（见 [attach]/[updateRecording]）：启动期的问题（冷启动闪一下、首帧落位）
     * 只发生在进程起来的那几百毫秒内，开关如果重启即关，这类问题永远采集不到 ——
     * 用户能做的只有「开开关 → 杀掉 → 冷启动复现 → 导出」，前提正是开关能活过重启。
     */
    @Volatile
    var enabled: Boolean = false

    private const val PREF_NAME = "runtime_log"
    private const val PREF_KEY = "enabled"

    /** 由宿主在 `Application.onCreate`/`Activity.onCreate` 最早处 [attach] 一次。 */
    private var prefs: SharedPreferences? = null

    const val CAP = 2000
    private const val FILE_NAME = "runtime.log"

    private val lines = ArrayDeque<String>(CAP)
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    private val lock = Any()
    private var logFile: File? = null
    private var writerExecutor: ExecutorService? = null

    /** 本次会话（自 [clear] 以来）已记录的行数——含已被 CAP 淘汰的旧行。UI 的容量条用。 */
    private var recordedCount = 0L

    /**
     * 被丢弃的行数（写盘队列满 + CAP 淘汰）。
     *
     * 原来是 `DiscardPolicy` 静默丢——导出的是一份**看起来完整、实际漏行**的日志，
     * 比没有日志更误导。现在计数并打进导出头。
     */
    private var droppedCount = 0L

    /** 当前缓冲里还有多少行（受 [CAP] 约束，可安全在主线程读）。UI 容量条用。 */
    fun bufferedCount(): Int = synchronized(lock) { lines.size }

    /** 本次会话（自 [clear] 以来）记录了多少行，含已被 CAP 淘汰的旧行。 */
    fun recordedCount(): Long = synchronized(lock) { recordedCount }

    /** 丢行数：>0 时导出头必须写明，否则读者会以为日志是完整的。 */
    fun droppedCount(): Long = synchronized(lock) { droppedCount }

    /**
     * 有没有东西可导出。
     *
     * ⚠ 这是导出按钮的**唯一**判据，🚫 不要用 `enabled`（开关状态）：关掉开关不会删掉
     * 已经记下的内容（只有导出后的 [clear] 才删），拿开关当判据会出现「数据在、按钮却灰着」
     * ——用户手滑关一下开关就再也导不出来。
     *
     * 纯内存判定：🚫 不要在这里读文件（它会在主线程被 Compose 每帧调）。
     */
    fun hasContent(): Boolean = synchronized(lock) { recordedCount > 0 }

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
            }.apply {
                // 队列满时**计数**丢弃而不是静默丢：导出头会打出来，读者能判新日志是否完整
                setRejectedExecutionHandler { _, _ ->
                    synchronized(lock) { droppedCount++ }
                }
            }
        }
    }

    @Synchronized
    /** 恢复上次的开关状态（必须在任何 [log] 调用之前执行）。 */
    fun attach(context: Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs = p
        enabled = p.getBoolean(PREF_KEY, false)
    }

    /** 设置开关并持久化：下次冷启动仍按这次的选择（名字避开 `enabled` 的自动 setter）。 */
    fun updateRecording(value: Boolean) {
        enabled = value
        prefs?.edit()?.putBoolean(PREF_KEY, value)?.apply()
    }

    fun log(event: String) {
        if (!enabled) return
        val thread = Thread.currentThread().name.ifEmpty { "?" }.take(20)
        val line = "${fmt.format(Date())} [$thread] $event"
        synchronized(lock) {
            if (lines.size >= CAP) {
                lines.pollFirst()
                // CAP 淘汰同样计入丢行：否则「缓冲满了」这件事只表现为行数停在 2000，
                // 读者看不出更早的行已经没了。
                droppedCount++
            }
            lines.addLast(line)
            recordedCount++
        }
        // 写盘不阻塞生产方
        runCatching {
            writerExecutor?.execute {
                val f = logFile ?: return@execute
                runCatching {
                    f.appendText(line + "\n")
                }
            }
        }.onFailure {
            // DiscardPolicy 只对「队列已满」返回而不抛，走到这里的是线程池已停摆：同样计数
            synchronized(lock) { droppedCount++ }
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

    /** 清空内存与文件并归零计数；设置页导出成功后调用，并关开关。 */
    fun clear() {
        synchronized(lock) {
            lines.clear()
            recordedCount = 0L
            droppedCount = 0L
        }
        // 关日志时必须把积压排空：积压的是待写行的闭包，留着就是占堆对象，而且
        // 会继续往刚删掉的文件里写。clear 语义 = 停止并清空（设置页「导出后停止」）。
        (writerExecutor as? java.util.concurrent.ThreadPoolExecutor)?.queue?.clear()
        logFile?.delete()
        enabled = false
    }
}