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
 * 与静态原型 md3-prototype.css 的 7 套配色方案对应。每套只覆盖 accent 三族
 * （primary / secondary / tertiary）；surface 色阶与错误色对所有配色一致。
 * 默认紫罗兰（PURPLE），与静态稿 `:root` 主调逐值映射。
 */
enum class AppPalette(val label: String) {
    PURPLE("紫罗兰"),
    BLUE("蓝"),
    GREEN("绿"),
    ORANGE("橙"),
    ROSE("玫红"),
    INDIGO("靛青"),
    TEAL("青绿");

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
    AppPalette.INDIGO -> if (dark) PaletteAccent(
        Color(0xFFB9C3FF), Color(0xFF0B1F7A), Color(0xFF2A3C9B), Color(0xFFDEE0FF),
        Color(0xFFC2C5DD), Color(0xFF1D1B20), Color(0xFF42445A), Color(0xFFDFE1F9),
        Color(0xFFE6BAD8), Color(0xFF1D1B20), Color(0xFF5E3C55), Color(0xFFFFD8F1),
    ) else PaletteAccent(
        Color(0xFF4355B9), Color(0xFFFFFFFF), Color(0xFFDEE0FF), Color(0xFF00105C),
        Color(0xFF5B5D72), Color(0xFFFFFFFF), Color(0xFFDFE1F9), Color(0xFF181A2C),
        Color(0xFF77536D), Color(0xFFFFFFFF), Color(0xFFFFD8F1), Color(0xFF2C1225),
    )
    AppPalette.TEAL -> if (dark) PaletteAccent(
        Color(0xFF4CD9DF), Color(0xFF003739), Color(0xFF004F52), Color(0xFF6FF6FC),
        Color(0xFFB0CCCF), Color(0xFF1D1B20), Color(0xFF324C4E), Color(0xFFCCE8EA),
        Color(0xFFB0C9EB), Color(0xFF1D1B20), Color(0xFF33495F), Color(0xFFD1E4FF),
    ) else PaletteAccent(
        Color(0xFF00696E), Color(0xFFFFFFFF), Color(0xFF6FF6FC), Color(0xFF002021),
        Color(0xFF4A6365), Color(0xFFFFFFFF), Color(0xFFCCE8EA), Color(0xFF051F21),
        Color(0xFF4B607C), Color(0xFFFFFFFF), Color(0xFFD1E4FF), Color(0xFF041C35),
    )
}

/** 配色主色（swatch 与主题强调用），取自该配色的 accent.primary，跟随明暗。 */
fun AppPalette.swatchColor(dark: Boolean): Color = accent(this, dark).primary

/** 对所有配色一致的 surface 色阶 / 错误色 / 分隔线，与静态稿 `:root` 浅色逐值映射。 */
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
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF1C1B1F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1B1F),
    surfaceVariant = Color(0xFFE7E0EC),
    onSurfaceVariant = Color(0xFF49454F),
    surfaceTint = Color(0xFF6750A4),
    inverseSurface = Color(0xFF141218),
    inverseOnSurface = Color(0xFFE6E0E9),
    inversePrimary = Color(0xFFD0BCFF),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF79747E),
    outlineVariant = Color(0xFFCAC4D0),
    scrim = Color(0x6B000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE6E0E9),
    surfaceContainer = Color(0xFFF3EDF7),
    surfaceContainerHigh = Color(0xFFECE6F0),
    surfaceContainerHighest = Color(0xFFE6E0E9),
    surfaceContainerLow = Color(0xFFF7F2FA),
    surfaceContainerLowest = Color(0xFFFFFFFF),
)

/** 深色 surface 色阶 / 错误色，与静态稿 `:root[data-theme="dark"]` 逐值映射。 */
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
    background = Color(0xFF141218),
    onBackground = Color(0xFFE6E0E9),
    surface = Color(0xFF141218),
    onSurface = Color(0xFFE6E0E9),
    surfaceVariant = Color(0xFF49454F),
    onSurfaceVariant = Color(0xFFCAC4D0),
    surfaceTint = Color(0xFFD0BCFF),
    inverseSurface = Color(0xFFFFFFFF),
    inverseOnSurface = Color(0xFF1C1B1F),
    inversePrimary = Color(0xFF6750A4),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF938F99),
    outlineVariant = Color(0xFF49454F),
    scrim = Color(0xA3000000),
    surfaceBright = Color(0xFF36343B),
    surfaceDim = Color(0xFF0F0D13),
    surfaceContainer = Color(0xFF211F26),
    surfaceContainerHigh = Color(0xFF2B2930),
    surfaceContainerHighest = Color(0xFF36343B),
    surfaceContainerLow = Color(0xFF1D1B20),
    surfaceContainerLowest = Color(0xFF0F0D13),
)

/** 用指定配色构建完整 ColorScheme：surface 色阶取 base，accent 三族按 palette 覆盖。 */
fun colorSchemeFor(palette: AppPalette, dark: Boolean): ColorScheme {
    val base = if (dark) DarkSurfaceBase else LightSurfaceBase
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
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val context = LocalContext.current
        if (darkTheme) androidx.compose.material3.dynamicDarkColorScheme(context)
        else androidx.compose.material3.dynamicLightColorScheme(context)
    } else {
        colorSchemeFor(palette, darkTheme)
    }

    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
