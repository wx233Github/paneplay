package com.example.videocompare.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/**
 * 强调色方案。每套只覆盖 accent 三族（primary / secondary / tertiary）；
 * surface 中性色阶与错误色对所有配色一致（见文件下部的四套 SurfaceBase）。
 */
enum class AppPalette(val label: String) {
    PURPLE("紫罗兰"),
    BLUE("蓝"),
    GREEN("绿"),
    ORANGE("橙"),
    ROSE("玫红");

    companion object {
        fun fromStoredValue(value: String?): AppPalette =
            entries.firstOrNull { it.name == value } ?: PURPLE
    }
}

/** 单一配色的 accent 三元组（含 on / container），与静态稿 palette token 对应。 */
private data class PaletteAccent(
    val primary: Color, val onPrimary: Color, val primaryContainer: Color, val onPrimaryContainer: Color,
    val secondary: Color, val onSecondary: Color, val secondaryContainer: Color, val onSecondaryContainer: Color,
    val tertiary: Color, val onTertiary: Color, val tertiaryContainer: Color, val onTertiaryContainer: Color,
)

private fun accent(palette: AppPalette, dark: Boolean): PaletteAccent = when (palette) {
    AppPalette.PURPLE -> if (dark) PaletteAccent(
        Color(0xFFD0BCFF), Color(0xFF381E72), Color(0xFF4F378B), Color(0xFFE9DDFF),
        Color(0xFFCCC2DC), Color(0xFF332D41), Color(0xFF4A4458), Color(0xFFE8DEF8),
        Color(0xFFEFB8C8), Color(0xFF442C39), Color(0xFF633B48), Color(0xFFFFD8E4),
    ) else PaletteAccent(
        Color(0xFF6750A4), Color(0xFFFFFFFF), Color(0xFFE9DDFF), Color(0xFF241461),
        Color(0xFF625B71), Color(0xFFFFFFFF), Color(0xFFE8DEF8), Color(0xFF1E192B),
        Color(0xFF7D5260), Color(0xFFFFFFFF), Color(0xFFFFD8E4), Color(0xFF31101D),
    )
    AppPalette.BLUE -> if (dark) PaletteAccent(
        Color(0xFFA2C9FF), Color(0xFF003259), Color(0xFF004A7D), Color(0xFFCFE5FF),
        Color(0xFFBBC7DB), Color(0xFF1D1B20), Color(0xFF3B4758), Color(0xFFD7E3F8),
        Color(0xFFE6BFFF), Color(0xFF1D1B20), Color(0xFF52305E), Color(0xFFF3DBFF),
    ) else PaletteAccent(
        Color(0xFF0061A4), Color(0xFFFFFFFF), Color(0xFFCFE5FF), Color(0xFF001D35),
        Color(0xFF535F70), Color(0xFFFFFFFF), Color(0xFFD7E3F8), Color(0xFF101C2B),
        Color(0xFF6B5778), Color(0xFFFFFFFF), Color(0xFFF3DBFF), Color(0xFF25132F),
    )
    AppPalette.GREEN -> if (dark) PaletteAccent(
        Color(0xFF87D695), Color(0xFF003912), Color(0xFF00531C), Color(0xFFA2F2B1),
        Color(0xFFB7CCB9), Color(0xFF1D1B20), Color(0xFF384B3A), Color(0xFFD3E8D4),
        Color(0xFFA0CFD3), Color(0xFF1D1B20), Color(0xFF1F4C51), Color(0xFFBCEBEF),
    ) else PaletteAccent(
        Color(0xFF146C2E), Color(0xFFFFFFFF), Color(0xFFA2F2B1), Color(0xFF002106),
        Color(0xFF506352), Color(0xFFFFFFFF), Color(0xFFD3E8D4), Color(0xFF0E1F10),
        Color(0xFF38656A), Color(0xFFFFFFFF), Color(0xFFBCEBEF), Color(0xFF002022),
    )
    AppPalette.ORANGE -> if (dark) PaletteAccent(
        Color(0xFFFFB878), Color(0xFF4A2800), Color(0xFF693C00), Color(0xFFFFDCBE),
        Color(0xFFD9C1A4), Color(0xFF1D1B20), Color(0xFF59412A), Color(0xFFF8DDC0),
        Color(0xFFC6CB90), Color(0xFF1D1B20), Color(0xFF444B1B), Color(0xFFE3E7B0),
    ) else PaletteAccent(
        Color(0xFF8B5000), Color(0xFFFFFFFF), Color(0xFFFFDCBE), Color(0xFF2D1600),
        Color(0xFF725A40), Color(0xFFFFFFFF), Color(0xFFF8DDC0), Color(0xFF29170A),
        Color(0xFF5E6236), Color(0xFFFFFFFF), Color(0xFFE3E7B0), Color(0xFF1A1D00),
    )
    AppPalette.ROSE -> if (dark) PaletteAccent(
        Color(0xFFFFB0C8), Color(0xFF5E1133), Color(0xFF7A294B), Color(0xFFFFD9E2),
        Color(0xFFDDBDC7), Color(0xFF1D1B20), Color(0xFF5B3F48), Color(0xFFFFD9E2),
        Color(0xFFEEC07F), Color(0xFF1D1B20), Color(0xFF603D1B), Color(0xFFFFDCBD),
    ) else PaletteAccent(
        Color(0xFF984061), Color(0xFFFFFFFF), Color(0xFFFFD9E2), Color(0xFF3E001D),
        Color(0xFF74565F), Color(0xFFFFFFFF), Color(0xFFFFD9E2), Color(0xFF2B151C),
        Color(0xFF7C5635), Color(0xFFFFFFFF), Color(0xFFFFDCBD), Color(0xFF2C1600),
    )
}

