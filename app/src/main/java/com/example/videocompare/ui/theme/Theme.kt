package com.example.videocompare.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** 白色主题亮色色板：纯白底 + 极浅灰层次 + 清新绿强调 + 琥珀辅助 */
private val LightColors = lightColorScheme(
    primary = Color(0xFF1B7A4B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB8F0CD),
    onPrimaryContainer = Color(0xFF00391F),
    secondary = Color(0xFF5D6B63),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE4F1E7),
    onSecondaryContainer = Color(0xFF1B3C2E),
    tertiary = Color(0xFFC96F00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDCC2),
    onTertiaryContainer = Color(0xFF4A2E00),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF1B1C1E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1C1E),
    surfaceVariant = Color(0xFFE2E3E7),
    onSurfaceVariant = Color(0xFF5F6065),
    surfaceContainer = Color(0xFFF5F5F7),
    surfaceContainerHigh = Color(0xFFEBECF0),
    surfaceContainerHighest = Color(0xFFE1E2E8),
    outline = Color(0xFFA3A4AA),
    outlineVariant = Color(0xFFE4E5E9),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

/** 与晨光配套的深色色板（跟随系统/深色模式时保持一致的产品语言） */
private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FD6B2),
    onPrimary = Color(0xFF00391F),
    primaryContainer = Color(0xFF1B4A35),
    onPrimaryContainer = Color(0xFFB7F2CD),
    secondary = Color(0xFFC2D4C6),
    onSecondary = Color(0xFF2B3B30),
    secondaryContainer = Color(0xFF415246),
    onSecondaryContainer = Color(0xFFDEEFE1),
    tertiary = Color(0xFFFFB87A),
    onTertiary = Color(0xFF4A2E00),
    tertiaryContainer = Color(0xFF6A3F00),
    onTertiaryContainer = Color(0xFFFFDCC2),
    background = Color(0xFF171512),
    onBackground = Color(0xFFE6E1DC),
    surface = Color(0xFF171512),
    onSurface = Color(0xFFE6E1DC),
    surfaceVariant = Color(0xFF49453F),
    onSurfaceVariant = Color(0xFFC6C2BC),
    surfaceContainer = Color(0xFF211F1B),
    surfaceContainerHigh = Color(0xFF2B2924),
    surfaceContainerHighest = Color(0xFF36332E),
    outline = Color(0xFF938F89),
    outlineVariant = Color(0xFF49453F),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

@Composable
fun VideoCompareTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = if (darkTheme) DarkColors else LightColors

    MaterialTheme(colorScheme = colors, content = content)
}
