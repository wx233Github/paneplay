package com.guanlan.compare.media.thumb

/**
 * 「首帧是黑的」问题的**纯逻辑**：亮度计算、候选时间点、选帧判据。
 *
 * ## 为什么需要它
 *
 * 原先取帧时间点固定在 0ms（MMR 用 `getScaledFrameAtTime(0L, …)`，GPU 路径抓最早到达的
 * 那一帧）。但**片头黑场、淡入是常见剪辑手法**，0ms 必然拿到全黑 —— 缩略图于是一片黑。
 *
 * 对策：在若干个候选时间点各取一帧，**挑最亮的**；首个候选点就够亮时立刻返回，正常视频
 * 仍只取一次（见 [selectFrameIndex] 的短路语义）。
 *
 * ## 为什么抽成纯函数
 *
 * 与 `media/` 下其他纯逻辑同一动机：本机没有 adb，真机验证一次要用户手动装包回传日志。
 * 亮度阈值判错**不会抛异常**，只表现为「黑缩略图依旧黑」或「暗调画面被反复重取」，
 * 靠肉眼发现成本极高。
 */
internal object ThumbnailFrameSelection {

    /**
     * 判定「这帧等于黑场」的平均亮度阈值（0~255）。
     *
     * 取 16 是**保守**取值：只把「接近全黑」当无效。夜间、暗调、阴影场景的平均亮度通常远高于
     * 此值，不会被误判；而真正的片头黑场（纯黑或近乎纯黑）在 8 以下。
     * 调高会更激进地救暗开场，代价是暗调画面会多取几帧（变慢）。
     */
    const val BLACK_LUMINANCE_THRESHOLD = 16

    /**
     * 首帧偏暗时接着试的时间点（毫秒）。
     *
     * 不含 0ms —— 首帧本就是第一个候选。**必须覆盖到 8 秒以上**。
     *
     * 2026-09-23 真机读数（`guanlan-thumb-diag`）：杜比视界演示片 `Dolby OnOff (Dolby Vision).mp4`
     * 在 0/1/2/3 秒四个候选点上**全部** `lum=0`，而用户确认这类片子的片头黑场约 **3~5 秒**
     * —— 原候选点（1/2/3 秒）**整段落在黑场里**，等于没筛。故向后扩到 12 秒。
     *
     * 间隔递增（1/2/3/5/8/12）而非等距：黑场通常几秒内结束，前面的点更可能命中，
     * 越往后越可能是「更长的黑场」这种少数情况，稀疏取点即可。
     *
     * 代价可控：只有前面的候选点**都不够亮**时才会走到后面的点，正常视频仍只看首帧。
     */
    fun candidateTimestampsMs(): List<Long> = listOf(1_000L, 2_000L, 3_000L, 5_000L, 8_000L, 12_000L)

    /**
     * GPU 路径是否还应继续等下一帧（纯决策，便于单测）。
     *
     * 终止条件取「**或**」：采够次数、或用完预算，任一满足即停。用 `或` 而非 `与`，是为了让
     * 「高帧率下采够次数」与「低帧率/慢解码下用完预算」两种极端都能及时收手。
     *
     * @param sampleIndex 已完成的采样次数（含本次）
     * @param elapsedMs 距首帧的毫秒数
     */
    fun shouldContinueSampling(
        sampleIndex: Int,
        elapsedMs: Long,
        maxSamples: Int,
        budgetMs: Long,
    ): Boolean = sampleIndex < maxSamples && elapsedMs < budgetMs

    /**
     * 平均亮度（0~255）：按 ITU-R BT.601 的权重。
     *
     * 权重与 `analysis/SsimAnalyzer` 里用的是同一套，避免两处算法不一致。
     * `pixels` 是 ARGB_8888 打包的 int（`Bitmap.getPixels` 的产出）。
     */
    fun averageLuminance(pixels: IntArray): Int {
        if (pixels.isEmpty()) return 0
        var sum = 0L
        for (p in pixels) {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            sum += ((r * 299 + g * 587 + b * 114) / 1000).toLong()
        }
        return (sum / pixels.size).toInt().coerceIn(0, 255)
    }

    /**
     * 从各候选帧的亮度里选出该用哪一帧，返回下标；全为空返回 -1。
     *
     * 判据（顺序即优先级）：
     * 1. **第一个达到阈值**的帧 —— 短路返回，正常视频只看首帧就够，不付多余代价；
     * 2. 都不达标时，取**最亮**的那帧 —— 黑开场视频里「最亮的一张」总比纯黑有信息量。
     *
     * ⚠ 不要在「都不达标」时返回 -1 或 null：那会让本来能出图（虽然暗）的视频彻底没有缩略图，
     * 比给一张偏暗的图更糟。
     */
    fun selectFrameIndex(
        luminances: List<Int>,
        threshold: Int = BLACK_LUMINANCE_THRESHOLD,
    ): Int {
        if (luminances.isEmpty()) return -1
        for ((index, lum) in luminances.withIndex()) {
            if (lum >= threshold) return index
        }
        var best = 0
        for (i in luminances.indices) {
            if (luminances[i] > luminances[best]) best = i
        }
        return best
    }
}
