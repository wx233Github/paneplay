package com.example.videocompare.ui.theme

/**
 * 明暗档位。参考实现 `REBEL-ROOT/omni-browser` 是 `followSystem/dark/amoled/creamy`
 * 四个互斥布尔，本项目收成单个枚举，取值与它逐一对齐（奶油只作用于浅色、纯黑只作用于深色）。
 *
 * 标签**最多两字**：5 项均分 320dp 的 284dp 内容宽，每项只有约 53dp，三字标签必被省略号截断
 * （`ChoiceBlock` 是 `maxLines = 1`）。由 `ThemeModeTest` 守这条长度约束。
 */
enum class ThemeMode(val label: String) {
    SYSTEM("跟随"),
    LIGHT("浅色"),
    CREAM("奶油"),
    DARK("深色"),
    AMOLED("AMOLED");

    companion object {
        fun fromStoredValue(value: String?): ThemeMode =
            entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

/**
 * 「是否深色」的**唯一**判定点（`SYSTEM` 要读系统、其余四档由自己决定）。
 * 业务代码🚫 不要自己写 `themeMode == DARK || themeMode == AMOLED`——多一个判定点就多一处漏改。
 */
fun ThemeMode.resolveDark(systemDark: Boolean): Boolean = when (this) {
    ThemeMode.SYSTEM -> systemDark
    ThemeMode.LIGHT, ThemeMode.CREAM -> false
    ThemeMode.DARK, ThemeMode.AMOLED -> true
}
