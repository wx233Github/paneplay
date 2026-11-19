package com.guanlan.compare.feature.compare

import com.guanlan.compare.ui.glass.BottomBarStyle

/**
 * 玻璃质感的**总档**：一处选择、四处生效（工具栏 / 面板 / 滑块条 / 底栏）。
 *
 * 为什么要有这一层：这四处原本各是一枚三选一横排，同一个「毛玻璃」要改四次；
 * 更麻烦的是用户真正想要的几乎总是「全都要同一档」。总档负责这件事，
 * 逐处的差异留给「按位置覆盖」（默认关）。
 *
 * 三档的**语义**必须是各处共用的那一套（[BottomBarStyle] / `ToolbarGlassMode` /
 * `PanelGlassMode` / `SliderGlassMode` 各自只有名字不同，映射见本文件的扩展函数）；
 * 新增一档时先在这里加一项，再补四条映射，编译器会把漏掉的 `when` 分支指出来。
 */
enum class GlassLevel(val label: String) {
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

/** 总档 → 底栏观感。默认档对应 `MD3`（标准 `NavigationBar`），另两档是悬浮胶囊玻璃。 */
internal fun GlassLevel.toBottomBarStyle(): BottomBarStyle = when (this) {
    GlassLevel.DEFAULT -> BottomBarStyle.MD3
    GlassLevel.FROSTED -> BottomBarStyle.FROSTED_CAPSULE
    GlassLevel.LIQUID -> BottomBarStyle.LIQUID_CAPSULE
}

internal fun BottomBarStyle.toGlassLevel(): GlassLevel = when (this) {
    BottomBarStyle.MD3 -> GlassLevel.DEFAULT
    BottomBarStyle.FROSTED_CAPSULE -> GlassLevel.FROSTED
    BottomBarStyle.LIQUID_CAPSULE -> GlassLevel.LIQUID
}

internal fun GlassLevel.toToolbarGlassMode(): ToolbarGlassMode = when (this) {
    GlassLevel.DEFAULT -> ToolbarGlassMode.DEFAULT
    GlassLevel.FROSTED -> ToolbarGlassMode.FROSTED
    GlassLevel.LIQUID -> ToolbarGlassMode.LIQUID
}

internal fun ToolbarGlassMode.toGlassLevel(): GlassLevel = when (this) {
    ToolbarGlassMode.DEFAULT -> GlassLevel.DEFAULT
    ToolbarGlassMode.FROSTED -> GlassLevel.FROSTED
    ToolbarGlassMode.LIQUID -> GlassLevel.LIQUID
}

/** 面板的三档里「默认」叫 `OFF`（不挂采样层），语义与总档的 `DEFAULT` 一致。 */
internal fun GlassLevel.toPanelGlassMode(): PanelGlassMode = when (this) {
    GlassLevel.DEFAULT -> PanelGlassMode.OFF
    GlassLevel.FROSTED -> PanelGlassMode.FROSTED
    GlassLevel.LIQUID -> PanelGlassMode.LIQUID
}

internal fun PanelGlassMode.toGlassLevel(): GlassLevel = when (this) {
    PanelGlassMode.OFF -> GlassLevel.DEFAULT
    PanelGlassMode.FROSTED -> GlassLevel.FROSTED
    PanelGlassMode.LIQUID -> GlassLevel.LIQUID
}

internal fun GlassLevel.toSliderGlassMode(): SliderGlassMode = when (this) {
    GlassLevel.DEFAULT -> SliderGlassMode.DEFAULT
    GlassLevel.FROSTED -> SliderGlassMode.FROSTED
    GlassLevel.LIQUID -> SliderGlassMode.LIQUID
}

internal fun SliderGlassMode.toGlassLevel(): GlassLevel = when (this) {
    SliderGlassMode.DEFAULT -> GlassLevel.DEFAULT
    SliderGlassMode.FROSTED -> GlassLevel.FROSTED
    SliderGlassMode.LIQUID -> GlassLevel.LIQUID
}

/**
 * 一处玻璃外观的实际生效组合：总档 + 是否按位置覆盖。
 *
 * 抽成值对象只为让迁移规则可单测 —— 迁移逻辑藏在 `MainActivity.onCreate` 里就只能靠读代码相信。
 */
/**
 * 老存档的顶栏设置迁移成新的单开关（2026-11-15 起顶栏只认「顶栏模糊」）。
 *
 * 旧的三个键是「开关 + 档位（null = 跟随总档）+ 边界」。合成出来的旧档位不是默认档
 * （毛玻璃 / 液态）→ 新开关为开；默认档或没设过 → 关。边界档随之作废：新开关固定软边。
 */
internal fun migrateTopBarBlur(enabled: Boolean, level: GlassLevel?, total: GlassLevel): Boolean =
    enabled && (level ?: total) != GlassLevel.DEFAULT

internal data class GlassSettingsSnapshot(val level: GlassLevel, val overrideEnabled: Boolean)

/**
 * 读档时的迁移规则（第一次升级到「总档」这一版的用户会走到这里）。
 *
 * 三种输入：
 * 1. 已有 `glass_level`（这一版之后的老用户）→ 直接用它 + 存档里的覆盖开关；
 * 2. 没有新键、四个旧键**同级** → 总档 = 该级、覆盖关（用户本来就没分开调过）；
 * 3. 没有新键、四个旧键**不同级** → 总档 = 底栏那一级、覆盖**开**，四处旧值原样保留。
 *
 * 为什么 3 取底栏而不是工具栏：底栏默认档是 M3 实心、且它最显眼；取它当「总档」时，
 * 用户一眼看到的那个档位不会在打开设置页的瞬间变掉 —— 其余三处靠覆盖保持自己的值。
 */
internal fun migrateGlassLevel(
    toolbar: ToolbarGlassMode,
    panel: PanelGlassMode,
    slider: SliderGlassMode,
    bar: BottomBarStyle,
    storedLevel: String?,
    storedOverride: Boolean,
): GlassSettingsSnapshot {
    if (storedLevel != null) {
        return GlassSettingsSnapshot(GlassLevel.fromStoredValue(storedLevel), storedOverride)
    }
    val four = listOf(toolbar.toGlassLevel(), panel.toGlassLevel(), slider.toGlassLevel(), bar.toGlassLevel())
    val uniform = four.distinct().size == 1
    return if (uniform) {
        GlassSettingsSnapshot(four.first(), overrideEnabled = false)
    } else {
        GlassSettingsSnapshot(bar.toGlassLevel(), overrideEnabled = true)
    }
}
