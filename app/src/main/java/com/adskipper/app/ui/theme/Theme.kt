package com.adskipper.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 二次元界面语义色：用于状态灯、分类色标、浅色文字链接等 Material 方案之外的强调色。
 * Ink 系列在对应主题的 surfaceContainerLowest 上均保持 ≥ 4.5:1 的对比度。
 */
data class AnimeAccents(
    val teal: Color,
    val violet: Color,
    val pink: Color,
    val amber: Color,
    val tealInk: Color,
    val violetInk: Color,
    val pinkInk: Color,
    val amberInk: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val heroScrimStart: Color,
    val navSurface: Color,
    val navSelectedContainer: Color,
    val softOutline: Color
)

private val LightAccents = AnimeAccents(
    teal = Color(0xFF0099A8),
    violet = Color(0xFF5A6FE6),
    pink = Color(0xFFF06292),
    amber = Color(0xFFF2A93B),
    tealInk = Color(0xFF006A75),
    violetInk = Color(0xFF4A5BD4),
    pinkInk = Color(0xFFB4254E),
    amberInk = Color(0xFF8A5A00),
    success = Color(0xFF0D806B),
    warning = Color(0xFF8A5A00),
    danger = Color(0xFFB71C4A),
    heroScrimStart = Color(0xFFF6FCFF),
    navSurface = Color(0xFFFFFFFF),
    navSelectedContainer = Color(0xFFD2F6FA),
    softOutline = Color(0xFFD8E7F2)
)

private val DarkAccents = AnimeAccents(
    teal = Color(0xFF4CE6D8),
    violet = Color(0xFF97A8FF),
    pink = Color(0xFFFF8AB3),
    amber = Color(0xFFFFD166),
    tealInk = Color(0xFF62E5D8),
    violetInk = Color(0xFF97A8FF),
    pinkInk = Color(0xFFFF94BC),
    amberInk = Color(0xFFFFD166),
    success = Color(0xFF56E0C0),
    warning = Color(0xFFFFD166),
    danger = Color(0xFFFF8FA3),
    heroScrimStart = Color(0xFF10192A),
    navSurface = Color(0xFF161F30),
    navSelectedContainer = Color(0xFF123E48),
    softOutline = Color(0xFF273652)
)

val LocalAnimeAccents = staticCompositionLocalOf { LightAccents }

@Composable
fun animeAccents(): AnimeAccents = LocalAnimeAccents.current

private val LightColors = lightColorScheme(
    primary = Color(0xFF0099A8),
    onPrimary = Color(0xFF001E22),
    primaryContainer = Color(0xFFD2F6FA),
    onPrimaryContainer = Color(0xFF00363D),
    inversePrimary = Color(0xFF4CE6D8),
    secondary = Color(0xFF5A6FE6),
    onSecondary = Color(0xFF020617),
    secondaryContainer = Color(0xFFE1E6FF),
    onSecondaryContainer = Color(0xFF18256B),
    tertiary = Color(0xFFF06292),
    onTertiary = Color(0xFF3A0018),
    tertiaryContainer = Color(0xFFFFD9E5),
    onTertiaryContainer = Color(0xFF4A0A26),
    background = Color(0xFFF4F8FB),
    onBackground = Color(0xFF10202B),
    surface = Color(0xFFF4F8FB),
    onSurface = Color(0xFF10202B),
    surfaceVariant = Color(0xFFE4EEF5),
    onSurfaceVariant = Color(0xFF445766),
    surfaceTint = Color(0xFF0099A8),
    surfaceDim = Color(0xFFDCE8F1),
    surfaceBright = Color(0xFFFBFDFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDF4F9),
    surfaceContainer = Color(0xFFE7F0F6),
    surfaceContainerHigh = Color(0xFFE0EBF2),
    surfaceContainerHighest = Color(0xFFD8E5EE),
    inverseSurface = Color(0xFF253542),
    inverseOnSurface = Color(0xFFEFF6FB),
    outline = Color(0xFF6A7D8C),
    outlineVariant = Color(0xFFD8E7F2),
    error = Color(0xFFE54865),
    onError = Color(0xFF3B0010),
    errorContainer = Color(0xFFFFD9DF),
    onErrorContainer = Color(0xFF5B001B),
    scrim = Color(0xFF000000)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4CE6D8),
    onPrimary = Color(0xFF002E32),
    primaryContainer = Color(0xFF123E48),
    onPrimaryContainer = Color(0xFFC9FBF5),
    inversePrimary = Color(0xFF0099A8),
    secondary = Color(0xFF97A8FF),
    onSecondary = Color(0xFF0D1740),
    secondaryContainer = Color(0xFF26346B),
    onSecondaryContainer = Color(0xFFDDE3FF),
    tertiary = Color(0xFFFF8AB3),
    onTertiary = Color(0xFF3D0018),
    tertiaryContainer = Color(0xFF4D1F35),
    onTertiaryContainer = Color(0xFFFFD9E4),
    background = Color(0xFF0E1420),
    onBackground = Color(0xFFE8F1FC),
    surface = Color(0xFF0E1420),
    onSurface = Color(0xFFE8F1FC),
    surfaceVariant = Color(0xFF26364A),
    onSurfaceVariant = Color(0xFFB7C9DB),
    surfaceTint = Color(0xFF4CE6D8),
    surfaceDim = Color(0xFF0A101A),
    surfaceBright = Color(0xFF34435A),
    surfaceContainerLowest = Color(0xFF161F30),
    surfaceContainerLow = Color(0xFF1A2638),
    surfaceContainer = Color(0xFF1E2D42),
    surfaceContainerHigh = Color(0xFF25364D),
    surfaceContainerHighest = Color(0xFF2D4059),
    inverseSurface = Color(0xFFE8F1FC),
    inverseOnSurface = Color(0xFF1A2638),
    outline = Color(0xFF879CB2),
    outlineVariant = Color(0xFF273652),
    error = Color(0xFFFF8FA3),
    onError = Color(0xFF4B0012),
    errorContainer = Color(0xFF5A1627),
    onErrorContainer = Color(0xFFFFD9DF),
    scrim = Color(0xFF000000)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private val AppTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 44.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 30.sp,
        lineHeight = 38.sp,
        letterSpacing = 0.2.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp,
        lineHeight = 34.sp,
        letterSpacing = 0.1.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 16.sp,
        lineHeight = 25.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 22.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.2.sp
    )
)

@Composable
fun AdSkipperTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val accents = if (darkTheme) DarkAccents else LightAccents

    CompositionLocalProvider(LocalAnimeAccents provides accents) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
