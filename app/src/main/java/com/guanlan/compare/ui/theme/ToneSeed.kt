package com.guanlan.compare.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme

/**
 * 色调（= 种子色）。**这是全站配色的唯一来源**：整套主题的强调色由它生成，
 * 不再手写一份 hex 表（旧 `AppPalette` 已删）。
 *
 * **为什么用种子色而不是手写色板**：手写只能给出「主色 + 容器色」这一小组，
 * 而 Material 的颜色系统需要的是同一色相下的一整条明度阶梯（`primary` / `onPrimary` /
 * `primaryContainer` / `onPrimaryContainer` 等，且明暗两套）。种子色 + HCT 生成能给出
 * **保证对比度**的全套，用户自选任意色也不会出现「白字压浅底」这类不可读组合。
 *
 * **🚫 不要改回 PaletteStyle 风格选择**：实测（`docs/plans/2026-09-19-theme-color-style.md` §二）
 * TonalSpot/Neutral/Vibrant/Expressive/Rainbow/FruitSalad 六种风格的 `primary` 与
 * `primaryContainer` **逐位相同**，差异只落在 `secondary`/`tertiary`，
 * 而本项目几乎不用这两个色——做成控件等于「点了没反应」。
 * 所以生成固定走 [PaletteStyle.TonalSpot]（= Android 官方默认观感）。
 *
 * 取值是**种子**不是最终色：屏幕上的主色由生成器在该色相下取标准明度档
 * （浅色约 tone 40、深色约 tone 80）。例如种子里「黄」显示出来是 `#795900`。
 */
enum class ToneSeed(val label: String, val hex: Long) {
    PURPLE("紫", 0xFF6750A4),
    BLUE("蓝", 0xFF0061A4),
    TEAL("青绿", 0xFF00897B),
    GREEN("绿", 0xFF146C2E),
    YELLOW("黄", 0xFFFBC02D),
    ORANGE("橙", 0xFF8B5000),
    ROSE("玫红", 0xFF984061),
    MAGENTA("洋红", 0xFFC425A8);

    companion object {
        /** 存储值非法（老存档、改名、手改偏好）时的回落项——🚫 不要改成抛异常。 */
        val DEFAULT = PURPLE

        fun fromStoredValue(value: String?): ToneSeed =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}

/** 生成用风格：固定 TonalSpot（官方 Android 默认观感）。理由见 [ToneSeed] 注释。 */
private val GenerationStyle = PaletteStyle.TonalSpot

/**
 * 本项目的**唯一取色点**：种子色 + 明暗档 → 整套 `ColorScheme`。
 *
 * 结构是「**项目自有中性色阶 + 生成式强调色**」两段拼起来，不是整套交给生成器：
 * - 四套中性 base（浅色 / 奶油 / 深色 / AMOLED 纯黑）继续由 [surfaceBase] 掌控——
 *   它们的层级关系是本项目被真机报障一个个修出来的（AMOLED 卡靠边框辨形、`outline` 与
 *   `highest` 必须拉开、`surface == background` 防顶栏色带），整套交给生成器会全部失效。
 * - 生成器只提供强调色三族（primary / secondary / tertiary 及其 on / container）。
 *
 * 奶油档与 AMOLED 档的明暗**只由档位决定**（奶油=浅色、AMOLED=深色），与 `SYSTEM` 跟随系统
 * 区分开——这是 [ThemeMode.resolveDark] 的既有语义，这里照用不另判。
 *
 * ⚠ 纯函数、不做动画：配色过渡交给 `VideoCompareTheme`，这里保持能被普通 JVM 单测直接断言
 * （`ThemeSurfaceVariantTest` 就是这么测的）。
 */
fun colorSchemeFor(seed: Color, themeMode: ThemeMode, systemDark: Boolean): ColorScheme {
    val dark = themeMode.resolveDark(systemDark)
    val base = surfaceBase(themeMode, dark)
    val accent = dynamicColorScheme(primary = seed, isDark = dark, isAmoled = false, style = GenerationStyle)
    return base.copy(
        primary = accent.primary,
        onPrimary = accent.onPrimary,
        primaryContainer = accent.primaryContainer,
        onPrimaryContainer = accent.onPrimaryContainer,
        secondary = accent.secondary,
        onSecondary = accent.onSecondary,
        secondaryContainer = accent.secondaryContainer,
        onSecondaryContainer = accent.onSecondaryContainer,
        tertiary = accent.tertiary,
        onTertiary = accent.onTertiary,
        tertiaryContainer = accent.tertiaryContainer,
        onTertiaryContainer = accent.onTertiaryContainer,
        surfaceTint = accent.primary,
    )
}

/** 种子色（补上不透明的 alpha 通道）→ 生成器的入参颜色。 */
fun ToneSeed.seedColor(): Color = Color(0xFF000000L or hex)

/**
 * 用户在自定义色板里挑的任意色（`0xRRGGBB`）→ 生成器的入参颜色。
 * 🚫 不要让它在组合期抛异常：非法输入按 [ToneSeed.DEFAULT] 处理（老存档/坏值兜底）。
 */
fun customSeedColor(argb: Int?): Color =
    if (argb == null) ToneSeed.DEFAULT.seedColor() else Color(0xFF000000L or (argb.toLong() and 0xFFFFFF))

/** 种子色在指定明暗档下的**实际主色**（色点行显示用：用户选的是种子，屏幕上生效的是这个）。 */
fun ToneSeed.primaryColor(dark: Boolean): Color = primaryColorFor(seedColor(), dark)

/** 任意种子色在指定明暗档下的实际主色（自定义色点用）。 */
fun primaryColorFor(seed: Color, dark: Boolean): Color =
    dynamicColorScheme(primary = seed, isDark = dark, isAmoled = false, style = GenerationStyle).primary
