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

    /** 当前缓存位图总字节数（诊断用：分辨是不是预览帧把堆吃满）。 */
    @Synchronized
    fun approximateByteCount(): Long =
        entries.values.sumOf { frames -> frames.frames.sumOf { it.bitmap.allocationByteCount.toLong() } }

    /**
     * 清空并**立即回收**位图。
     *
     * 只丢引用等 GC 在高频拖动下来不及：4x 长按/连续拖动一次走 2.6s 连续位置，每拍都可能
     * 生成新预览帧；解码器缓冲 + 预览位图叠加会顶到 largeHeap 上限（512MB）。
     * 真机实锤：两路 4K @4x 崩在 `OutOfMemoryError: target footprint 536870912`，
     * 崩溃点落在 Compose 重组里的字符串格式化（内存已被别处吃光的典型表现）。
     */
    @Synchronized
    fun clearAndRecycle() {
        entries.values.forEach { frames -> frames.frames.forEach { runCatching { it.bitmap.recycle() } } }
        entries.clear()
    }
}
