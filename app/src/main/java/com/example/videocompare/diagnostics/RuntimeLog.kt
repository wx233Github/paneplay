package com.example.videocompare.diagnostics

import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/**
 * 运行日志环形缓冲：诊断现场问题（如转向黑屏）用。
 * 内存态不落盘，上限 400 条自动丢最旧；设置页「诊断 → 运行日志」导出。
 */
object RuntimeLog {
    /** 手动记录开关：默认关，设置页「诊断 → 运行日志」开启；重启后默认关。 */
    @Volatile
    var enabled: Boolean = false

    private const val CAP = 400
    private val lines = ArrayDeque<String>(CAP)
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    @Synchronized
    fun log(event: String) {
        if (!enabled) return
        if (lines.size >= CAP) lines.pollFirst()
        val thread = Thread.currentThread().name.ifEmpty { "?" }.take(20)
        lines.addLast("${fmt.format(Date())} [$thread] $event")
    }

    @Synchronized
    fun dump(): String = lines.joinToString(separator = "\n")
}
