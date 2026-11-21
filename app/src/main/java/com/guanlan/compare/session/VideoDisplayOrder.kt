package com.guanlan.compare.session

/**
 * 视频**显示顺序**（座位表）。
 *
 * 背景与判据（2026-XX 调研结论，勿重新推导）：
 *  - 全仓的视频身份是 `"video-N"` 且**由数组下标派生**：`sourceRoles`、`offsetsMs`、
 *    `sourceVolumes`、`sourceSpeeds`、`sourceMutedSources`、`detachedSources`、
 *    `lastPositions`、`markers[].sourceId`、`loops[].target`、`referenceSource`、
 *    `analysisTargetSource` 全部按身份键。
 *  - 因此**排序绝不能重排这些数组**：那要求 9 类状态同步置换，漏一处即静默错位
 *    （表现：调音量作用到别的视频上，且不报错）。
 *  - 本对象只表达「第几个格子画哪个身份的视频」，与身份数组解耦。
 *
 * 表示法：`order[slot] = 身份序号`，且恒为 `0 until count` 的一个排列。
 * 空列表按「自然顺序」解释（老存档无此字段）。
 */
object VideoDisplayOrder {

    /** 自然顺序：第 i 格画第 i 个身份。 */
    fun natural(count: Int): List<Int> = (0 until count.coerceAtLeast(0)).toList()

    /** 是否为 `0 until count` 的合法排列（元素不重不漏且个数相符）。 */
    fun isValid(order: List<Int>, count: Int): Boolean {
        if (order.size != count) return false
        if (count <= 0) return true
        // 不依赖排序：既挡重复也挡越界（-1 / count 这类）
        val seen = BooleanArray(count)
        for (value in order) {
            if (value < 0 || value >= count) return false
            if (seen[value]) return false
            seen[value] = true
        }
        return true
    }

    /**
     * 归一化：非法一律回落自然顺序。
     *
     * 必须挡住坏数据——`displayOrder` 是从存档字符串读回的，截断或串位都会得到一个
     * 「不重不漏」不成立的列表，直接拿去索引会取错视频甚至越界。
     */
    fun normalize(order: List<Int>, count: Int): List<Int> =
        if (isValid(order, count)) order else natural(count)

    /**
     * 按**显示序**取身份列表，并按槽位策略剔除已删除 / 隐藏的路。
     *
     * 这是「列表行集合」与「画面路集合」的**唯一**装配口径：先 [normalize] 成合法排列，
     * 再按需剔除。`includeHidden=true` 得「视频列表」的行（含隐藏、不含删除）；
     * `false` 得画面路（不含隐藏、不含删除）。调用方不得自行 filter，避免两套判据漂移。
     */
    fun orderedIdentities(
        order: List<Int>,
        removed: Set<Int>,
        hidden: Set<Int>,
        count: Int,
        includeHidden: Boolean,
    ): List<Int> {
        val normalized = normalize(order, count)
        return if (includeHidden) {
            normalized.filter { it !in removed }
        } else {
            normalized.filter { it !in removed && it !in hidden }
        }
    }

    /**
     * 画面路的「(格子序号, 身份序号)」配对，供渲染层按 `slot+1` 编号。
     *
     * 与 [orderedIdentities] 的区别：这里剔除的是 **removed + hidden + pendingDelete**（撤销窗口内
     * 暂存删除的路也先不画），且编号是**剔除后的连续位置**（第几个可见格子就是视频几），
     * 不是原始身份序号。动作与原先散在 MainActivity 里的 `normalize→filter→mapIndexed` 完全一致，
     * 收进来是为了让「编号口径」只有一处实现、可单测。
     */
    fun numberedVisibleSlots(
        order: List<Int>,
        removed: Set<Int>,
        hidden: Set<Int>,
        pendingDelete: Set<Int>,
        count: Int,
    ): List<Pair<Int, Int>> =
        normalize(order, count)
            .filter { it !in removed && it !in hidden && it !in pendingDelete }
            .withIndex()
            .map { (slot, identity) -> slot to identity }

    /**
     * 把 [from] 位置的元素移到 [to] 位置（其余元素相对次序不变）。
     *
     * 语义是「插入到 to 位置」而不是「与 to 交换」：拖拽排序时用户看到的是让位动画，
     * 交换语义会让中间元素反向跳一格。
     */
    fun move(order: List<Int>, from: Int, to: Int): List<Int> {
        if (from == to) return order
        if (from !in order.indices || to !in order.indices) return order
        val result = order.toMutableList()
        val item = result.removeAt(from)
        result.add(to, item)
        return result
    }

    /** 身份序号 → 它在当前顺序里的显示位置（不在表内返回 [fallback]）。 */
    fun positionOf(order: List<Int>, identity: Int, fallback: Int = 0): Int =
        order.indexOf(identity).takeIf { it >= 0 } ?: fallback

    /** 显示位置 → 身份序号（越界返回 null）。 */
    fun identityAt(order: List<Int>, slot: Int): Int? = order.getOrNull(slot)

    /** 序列化：逗号分隔的身份序号；空表写空串（=自然顺序）。 */
    fun serialize(order: List<Int>): String = order.joinToString(",")

    /**
     * 反序列化：解析失败或结果非合法排列时回落空表（由调用方 [normalize] 成自然顺序）。
     *
     * 不用 `filter(String::isNotEmpty)` 之外的清洗：`"1,,0"` 这种残破串应当整体作废，
     * 而不是被「修补」成一个看似合法却与原意无关的顺序。
     */
    fun deserialize(raw: String?, count: Int): List<Int> {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return emptyList()
        val parsed = text.split(",").mapNotNull(String::toIntOrNull)
        // 解析出的个数与原文本段数不符 = 有非法段，整体作废
        if (parsed.size != text.split(",").size) return emptyList()
        return if (isValid(parsed, count)) parsed else emptyList()
    }
}
