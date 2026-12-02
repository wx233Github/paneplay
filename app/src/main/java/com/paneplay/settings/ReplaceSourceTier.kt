package com.paneplay.settings

/**
 * 「更换视频」面板的功能档位（用户 2026-11-22 要求：做成设置项、下拉选择、默认前三个）。
 *
 * 三档是**逐级叠加**的，不是互斥特性集：
 * - [BASIC] 前三个（默认）：文件名清洗 + 所属文件夹、搜索 + 排序、标出本对比里已占用的其他路；
 * - [MEDIUM] 中等收益：在 [BASIC] 之上加 分辨率/帧率、快捷筛选、空库「刷新媒体库」；
 * - [ADVANCED] 更进一步：在 [MEDIUM] 之上加 长按预览首帧、行尾「＋」添加到第一个空槽。
 *
 * 按 `name` 持久化（见 [SettingsPreferences.replaceSourceTier]），改标签不会破老存档。
 */
enum class ReplaceSourceTier(
    val label: String,
    val hint: String
) {
    BASIC(
        label = "前三个（默认）",
        hint = "文件名清洗 + 文件夹、搜索排序、标出已占用",
    ),
    MEDIUM(
        label = "中等收益",
        hint = "再加 分辨率/帧率、快捷筛选、刷新媒体库",
    ),
    ADVANCED(
        label = "更进一步",
        hint = "再加 长按预览首帧、行尾＋添加到空槽",
    );

    companion object {
        /** 缺省 = [BASIC]（用户声明「默认前三个的程度」）。 */
        fun fromStoredValue(value: String?): ReplaceSourceTier =
            entries.firstOrNull { it.name == value } ?: BASIC
    }
}
