package com.guanlan.compare.session

/**
 * 会话存档里「按槽位展开」的那几根平行列表。
 *
 * `ComparisonSession` 的 `offsetsMs` / `sourceVolumes` / `perSourceMuted` / `sourceSpeeds` /
 * `videoNames` / `displayOrder` / `removedSlots` 都是**按 `0 until 路数` 的槽位下标**展开的数组，
 * 而运行时状态是 `"video-N"` 为键的 map。下标与身份键的换算原先散落在 `MainActivity.saveSession()`
 * 里，一处漏改就让音量/静音/速度作用到别的视频上（本项目为此付过代价）。
 *
 * 这里把换算收成一个纯函数：输入运行时 map / 列表，输出可单元测试的平行列表，`saveSession()`
 * 只负责组装。纯 Kotlin、不依赖 Android，便于 JVM 单测覆盖「缺键回落默认」「名字补齐」「座位表归一」。
 */
internal data class SessionSlotLists(
    val offsetsMs: List<Long>,
    val sourceVolumes: List<Int>,
    val perSourceMuted: List<Boolean>,
    val sourceSpeeds: List<Float>,
    val videoNames: List<String>,
    val displayOrder: List<Int>,
    val removedSlots: List<Int>,
)

internal object SessionSlotBuilder {

    /**
     * @param videoCount 总槽数（含已删除槽，`videoUris.size`）
     * @param playbackSpeed 全局播放速度（每路独立速度不跨会话保留，全部按它写）
     * @param offsetsBySlot 键 `"video-N"` → 逻辑偏移（ms）
     * @param volumesBySlot 键 `"video-N"` → 音量百分比
     * @param mutedBySlot 键 `"video-N"` → 是否静音
     * @param names 每槽自定义名（可短于槽数，缺的补空串）
     * @param displayOrder 座位表（会被 [VideoDisplayOrder.normalize] 规整成合法排列）
     * @param removed 已删除槽集合（输出按升序，便于比对）
     */
    fun build(
        videoCount: Int,
        playbackSpeed: Float,
        offsetsBySlot: Map<String, Long>,
        volumesBySlot: Map<String, Int>,
        mutedBySlot: Map<String, Boolean>,
        names: List<String>,
        displayOrder: List<Int>,
        removed: Set<Int>,
    ): SessionSlotLists {
        val slots = 0 until videoCount
        return SessionSlotLists(
            offsetsMs = slots.map { offsetsBySlot["video-$it"] ?: 0L },
            sourceVolumes = slots.map { volumesBySlot["video-$it"] ?: 100 },
            perSourceMuted = slots.map { mutedBySlot["video-$it"] ?: false },
            sourceSpeeds = slots.map { playbackSpeed },
            videoNames = slots.map { names.getOrElse(it) { "" } },
            displayOrder = VideoDisplayOrder.normalize(displayOrder, videoCount),
            removedSlots = removed.sorted(),
        )
    }
}
