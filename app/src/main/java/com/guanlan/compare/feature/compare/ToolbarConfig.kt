package com.guanlan.compare.feature.compare

/**
 * 底部工具栏**可配置的功能项**（单一真源）。
 *
 * [id] 是持久化标识——**🚫 不要改**：改了老存档会认不出这项而回落默认（同 `ComparisonDisplayMode`
 * 按 `name` 存的坑）。[label] 只用于设置页与编辑器展示。
 *
 * 新增功能时：在这里加一项即可。**老存档会自动把它补进滚动区末尾**（见 [ToolbarConfig.parse]），
 * 不需要写迁移代码，也不需要动存档格式版本号。
 */
enum class ToolbarItem(val id: String, val label: String) {
    PLAY_ALL("play_all", "播放全部"),
    SCOPE("scope", "同步/异步"),
    SYNC_RESTORE("sync_restore", "同步恢复"),
    AUTO_REPLAY("auto_replay", "自动重播"),
    VOLUME("volume", "音量"),
    BRIGHTNESS("brightness", "亮度"),
    ORIENTATION("orientation", "屏幕方向"),
    CONTROL("control", "控制面板"),
    INSPECT("inspect", "检查"),
    LAYOUT("layout", "切换布局"),
    ;

    companion object {
        private val byId = entries.associateBy { it.id }

        fun fromId(id: String): ToolbarItem? = byId[id]
    }
}

/** 工具栏上的四个位置。编辑器用前三个，[HIDDEN] = 收进「可选项」。 */
enum class ToolbarZone { PINNED_LEFT, SCROLLING, PINNED_RIGHT, HIDDEN }

/**
 * 工具栏布局配置：两个固定槽 + 一条可滑动的中间区。
 *
 * 为什么固定槽是「单个可空」而不是「一个列表」：用户拍板**左右各一个**——用可空字段把
 * 「最多一个」变成类型约束，比「列表 + 上限校验」更难写错。
 *
 * 不变式（由 [normalize] 保证，构造后恒成立）：
 *  1. 任一功能**至多出现一次**（固定槽优先于滚动区）
 *  2. [pinnedLeft] 与 [pinnedRight] 不会是同一项
 *  3. 三项合计**至少留 1 个功能**（全空会让工具栏成一条摸不着头脑的空条）
 */
