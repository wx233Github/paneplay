package com.guanlan.compare.feature.home

import com.guanlan.compare.media.library.LibraryVideo

/**
 * 目录**白名单 / 黑名单**的纯逻辑 —— 「显示范围」与「管理文件夹」两个设置的共同底座。
 *
 * ## 语义：是过滤，不是"不扫描"
 * 本库的主源是**系统 MediaStore**（系统级索引，我们控制不了），所以「只扫描 X」对我们无效。
 * 两个设置都只能做成**显示层过滤**：查询照旧，出去之前按目录裁一遍。
 * 界面文案必须与此一致（叫「显示范围」，不叫「扫描目录」），否则用户会问
 * 「我明明限制了范围，为什么别的目录还查到了」。
 *
 * ## 为什么按路径前缀匹配
 * `LibraryVideo.folderPath` 是卷根相对路径，`A/B` 天然是 `A` 的子目录，前缀比对就够了，
 * 不需要另建一套目录 id。边界必须落在**路径分隔符**上（`A/B` 不该被 `A/B2` 命中）。
 */
internal object LibraryScope {

    /** [folderPath] 是否落在 [target] 目录**自身或其子孙**里。 */
    fun matches(folderPath: String, target: String): Boolean =
        folderPath == target || folderPath.startsWith("$target/")

    /**
     * 按白/黑名单裁一遍。
     *
     * - 黑名单先判：一个目录既在白名单里又被排除时，**排除优先**（排除是用户更明确的意图）；
     * - 白名单为空 = 不限制（默认），而不是"什么都不显示" —— 否则首次进入会看到空列表。
     */
    fun filter(
        videos: List<LibraryVideo>,
        included: Set<String>,
        excluded: Set<String>,
    ): List<LibraryVideo> = videos.filter { video ->
        when {
            excluded.any { matches(video.folderPath, it) } -> false
            included.isEmpty() -> true
            else -> included.any { matches(video.folderPath, it) }
        }
    }

    /**
     * 编码成换行分隔的串。
     *
     * 用换行而不是逗号：目录名里可以有逗号，有换行的则不可能（文件系统不允许）。
     * 排序后编码是为了「同一集合写出同一字符串」，便于比对与门断言。
     */
    fun encode(paths: Set<String>): String = paths.sorted().joinToString("\n")

    fun decode(raw: String?): Set<String> =
        raw?.split('\n')?.filter { it.isNotEmpty() }?.toSet().orEmpty()
}
