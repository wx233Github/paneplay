package com.example.videocompare.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

/** 对齐 v4.2 原型的亮色色板：浅灰绿底 + 浅绿层次 + 深森林绿强调 + 琥珀辅助 */
private val LightColors = lightColorScheme(
    primary = Color(0xFF176B50),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD9EEE3),
    onPrimaryContainer = Color(0xFF0F523C),
    secondary = Color(0xFF5D6B63),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE4F1E7),
    onSecondaryContainer = Color(0xFF1B3C2E),
    tertiary = Color(0xFFC87918),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF5E4C8),
    onTertiaryContainer = Color(0xFF4A2E00),
    background = Color(0xFFF4F7F4),
    onBackground = Color(0xFF17231D),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF17231D),
    surfaceVariant = Color(0xFFE4ECE6),
    onSurfaceVariant = Color(0xFF54635A),
    surfaceContainer = Color(0xFFEEF4EF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFE4ECE6),
    surfaceContainerHighest = Color(0xFFD9E2DB),
    outline = Color(0xFF8FA396),
    outlineVariant = Color(0xFFD4DED7),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

/** 与 HTML v4.2 的卡片和控件圆角保持一致。 */
private val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

/** 与浅灰绿晨光配套的深色色板（跟随系统/深色模式时保持一致的产品语言） */
private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FD6B2),
    onPrimary = Color(0xFF0F523C),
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
    surfaceContainerLow = Color(0xFF1D1B18),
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

    MaterialTheme(colorScheme = colors, shapes = AppShapes, content = content)
}
