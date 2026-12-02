package com.paneplay.session

/**
 * 「视频列表」的槽位策略：删除 / 隐藏 / 增补三件事的**纯逻辑**（无 Android 依赖，可直测）。
 *
 * ## 为什么是「槽位停用」而不是压缩数组
 *
 * 身份键 `"video-N"` 由 `selectedUris` **下标派生**，全仓约 27 处用
 * `substringAfterLast('-').toIntOrNull()` 反解回下标；`selectedUris` 约 90 处引用。
 * 真删除并压缩数组 → 后面所有下标前移 → 必须同步置换 9 类按位置存的状态
 * （`sourceRoles`/`referenceSource`/`analysisTargetSource`/`offsetsMs`/`markers[].sourceId`/
 * `loops[].target`/`sourceVolumes`/`perSourceMuted`/`sourceSpeeds`/`lastPositions`/
 * `detachedSources`），漏一处即静默错位。故**槽位与身份键全程不动**，只记录哪几格不用了。
 *
 * ## 四类视图（全部由本对象导出，禁止各处自行推导）
 *
 * | 视图 | 含义 |
 * |---|---|
 * | 画面路 [visibleIdentities] | 真正绘制与播放的路（不含隐藏、不含已删除） |
 * | 列表行 [listedIdentities] | 「视频列表」里的行（**含隐藏**，不含已删除） |
 * | 活跃数 [activeCount] | 画面路数量，是路数上下限的**唯一**判据 |
 * | 可加空槽 [availableSlots] | 加号能补的位置（已删除的槽优先复用，再向后扩） |
 *
 * 隐藏是**临时**态（不入存档），删除是**持久**态（入存档）；两者共用同一套停用语义，
 * 区别只在是否清设置、是否占列表行、以及播放器是 `stop()` 还是 `release()`。
 */
object VideoSlotPolicy {
    /** 路数上限。超过 4 路解码与内存都吃不住（`VideoSelection.limitForComparison` 同值）。 */
    const val MAX_SLOTS = 4

    /** 路数下限。低于 2 路没有对照意义（`VideoSelection.canStartComparison` 同值）。 */
    const val MIN_ACTIVE = 2

    /** 画面路身份（保持槽位升序）：不在删除集、不在隐藏集。 */
    fun visibleIdentities(removed: Set<Int>, hidden: Set<Int>, count: Int): List<Int> =
        (0 until count.coerceAtLeast(0)).filter { it !in removed && it !in hidden }

    /** 列表行身份（保持槽位升序）：不在删除集（隐藏的路仍占一行）。 */
    fun listedIdentities(removed: Set<Int>, count: Int): List<Int> =
        (0 until count.coerceAtLeast(0)).filter { it !in removed }

    /** 活跃路数 = 画面路数量。上下限判定一律用它。 */
    fun activeCount(removed: Set<Int>, hidden: Set<Int>, count: Int): Int =
        visibleIdentities(removed, hidden, count).size

    /**
     * 还能不能再隐藏一路。
     *
     * 判据是**隐藏后活跃数仍 ≥ [MIN_ACTIVE]**：已隐藏的路自身不算（它已在画面外，
     * 再次点击是「恢复」而非「隐藏」，见 [canToggleVisibility]）。
     */
    fun canHide(removed: Set<Int>, hidden: Set<Int>, count: Int, identity: Int): Boolean =
        identity !in removed &&
            identity !in hidden &&
            activeCount(removed, hidden, count) > MIN_ACTIVE

    /** 隐藏行恒可恢复（恢复只会让活跃数变多，不受下限约束）。 */
    fun canUnhide(identity: Int, hidden: Set<Int>): Boolean = identity in hidden

    /** 该行当前是「隐藏」还是「可见」，用于选择眼睛图标的形态。 */
    fun isHidden(identity: Int, hidden: Set<Int>): Boolean = identity in hidden

    /**
     * 能不能删除这一路。
     *
     * 与 [canHide] 的差别：**隐藏路自身也可被删除**（它已在画面外，删除只是把它从列表移除），
     * 故活跃数判定只要求「删除后画面仍 ≥ [MIN_ACTIVE]」——隐藏路删除不影响画面数，
     * 此时额外允许（判据是删除后可见路数，而非当前活跃数）。
     */
    fun canDelete(removed: Set<Int>, hidden: Set<Int>, count: Int, identity: Int): Boolean {
        if (identity in removed) return false
        // 该路若在画面内，删掉它画面少一路；若已隐藏，画面数不变
        val visibleAfter = if (identity in hidden) {
            activeCount(removed, hidden, count)
        } else {
            activeCount(removed, hidden, count) - 1
        }
        return visibleAfter >= MIN_ACTIVE
    }

    /**
     * 加号可补的空槽（升序）：**已删除的槽优先复用**，不够则从 [currentSize] 起向后扩，
     * 上限 [MAX_SLOTS]。
     *
     * 复用已删除的槽意味着身份键被新视频继承（如删了 `video-1` 再补一路，新视频就是
     * `video-1`），这样「身份永不变」在补路时同样成立——不需要新造身份，也不会与既有槽冲突。
     */
    fun availableSlots(removed: Set<Int>, currentSize: Int): List<Int> {
        val reusable = removed.filter { it in 0 until currentSize }.sorted()
        val extendFrom = currentSize.coerceAtLeast(0)
        val extended = (extendFrom until MAX_SLOTS).toList()
        return (reusable + extended).distinct().take(MAX_SLOTS)
    }

    /** 列表行数 < [MAX_SLOTS] 时才显示加号（隐藏不改变行数，删除才减）。 */
    fun canAdd(removed: Set<Int>, count: Int): Boolean =
        listedIdentities(removed, count).size < MAX_SLOTS

    /**
     * 坏数据兜底：剔除越界与重复，并在剔除后**活跃数不足下限**时清空删除集。
     *
     * 后者是刻意的保守选择：删除集来自存档，若它把路删到只剩 1 路（存档被外力破坏、
     * 或 `videoUris` 变短），播放器按 1 路无法形成对照，不如整体回到「全不删」的可见状态，
     * 让用户自己再删一次。
     */
    fun normalize(removed: Set<Int>, hidden: Set<Int>, count: Int): Pair<Set<Int>, Set<Int>> {
        if (count <= 0) return emptySet<Int>() to emptySet<Int>()
        val valid = 0 until count
        val cleanedRemoved = removed.filter { it in valid }.toSet()
        val cleanedHidden = hidden.filter { it in valid && it !in cleanedRemoved }.toSet()
        if (activeCount(cleanedRemoved, cleanedHidden, count) >= MIN_ACTIVE) {
            return cleanedRemoved to cleanedHidden
        }
        // 先只清删除集（它来自存档、更可能是坏数据）；仍不足再连隐藏一起清
        if (activeCount(emptySet(), cleanedHidden, count) >= MIN_ACTIVE) {
            return emptySet<Int>() to cleanedHidden
        }
        return emptySet<Int>() to emptySet()
    }
}
