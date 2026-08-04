package com.example.videocompare.session

object SessionLibrary {
    fun upsert(existing: List<ComparisonSession>, session: ComparisonSession): List<ComparisonSession> {
        return (listOf(session) + existing.filterNot { it.id == session.id })
            .sortedByDescending { it.updatedAtMs }
            .take(5)
    }

    fun canOpen(session: ComparisonSession): Boolean = session.videoUris.size >= 2

    fun rename(session: ComparisonSession, name: String, nowMs: Long): ComparisonSession {
        val normalizedName = name.trim().ifEmpty { session.name }
        return session.copy(name = normalizedName, updatedAtMs = nowMs)
    }
}
