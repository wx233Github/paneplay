package com.example.videocompare.analysis

data class SeekPreviewKey(
    val uris: List<String>,
    val positionBucketMs: Long,
) {
    companion object {
        fun from(uris: List<String>, positionMs: Long): SeekPreviewKey =
            SeekPreviewKey(
                uris = uris,
                positionBucketMs = (positionMs.coerceAtLeast(0L) / 100L) * 100L,
            )

        /** 兼容旧双路签名（缓存键语义不变：位置桶 + 全部源 URI） */
        fun from(referenceUri: String, compareUri: String, positionMs: Long): SeekPreviewKey =
            from(listOf(referenceUri, compareUri), positionMs)
    }
}

class SeekPreviewCache(private val maxEntries: Int = 6) {
    private val entries = object : LinkedHashMap<SeekPreviewKey, SeekPreviewFrames>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<SeekPreviewKey, SeekPreviewFrames>?): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun get(key: SeekPreviewKey): SeekPreviewFrames? = entries[key]

    @Synchronized
    fun put(key: SeekPreviewKey, value: SeekPreviewFrames) {
        entries[key] = value
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }
}
