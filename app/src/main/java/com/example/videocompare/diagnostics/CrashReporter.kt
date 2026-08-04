package com.example.videocompare.diagnostics

import android.content.Context
import android.os.Build
import android.os.Looper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CrashReporter(private val context: Context) {
    private val preferences = context.getSharedPreferences("crash_report", Context.MODE_PRIVATE)
    private val events = ArrayDeque<String>()

    fun record(event: String) {
        if (events.size >= 40) events.removeFirst()
        events.addLast(event)
    }

    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { save(thread, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun hasReport(): Boolean = preferences.contains(KEY)

    fun read(): String? = preferences.getString(KEY, null)

    fun clear() {
        preferences.edit().remove(KEY).apply()
    }

    private fun save(thread: Thread, throwable: Throwable) {
        val snapshot = CrashReportSnapshot(
            timestamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US).format(Date()),
            appVersion = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown",
            androidVersion = Build.VERSION.SDK_INT.toString(),
            device = "${Build.MANUFACTURER} ${Build.MODEL}",
            thread = if (thread === Looper.getMainLooper().thread) "main" else thread.name,
            throwable = throwable,
            recentEvents = events.toList(),
        )
        preferences.edit().putString(KEY, CrashReportFormatter.format(snapshot)).commit()
    }

    private companion object {
        const val KEY = "last_report"
    }
}