/** 配色主色（swatch 与主题强调用），取自该配色的 accent.primary，跟随明暗。 */
fun AppPalette.swatchColor(dark: Boolean): Color = accent(this, dark).primary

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
    onSurfaceVariant = Color(0xFF5F6368),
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
    outline = Color(0xFFB6BABF),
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
    onSurfaceVariant = Color(0xFF5F6368),
    inverseSurface = Color(0xFF202124),
    inverseOnSurface = Color(0xFFF3EFE9),
    outline = Color(0xFFC0AFA0),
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
    outline = Color(0xFF3F4346),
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
    outline = Color(0xFF3F3F3F),
    outlineVariant = Color(0xFF2A2A2A),
    surfaceBright = Color(0xFF282828),
    surfaceDim = Color(0xFF000000),
    surfaceContainer = Color(0xFF0A0A0A),
    surfaceContainerHigh = Color(0xFF141414),
    surfaceContainerHighest = Color(0xFF1C1C1C),
    surfaceContainerLow = Color(0xFF050505),
    surfaceContainerLowest = Color(0xFF000000),
)

/** 用指定档位与配色构建完整 ColorScheme：base 按档位选，accent 三族按 palette 覆盖。 */
fun colorSchemeFor(palette: AppPalette, themeMode: ThemeMode, systemDark: Boolean): ColorScheme {
    val dark = themeMode.resolveDark(systemDark)
    val base = when (themeMode) {
        ThemeMode.CREAM -> CreamSurfaceBase
        ThemeMode.AMOLED -> AmoledSurfaceBase
        else -> if (dark) DarkSurfaceBase else LightSurfaceBase
    }
    val a = accent(palette, dark)
    return base.copy(
        primary = a.primary, onPrimary = a.onPrimary,
        primaryContainer = a.primaryContainer, onPrimaryContainer = a.onPrimaryContainer,
        secondary = a.secondary, onSecondary = a.onSecondary,
        secondaryContainer = a.secondaryContainer, onSecondaryContainer = a.onSecondaryContainer,
        tertiary = a.tertiary, onTertiary = a.onTertiary,
        tertiaryContainer = a.tertiaryContainer, onTertiaryContainer = a.onTertiaryContainer,
        surfaceTint = a.primary,
    )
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
    palette: AppPalette = AppPalette.PURPLE,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme = themeMode.resolveDark(isSystemInDarkTheme())
    val colors = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val context = LocalContext.current
        if (darkTheme) androidx.compose.material3.dynamicDarkColorScheme(context)
        else androidx.compose.material3.dynamicLightColorScheme(context)
    } else {
        // 全站唯一取色点：业务代码🚫 不要自己推导明暗（见 ThemeMode.resolveDark 注释）
        colorSchemeFor(palette, themeMode, isSystemInDarkTheme())
    }

    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
