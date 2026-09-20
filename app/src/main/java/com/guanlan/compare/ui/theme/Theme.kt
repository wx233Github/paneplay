package com.guanlan.compare.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/**
 * 中性色阶来自参考实现 `REBEL-ROOT/omni-browser`（`OmniColors.kt`），四套 base 共用同一
 * 结构：浅色 `#F8F9FA` 底 / 奶油 `#FAF8F5` 底 / 深色 `#131314` 底 / AMOLED 纯黑底。
 *
 * ⚠ 四套 base 的**层级关系必须逐套自洽**：本项目大量卡片是 `surfaceContainerLowest`（体面）
 * + `outlineVariant`（边框）的组合，AMOLED 下体面与页面底同为纯黑，卡片只剩边框可辨——
 * 所以 AMOLED 的 `outlineVariant` 取 `#2A2A2A`（omni 的 `AmoledBorder`），🚫 不要照搬
 * 「outlineVariant 比 outline 暗」的常规关系，那在纯黑上等于没有边框。
 *
 * ⚠ 另一条同样要逐套自洽的：`surfaceContainerHigh` 是「压在页面底上的卡片」（设置页分段、
 * 工具条胶囊），必须与 `background` 拉开可感知的亮度差。omni 原值是 `#F8F9FA` 页 / `#F1F3F4`
 * 卡（差 7/255），它那张卡在本项目里等于看不见——所以浅色与奶油两套的高段色阶做了拉伸
 * （差 ≥16/255，与旧紫调色阶的 19/255 同量级）。判据见 `ThemeSurfaceVariantTest`。
 */
private val LightSurfaceBase: ColorScheme = lightColorScheme(
    primary = Color(0xFF6750A4),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE9DDFF),
    onPrimaryContainer = Color(0xFF241461),
    secondary = Color(0xFF625B71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE8DEF8),
    onSecondaryContainer = Color(0xFF1E192B),
    tertiary = Color(0xFF7D5260),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD8E4),
    onTertiaryContainer = Color(0xFF31101D),
    background = Color(0xFFF8F9FA),
    onBackground = Color(0xFF202124),
    surface = Color(0xFFF8F9FA),
    onSurface = Color(0xFF202124),
    surfaceVariant = Color(0xFFE1E3E6),
    // 原 #5F6368 对 surfaceContainerHighest / surfaceDim(#DADCE0) 只有 4.41:1，
    // 低于 WCAG 正文门槛 4.5；沿明度轴压到刚好达标（色相/饱和不变）。
    onSurfaceVariant = Color(0xFF5D6166),
    surfaceTint = Color(0xFF6750A4),
    inverseSurface = Color(0xFF202124),
    inverseOnSurface = Color(0xFFF1F3F4),
    inversePrimary = Color(0xFFD0BCFF),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    // 描边色是**控件外形**的唯一来源（`Switch` 关态的track/thumb 描边、`DropdownMenu` 外框都取它），
    // 所以它必须比最高一档容器色明显更暗。omni 原值 `#DADCE0` 与 `surfaceContainerHighest`
    // 撞成同一个值（亮度差 0/255）——本项目实测后果是「关态开关整个看不见」，🚫 不得再取同值。
    // 原 #B6BABF 对容器只有 1.42:1。outline 是 Switch 关态描边与输入框外框的
    // 唯一来源，属「识别控件所必需」的图形，WCAG 1.4.11 要求 3:1。
    outline = Color(0xFF7A7D80),
    outlineVariant = Color(0xFFD6D9DC),
    scrim = Color(0x6B000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFDADCE0),
    surfaceContainer = Color(0xFFF8F9FA),
    surfaceContainerHigh = Color(0xFFE8EAED),
    surfaceContainerHighest = Color(0xFFDADCE0),
    surfaceContainerLow = Color(0xFFFCFDFE),
    surfaceContainerLowest = Color(0xFFFFFFFF),
)

/** 奶油色（omni `isCreamy`）：暖白底，只作用于浅色分支。 */
private val CreamSurfaceBase: ColorScheme = LightSurfaceBase.copy(
    background = Color(0xFFFAF8F5),
    onBackground = Color(0xFF202124),
    surface = Color(0xFFFAF8F5),
    onSurface = Color(0xFF202124),
    surfaceVariant = Color(0xFFE0D9CE),
    // 奶油容器更暖更深，同一个 #5F6368 只有 4.16:1，单独再压一档。
    onSurfaceVariant = Color(0xFF595D62),
    inverseSurface = Color(0xFF202124),
    inverseOnSurface = Color(0xFFF3EFE9),
    outline = Color(0xFF81756B),
    outlineVariant = Color(0xFFDFD8CE),
    surfaceBright = Color(0xFFFDFCFA),
    surfaceDim = Color(0xFFDFD8CB),
    surfaceContainer = Color(0xFFFAF8F5),
    surfaceContainerHigh = Color(0xFFEAE4DA),
    surfaceContainerHighest = Color(0xFFDDD5C9),
    surfaceContainerLow = Color(0xFFFCFAF7),
    surfaceContainerLowest = Color(0xFFFDFCFA),
)