data class ToolbarConfig(
    val pinnedLeft: ToolbarItem?,
    val pinnedRight: ToolbarItem?,
    val scrolling: List<ToolbarItem>,
) {
    /** 当前出现在工具栏上的全部功能，按真实呈现顺序（左固定 → 滚动 → 右固定）。 */
    val present: List<ToolbarItem>
        get() = listOfNotNull(pinnedLeft) + scrolling + listOfNotNull(pinnedRight)

    /** 未出现在工具栏上的功能 = 编辑器「可选项」区的内容。 */
    val available: List<ToolbarItem>
        get() = ToolbarItem.entries.filterNot { it in present }

    fun zoneOf(item: ToolbarItem): ToolbarZone = when {
        item == pinnedLeft -> ToolbarZone.PINNED_LEFT
        item == pinnedRight -> ToolbarZone.PINNED_RIGHT
        item in scrolling -> ToolbarZone.SCROLLING
        else -> ToolbarZone.HIDDEN
    }

    // ── 编辑器操作：规则只有这一份实现，编辑器与反序列化共走 normalize ────────────

    /** 点「可选项」→ 追加到滚动区末尾（已在工具栏上的项不动，避免重复）。 */
    fun appendToScrolling(item: ToolbarItem): ToolbarConfig =
        if (item in present) this
        else normalize(pinnedLeft, pinnedRight, scrolling + item)

    /**
     * 钉到固定槽。槽位已被别人占用时**两者互换**：原固定项回到滚动区末尾
     * （用户拍板的口径——直接顶掉会让被顶的功能凭空消失）。
     */
    fun pin(item: ToolbarItem, toLeft: Boolean): ToolbarConfig {
        if (item == pinnedLeft || item == pinnedRight) return this
        val occupant = if (toLeft) pinnedLeft else pinnedRight
        val rest = scrolling - item + listOfNotNull(occupant)
        return if (toLeft) normalize(item, pinnedRight, rest) else normalize(pinnedLeft, item, rest)
    }

    /** 移出工具栏 → 回「可选项」。 */
    fun hide(item: ToolbarItem): ToolbarConfig =
        normalize(
            pinnedLeft.takeIf { it != item },
            pinnedRight.takeIf { it != item },
            scrolling - item,
        )

    /** 滚动区内拖动调序（[toIndex] 会被夹到合法区间）。 */
    fun moveInScrolling(item: ToolbarItem, toIndex: Int): ToolbarConfig {
        if (item !in scrolling) return this
        val without = scrolling - item
        val target = toIndex.coerceIn(0, without.size)
        return normalize(pinnedLeft, pinnedRight, without.toMutableList().apply { add(target, item) })
    }

    // ── 持久化 ─────────────────────────────────────────────────────────────

    /**
     * **每个功能都写出状态**（含 [ToolbarZone.HIDDEN]），而不是只写露出来的那些。
     *
     * 这是为了同时满足两件会打架的事：
     *  · 用户**故意移除**的功能：存档里有记录（`HIDDEN`）→ 重启后保持移除
     *  · 将来**新增**的功能：存档里**没有**记录 → [parse] 判定为新增，补进滚动区末尾
     * 若只写露出来的项，这两种情况在存档里长得一模一样，必然牺牲其中一个。
     */
    fun serialize(): String {
        // 写出顺序 = 真实呈现顺序（左固定 → 滚动区按用户排的顺序 → 右固定 → 隐藏项）。
        // ⚠ 滚动区必须按 [scrolling] 写出而不是按枚举顺序：否则用户的排序会在重启后被抹平。
        val ordered = buildList {
            pinnedLeft?.let { add(it to 'L') }
            scrolling.forEach { add(it to 'S') }
            pinnedRight?.let { add(it to 'R') }
            ToolbarItem.entries.filterNot { it in present }.forEach { add(it to 'H') }
        }
        return ordered.joinToString(ITEM_SEP) { (item, zone) -> "${item.id}$ZONE_SEP$zone" }
    }

    companion object {
        // 用 String 而不是 Char：joinToString 的分隔符参数类型是 CharSequence
        private const val ITEM_SEP = ","
        private const val ZONE_SEP = "="

        /** 合法位置字符。不在这四个里的（坏存档 / 手改）当没记录处理。 */
        private val ZONE_CHARS = setOf('L', 'R', 'S', 'H')

        private val SCROLLING_DEFAULT = listOf(
            ToolbarItem.SCOPE,
            ToolbarItem.SYNC_RESTORE,
            ToolbarItem.AUTO_REPLAY,
            ToolbarItem.VOLUME,
            ToolbarItem.BRIGHTNESS,
            ToolbarItem.ORIENTATION,
            ToolbarItem.CONTROL,
            ToolbarItem.INSPECT,
        )

        /** 默认 = 改造之前的写死布局：左「播放全部」/ 中间 8 项 / 右「切换布局」。 */
        val DEFAULT = ToolbarConfig(
            pinnedLeft = ToolbarItem.PLAY_ALL,
            pinnedRight = ToolbarItem.LAYOUT,
            scrolling = SCROLLING_DEFAULT,
        )

        /**
         * 反序列化。**任何异常输入都回落 [DEFAULT]，不抛异常**——工具栏是进播放页就要渲染的东西，
         * 为一条坏存档崩掉整个页面不划算。
         *
         * 容错口径：
         *  · 未知 id（老版本读到新版本写的功能）→ 丢弃
         *  · 重复 id → 只认第一次出现的位置
         *  · 存档里**没有**记录的功能 → 判定为**新增功能**，补进滚动区末尾
         *  · 空串 / 全无有效项 → 回落 [DEFAULT]
         */
        fun parse(raw: String?): ToolbarConfig {
            if (raw.isNullOrBlank()) return DEFAULT

            // 按**字符串出现顺序**收集：滚动区的顺序就是用户排的顺序，不能按枚举顺序重建
            val ordered = mutableListOf<Pair<ToolbarItem, Char>>()
            raw.split(ITEM_SEP).forEach { entry ->
                val parts = entry.split(ZONE_SEP)
                if (parts.size != 2) return@forEach
                val item = ToolbarItem.fromId(parts[0].trim()) ?: return@forEach
                if (ordered.any { it.first == item }) return@forEach   // 重复 → 认第一次
                val zone = parts[1].trim().singleOrNull() ?: return@forEach
                if (zone !in ZONE_CHARS) return@forEach                // 非法位置字符 → 当没记录
                ordered += item to zone
            }
            if (ordered.isEmpty()) return DEFAULT

            // 存档里没记录 = 新增功能（不是「用户隐藏的」，隐藏的会写成 H）→ 补进滚动区末尾
            val recorded = ordered.map { it.first }.toSet()
            val newcomers = ToolbarItem.entries.filterNot { it in recorded }

            val scrolling = ordered.filter { it.second == 'S' }.map { it.first } + newcomers
            val left = ordered.firstOrNull { it.second == 'L' }?.first
            val right = ordered.firstOrNull { it.second == 'R' }?.first

            return normalize(left, right, scrolling)
        }

        /**
         * 归一化到三项不变式。编辑器与反序列化都走这里——**规则只有一份实现**，
         * 免得编辑器能做出反序列化认不得的状态。
         */
        fun normalize(
            pinnedLeft: ToolbarItem?,
            pinnedRight: ToolbarItem?,
            scrolling: List<ToolbarItem>,
        ): ToolbarConfig {
            val left = pinnedLeft
            val right = pinnedRight?.takeIf { it != left }   // 同时钉两边 → 保左边

            val seen = mutableSetOf<ToolbarItem>()
            left?.let { seen += it }
            right?.let { seen += it }
            val kept = scrolling.filter { seen.add(it) }     // 去重且保序

            val config = ToolbarConfig(left, right, kept)
            // 全空 → 回落默认：工具栏必须至少有一个能按的东西
            return if (config.present.isEmpty()) DEFAULT else config
        }
    }
}
