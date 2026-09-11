package com.example.videocompare.session

object SessionLibrary {
    /**
     * 合并并按最近更新排序。**不截断**：早先限 5 条使项目库列表永远不可滑动（用户报「5 条会话
     * 本身就不合理」）；会话是纯文本配置（SharedPreferences），不复制视频，条数增长无磁盘风险。
     */
    fun upsert(existing: List<ComparisonSession>, session: ComparisonSession): List<ComparisonSession> {
        return (listOf(session) + existing.filterNot { it.id == session.id })
            .sortedByDescending { it.updatedAtMs }
    }

    fun canOpen(session: ComparisonSession): Boolean = session.videoUris.size >= 2

    fun rename(session: ComparisonSession, name: String, nowMs: Long): ComparisonSession {
        val normalizedName = name.trim().ifEmpty { session.name }
        return session.copy(name = normalizedName, updatedAtMs = nowMs)
    }
}