private val DarkSurfaceBase: ColorScheme = darkColorScheme(
    primary = Color(0xFFD0BCFF),
    onPrimary = Color(0xFF381E72),
    primaryContainer = Color(0xFF4F378B),
    onPrimaryContainer = Color(0xFFE9DDFF),
    secondary = Color(0xFFCCC2DC),
    onSecondary = Color(0xFF332D41),
    secondaryContainer = Color(0xFF4A4458),
    onSecondaryContainer = Color(0xFFE8DEF8),
    tertiary = Color(0xFFEFB8C8),
    onTertiary = Color(0xFF442C39),
    tertiaryContainer = Color(0xFF633B48),
    onTertiaryContainer = Color(0xFFFFD8E4),
    background = Color(0xFF131314),
    onBackground = Color(0xFFE3E3E3),
    surface = Color(0xFF131314),
    onSurface = Color(0xFFE3E3E3),
    surfaceVariant = Color(0xFF3C4043),
    onSurfaceVariant = Color(0xFF9AA0A6),
    surfaceTint = Color(0xFFD0BCFF),
    inverseSurface = Color(0xFFE3E3E3),
    inverseOnSurface = Color(0xFF202124),
    inversePrimary = Color(0xFF6750A4),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    // 深色下原 #3F4346 对容器只有 1.30:1（近黑描边在深底上几乎不可见）。
    outline = Color(0xFF747C81),
    outlineVariant = Color(0xFF3A3D40),
    scrim = Color(0xA3000000),
    surfaceBright = Color(0xFF3C4043),
    surfaceDim = Color(0xFF0E0E0F),
    surfaceContainer = Color(0xFF1E1E1E),
    surfaceContainerHigh = Color(0xFF28292A),
    surfaceContainerHighest = Color(0xFF303134),
    surfaceContainerLow = Color(0xFF161617),
    surfaceContainerLowest = Color(0xFF101011),
)

/** AMOLED（omni `isAmoled`）：纯黑底，只作用于深色分支。 */
private val AmoledSurfaceBase: ColorScheme = DarkSurfaceBase.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceVariant = Color(0xFF242424),
    outline = Color(0xFF676767),
    outlineVariant = Color(0xFF2A2A2A),
    surfaceBright = Color(0xFF282828),
    surfaceDim = Color(0xFF000000),
    surfaceContainer = Color(0xFF0A0A0A),
    surfaceContainerHigh = Color(0xFF141414),
    surfaceContainerHighest = Color(0xFF1C1C1C),
    surfaceContainerLow = Color(0xFF050505),
    surfaceContainerLowest = Color(0xFF000000),
)

/** 按明暗档位选中性色 base。**这是中性色阶的唯一出处**，生成式配色只覆盖强调色（见 `ToneSeed.kt`）。 */
internal fun surfaceBase(themeMode: ThemeMode, dark: Boolean): ColorScheme = when (themeMode) {
    ThemeMode.CREAM -> CreamSurfaceBase
    ThemeMode.AMOLED -> AmoledSurfaceBase
    ThemeMode.LIGHT -> LightSurfaceBase
    ThemeMode.DARK -> DarkSurfaceBase
    ThemeMode.SYSTEM -> if (dark) DarkSurfaceBase else LightSurfaceBase
}

/** 统一形状比例：small 8 / medium 12 / large 16 / extraLarge 24。 */
private val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun VideoCompareTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    toneSeed: ToneSeed = ToneSeed.DEFAULT,
    /** 非 null 时用这个自定义色当种子（仍然只影响强调色，中性色由 [themeMode] 决定）。 */
    customSeed: Int? = null,
    content: @Composable () -> Unit,
) {
    // 全站唯一取色点：业务代码🚫 不要自己推导明暗（见 ThemeMode.resolveDark 注释）
    val colors = colorSchemeFor(
        seed = if (customSeed == null) toneSeed.seedColor() else customSeedColor(customSeed),
        themeMode = themeMode,
        systemDark = isSystemInDarkTheme(),
    )

    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
