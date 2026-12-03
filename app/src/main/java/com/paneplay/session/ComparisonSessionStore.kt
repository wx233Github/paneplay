package com.paneplay.session

import android.content.Context
import com.paneplay.diagnostics.RuntimeLog

class ComparisonSessionStore(
    context: Context
) {
    private val preferences = context.getSharedPreferences("comparison_sessions", Context.MODE_PRIVATE)

    fun loadAll(): List<ComparisonSession> {
        val count = preferences.getInt("count", 0)
        return (0 until count).mapNotNull { index ->
            preferences.getString("session_$index", null)?.let { raw ->
                // 解码失败必须留痕：静默丢弃在用户眼里就是「项目库里的会话无故消失」，
                // 而日志里连一行都没有时无从判断是坏数据还是 codec 回归。
                runCatching { ComparisonSessionCodec.decode(raw) }
                    .onFailure {
                        RuntimeLog.log(
                            "session:decode-fail index=$index bytes=${raw.length} " +
                                "ex=${it.javaClass.simpleName} msg=${it.message}",
                        )
                    }
                    .getOrNull()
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
