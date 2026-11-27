package com.noscroller.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Mint = Color(0xFF6EE7B7)
val DeepMint = Color(0xFF0F766E)
val Amber = Color(0xFFFBBF24)
val Coral = Color(0xFFF87171)

private val DarkColors = darkColorScheme(
    primary = Mint,
    onPrimary = Color(0xFF002019),
    primaryContainer = Color(0xFF123B32),
    onPrimaryContainer = Color(0xFFC8F7E5),
    secondary = Color(0xFF9CC7FF),
    onSecondary = Color(0xFF002E52),
    secondaryContainer = Color(0xFF16344D),
    onSecondaryContainer = Color(0xFFD4E6FF),
    tertiary = Amber,
    onTertiary = Color(0xFF2A1D00),
    background = Color(0xFF0E1113),
    onBackground = Color(0xFFE7EEF0),
    surface = Color(0xFF151A1D),
    onSurface = Color(0xFFE7EEF0),
    surfaceVariant = Color(0xFF20272B),
    onSurfaceVariant = Color(0xFFB4C1C6),
    outline = Color(0xFF3C484D),
    outlineVariant = Color(0xFF273136),
    error = Coral,
    onError = Color(0xFF2A0808),
    errorContainer = Color(0xFF4A1717),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val LightColors = lightColorScheme(
    primary = DeepMint,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC8F7E5),
    onPrimaryContainer = Color(0xFF002019),
    secondary = Color(0xFF2B5C88),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD4E6FF),
    onSecondaryContainer = Color(0xFF001C35),
    tertiary = Color(0xFF8A5A00),
    onTertiary = Color.White,
    background = Color(0xFFF4F7F6),
    onBackground = Color(0xFF111719),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111719),
    surfaceVariant = Color(0xFFE6EDEB),
    onSurfaceVariant = Color(0xFF46534F),
    outline = Color(0xFF9AABA6),
    outlineVariant = Color(0xFFD3DEDA),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

private val AppTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 27.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 21.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp,
    ),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun NoScrollerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
