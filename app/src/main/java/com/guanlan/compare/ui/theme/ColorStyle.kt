package com.guanlan.compare.ui.theme

import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec

/**
 * 色彩风格：整套配色的**生成算法**（Material 的 `PaletteStyle`）。
 *
 * **为什么放 8 种而不是全部**（2026-09-25 二次调整，原为全集 9 种）：
 * 界面形态是**横排可滚动胶囊**，选项由用户一眼扫过自己挑，所以取舍标准是
 * 「**摆出来是否看得出区别**」，不是「上游有几项」。
 * 实测（80 组合 × 28 色位逐位比对）`Fidelity` 与 `Content` 的差异**只落在 `tertiary` 族**
 * （浅色档 3 项：`tertiary`/`tertiaryContainer`/`onTertiaryContainer`；深色档 4 项，多一个
 * `onTertiary`），其余 24 个色位逐位相同；而本项目 `tertiary` 只用 1 处（对比页一个圆点）、
 * `tertiaryContainer` 用 0 处 → 摆两个胶囊等于两个点了没反应的选项。故**删 `Content`、留 `Fidelity`**
 * （参考实现 NeriPlayer 同样只放 `Fidelity`）。🚫 不要因为「上游还有 Content」就补回来。
 *
 * ⚠ 其余实测事实（**不是**实现缺陷，是 material-kolor 的既有行为）：
 * 6 种彩色风格的 `primary`/`primaryContainer` 生成结果**逐位相同**（紫种子下都
 * `#6750A4` / `#E9DDFF`），差异只落在 `secondary`/`tertiary`；真正拉开主色的只有
 * `Monochrome`（主色变黑，ΔE 65）、`Fidelity`（ΔE 10）。
 * 所以「点了大部分风格主色不变」是**预期行为**——改横排胶囊正是为了让它一眼可比，
 * 而不是假装差异很大。🚫 不要为此改生成算法：那是 material-kolor 的规范实现，
 * 两个参考实现（FolkPatch、NeriPlayer）都照原样使用。
 *
 * 旧的否决记录在 `docs/plans/2026-09-19-theme-color-style.md` §二，那是 material-kolor
 * `2.0.0` 时代（无 `ColorSpec`）的结论，现已被重测取代。
 */
enum class ColorStyle(
    val label: String,
    val hint: String,
    internal val paletteStyle: PaletteStyle,
) {
    // 🚫 标签不要叫「默认」：设置页「工具栏观感」已有一个「默认」，
    // 同屏两个「默认」在字面上无法区分（窄屏大字阶测试实测撞名）。
    TONAL_SPOT("标准", "官方默认观感，柔和均衡", PaletteStyle.TonalSpot),
    VIBRANT("鲜明", "高饱和，强调色更抢眼", PaletteStyle.Vibrant),
    EXPRESSIVE("表现", "色彩更放得开，个性更强", PaletteStyle.Expressive),
    FIDELITY("还原", "更贴近所选色调本身", PaletteStyle.Fidelity),
    NEUTRAL("中性", "克制的灰调，几乎不带彩", PaletteStyle.Neutral),
    RAINBOW("彩虹", "多色相并列，层次更丰富", PaletteStyle.Rainbow),
    FRUIT_SALAD("果盘", "活泼的多色搭配", PaletteStyle.FruitSalad),
    MONOCHROME("单色", "只留明暗层次，无彩色", PaletteStyle.Monochrome);

    companion object {
        /** 存储值非法（老存档、改名、手改偏好）时的回落项。 */
        val DEFAULT = TONAL_SPOT

        fun fromStoredValue(value: String?): ColorStyle =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}

/**
 * 色彩空间：Material 动态配色的**规范版本**（`ColorSpec.SpecVersion`）。
 *
 * ⚠ 类型名**不叫** `ColorSpace`：那是 `androidx.compose.ui.graphics.ColorSpace`（显示色彩空间，
 * 与本项无关），同名会让业务代码误 `import`。
 *
 * 实测（`3-a`）两版差异**很大很明显**——同种子下 `TonalSpot` 浅色 `primaryContainer`
 * 从 `#E9DDFF`（2021）变为 `#BBA2FD`（2025）。这是三项新功能里效果最扎实的一项。
 *
 * 该参数**同时作用于色彩风格的生成**（`style` 与 `specVersion` 是生成函数的两个入参），
 * 即用户确认的 `3-b`。莫奈取色开启时它**仍然生效**（见 `VideoCompareTheme`）。
 */
enum class ColorSpecVersion(
    val label: String,
    val hint: String,
    internal val specVersion: ColorSpec.SpecVersion,
) {
    SPEC_2021("2021", "经典规范，观感稳定", ColorSpec.SpecVersion.SPEC_2021),
    SPEC_2025("2025", "新版规范，色彩更鲜明", ColorSpec.SpecVersion.SPEC_2025);

    companion object {
        val DEFAULT = SPEC_2021

        fun fromStoredValue(value: String?): ColorSpecVersion =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}
