package com.example.videocompare.analysis

data class SeekPreviewKey(
    val referenceUri: String,
    val compareUri: String,
    val positionBucketMs: Long,
) {
    companion object {
        fun from(referenceUri: String, compareUri: String, positionMs: Long): SeekPreviewKey =
            SeekPreviewKey(
                referenceUri = referenceUri.toString(),
                compareUri = compareUri.toString(),
                positionBucketMs = (positionMs.coerceAtLeast(0L) / 100L) * 100L,
            )
    }
}

class SeekPreviewCache(private val maxEntries: Int = 6) {
    private val entries = object : LinkedHashMap<SeekPreviewKey, SeekPreviewPair>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<SeekPreviewKey, SeekPreviewPair>?): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun get(key: SeekPreviewKey): SeekPreviewPair? = entries[key]

    @Synchronized
    fun put(key: SeekPreviewKey, value: SeekPreviewPair) {
        entries[key] = value
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }
}
