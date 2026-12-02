package com.paneplay.ui.glass

// 玻璃观感三档枚举的统一归属。原定义散在 feature/compare（LiquidGlass.kt / GlassLevel.kt），
// 迁到 ui.glass 后 ui 基础层不再反向依赖 feature 层；数值扩展与渲染件仍在原处。

enum class ToolbarGlassMode(
    /** 设置页显示名。 */
    val label: String,
) {
    /** 不透明外壳（现状）。**不挂录制层**，零额外开销。 */
    DEFAULT("默认"),

    /** 毛玻璃：只模糊、**不折射**（`lens` 不参与）。 */
    FROSTED("毛玻璃"),

    /** 液态玻璃：边缘真折射 + 高光。 */
    LIQUID("液态玻璃"),
    ;

    /** 该档是否需要「采样 + 绘制玻璃」。默认档为 false ⇒ 连录制层都不挂。 */
    val isGlass: Boolean get() = this != DEFAULT

    companion object {
        /** 存档读回：未知/缺失一律回落默认档（旧存档没有这个键，或存的是旧布尔键）。 */
        fun fromStoredValue(value: String?): ToolbarGlassMode =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}

enum class PanelGlassMode(
    val label: String
) {
    /** 默认：不挂录制层、不画玻璃，零开销。**缺省值**（档名与工具栏统一，用户 2026-09-26 要求）。 */
    OFF("默认"),

    /** 毛玻璃：只模糊、**不折射**（同工具栏 `FROSTED` 语义）。 */
    FROSTED("毛玻璃"),

    /** 液态玻璃：边缘真折射 + 轻模糊 + 高光（同工具栏 `LIQUID` 语义）。 */
    LIQUID("液态玻璃"),
    ;

    /** 该档是否需要「采样 + 绘制玻璃」。默认档为 false ⇒ 连录制层都不挂。 */
    val isGlass: Boolean get() = this != OFF

    companion object {
        /** 存档读回：未知/缺失一律回落 [OFF]（旧存档没有这个键）。
         *
         * 旧值 `FOLLOW_TOOLBAR`（2026-09-26 当天曾发布过）不再认识 ⇒ 静默回落 `OFF`，
         * 不迁移到具体档位：迁移就等于帮用户做了「面板用哪个档」的选择。
         */
        fun fromStoredValue(value: String?): PanelGlassMode =
            entries.firstOrNull { it.name == value } ?: OFF
    }
}

enum class SliderGlassMode(
    val label: String
) {
    /** 近实色底（现状 alpha 0.88）。**不挂录制层**，零额外开销。 */
    DEFAULT("默认"),

    /** 毛玻璃：只模糊、**不折射**。 */
    FROSTED("毛玻璃"),

    /** 液态玻璃：四边真折射 + 轻模糊 + 高光（滑块条四周都是视频，四条边都能折射）。 */
    LIQUID("液态玻璃"),
    ;

    /** 该档是否需要「采样 + 绘制玻璃」。默认档为 false ⇒ 连录制层都不挂。 */
    val isGlass: Boolean get() = this != DEFAULT

    companion object {
        /** 存档读回：未知/缺失一律回落默认档（旧存档没有这个键）。 */
        fun fromStoredValue(value: String?): SliderGlassMode =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}

enum class GlassLevel(
    val label: String
) {
    /** 默认：不挂玻璃（工具栏/滑块条/底栏走 M3 实心，面板连采样层都不挂）。 */
    DEFAULT("默认"),

    /** 毛玻璃：只模糊、不折射。 */
    FROSTED("毛玻璃"),

    /** 液态玻璃：边缘真折射 + 轻模糊 + 高光。 */
    LIQUID("液态玻璃"),
    ;

    companion object {
        /**
         * 存档读回：未知 / 缺失一律回落 [DEFAULT]（旧存档没有 `glass_level` 这个键，
         * 由宿主按四个旧键迁移，见 `MainActivity`）。
         */
        fun fromStoredValue(raw: String?): GlassLevel = entries.firstOrNull { it.name == raw } ?: DEFAULT
    }
}
