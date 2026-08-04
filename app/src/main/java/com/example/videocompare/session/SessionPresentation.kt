package com.example.videocompare.session

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object SessionPresentation {
    fun referenceVideoName(displayName: String?): String {
        val name = displayName.orEmpty().trim()
        if (name.isEmpty()) return "视频对比"
        return name.substringBeforeLast('.', name).ifBlank { "视频对比" }
    }

    fun lastOpenedAt(timestampMs: Long, timeZone: TimeZone = TimeZone.getDefault()): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
            .format(Date(timestampMs))
}
