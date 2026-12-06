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
        val existing = loadAll()
        val previous = existing.firstOrNull { it.id == session.id }
        // 仅「查看/恢复/播放推进」产生的保存不刷新 updatedAt：否则会话会被提到列表最前，
        // 历史页顶部「会话对比」横条随之重排（用户报「点第 2/3 个会话返回后列表右移」）。
        // 只有结构性字段变化（加/删/换路、改名、角色、顺序、标记、工具栏等）才更新时间戳。
        val toSave = if (previous != null &&
            previous.copy(
                updatedAtMs = session.updatedAtMs,
                lastPositions = session.lastPositions,
                detachedSources = session.detachedSources,
                lastPlaying = session.lastPlaying,
                offsetsMs = session.offsetsMs,
            ) == session
        ) {
            session.copy(updatedAtMs = previous.updatedAtMs)
        } else {
            session
        }
        saveAll(SessionLibrary.upsert(existing, toSave))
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
