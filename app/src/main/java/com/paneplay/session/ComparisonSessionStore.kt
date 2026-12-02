package com.paneplay.session

import android.content.Context

class ComparisonSessionStore(
    context: Context
) {
    private val preferences = context.getSharedPreferences("comparison_sessions", Context.MODE_PRIVATE)

    fun loadAll(): List<ComparisonSession> {
        val count = preferences.getInt("count", 0)
        return (0 until count).mapNotNull { index ->
            preferences.getString("session_$index", null)?.let { raw ->
                runCatching { ComparisonSessionCodec.decode(raw) }.getOrNull()
            }
        }.sortedByDescending { it.updatedAtMs }
    }

    fun loadLatest(): ComparisonSession? = loadAll().firstOrNull()

    fun save(session: ComparisonSession) {
        saveAll(SessionLibrary.upsert(loadAll(), session))
    }

    fun delete(sessionId: String) {
        saveAll(loadAll().filterNot { it.id == sessionId })
    }

    fun rename(sessionId: String, name: String) {
        saveAll(
            loadAll().map { session ->
                if (session.id == sessionId) SessionLibrary.rename(session, name, System.currentTimeMillis()) else session
            }
        )
    }

    private fun saveAll(sessions: List<ComparisonSession>) {
        preferences.edit().clear().apply {
            putInt("count", sessions.size)
            sessions.forEachIndexed { index, session -> putString("session_$index", ComparisonSessionCodec.encode(session)) }
        }.apply()
    }
}
