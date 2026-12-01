package com.noscroller.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

val Mint = Color(0xFF7CF5C4)
val DeepMint = Color(0xFF0B6B58)
val Amber = Color(0xFFFFD166)
val Coral = Color(0xFFFF8A80)
val Sky = Color(0xFFA8C7FF)
val Lavender = Color(0xFFCBC2FF)

enum class ThemeMode(val key: String) {
    AMOLED("amoled"),
    DARK("dark"),
    LIGHT("light"),
    SYSTEM("system");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: AMOLED
    }
}

/**
 * Pure black surfaces for OLED panels. Black pixels are switched off, which
 * saves battery on AMOLED phones. Only the accent glows use color.
 */
private val AmoledColors = darkColorScheme(
    primary = Mint,
    onPrimary = Color(0xFF002019),
    primaryContainer = Color(0xFF0B3A2E),
    onPrimaryContainer = Color(0xFFC8F7E5),
    secondary = Sky,
    onSecondary = Color(0xFF102A4A),
    secondaryContainer = Color(0xFF152A44),
    onSecondaryContainer = Color(0xFFDDE9FF),
    tertiary = Amber,
    onTertiary = Color(0xFF2A1D00),
    tertiaryContainer = Color(0xFF3B2A00),
    onTertiaryContainer = Color(0xFFFFE7A3),
    background = Color.Black,
    onBackground = Color(0xFFE8F3EF),
    surface = Color(0xFF050807),
    onSurface = Color(0xFFE8F3EF),
    surfaceVariant = Color(0xFF101816),
    onSurfaceVariant = Color(0xFFA9BDB7),
    surfaceTint = Mint,
    inverseSurface = Color(0xFFE8F3EF),
    inverseOnSurface = Color(0xFF1A1F1D),
    inversePrimary = DeepMint,
    surfaceDim = Color.Black,
    surfaceBright = Color(0xFF1A2421),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF070B0A),
    surfaceContainer = Color(0xFF0A100E),
    surfaceContainerHigh = Color(0xFF0E1513),
    surfaceContainerHighest = Color(0xFF131C19),
    outline = Color(0xFF3A4B46),
    outlineVariant = Color(0xFF1E2A27),
    error = Coral,
    onError = Color(0xFF3A0806),
    errorContainer = Color(0xFF3E1210),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val DarkColors = darkColorScheme(
    primary = Mint,
    onPrimary = Color(0xFF002019),
    primaryContainer = Color(0xFF123B32),
    onPrimaryContainer = Color(0xFFC8F7E5),
    secondary = Sky,
    onSecondary = Color(0xFF102A4A),
    secondaryContainer = Color(0xFF16344D),
    onSecondaryContainer = Color(0xFFD4E6FF),
    tertiary = Amber,
    onTertiary = Color(0xFF2A1D00),
    tertiaryContainer = Color(0xFF3B2A00),
    onTertiaryContainer = Color(0xFFFFE7A3),
    background = Color(0xFF0B0F10),
    onBackground = Color(0xFFE7EEF0),
    surface = Color(0xFF111719),
    onSurface = Color(0xFFE7EEF0),
    surfaceVariant = Color(0xFF1C2528),
    onSurfaceVariant = Color(0xFFB4C1C6),
    surfaceTint = Mint,
    inverseSurface = Color(0xFFE7EEF0),
    inverseOnSurface = Color(0xFF1A1F21),
    inversePrimary = DeepMint,
    surfaceDim = Color(0xFF0B0F10),
    surfaceBright = Color(0xFF273235),
    surfaceContainerLowest = Color(0xFF070A0B),
    surfaceContainerLow = Color(0xFF0E1315),
    surfaceContainer = Color(0xFF12181A),
    surfaceContainerHigh = Color(0xFF171F21),
    surfaceContainerHighest = Color(0xFF1C2629),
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
    secondary = Color(0xFF3D5F9E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE6FF),
    onSecondaryContainer = Color(0xFF001C3A),
    tertiary = Color(0xFF7A5B00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE7A3),
    onTertiaryContainer = Color(0xFF261A00),
    background = Color(0xFFF4FAF7),
    onBackground = Color(0xFF0F1714),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F1714),
    surfaceVariant = Color(0xFFE4EFEA),
    onSurfaceVariant = Color(0xFF42544E),
    surfaceTint = DeepMint,
    inverseSurface = Color(0xFF24302C),
    inverseOnSurface = Color(0xFFEAF5F0),
    inversePrimary = Mint,
    surfaceDim = Color(0xFFD6E2DC),
    surfaceBright = Color(0xFFF4FAF7),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F7F3),
    surfaceContainer = Color(0xFFEAF3EE),
    surfaceContainerHigh = Color(0xFFE2EDE7),
    surfaceContainerHighest = Color(0xFFDAE7E0),
    outline = Color(0xFF71857E),
    outlineVariant = Color(0xFFC4D4CD),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410E0B),
)

private val ExpressiveTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 46.sp,
        lineHeight = 50.sp,
        letterSpacing = (-1.2).sp,
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 44.sp,
        letterSpacing = (-1.0).sp,
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 31.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.6).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 27.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 23.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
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
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.5.sp,
    ),
)

private val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(18.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(32.dp),
    extraLarge = RoundedCornerShape(40.dp),
)

@Composable
fun NoScrollerTheme(
    themeMode: String = ThemeMode.AMOLED.key,
    content: @Composable () -> Unit,
) {
    val mode = ThemeMode.fromKey(themeMode)
    val systemDark = isSystemInDarkTheme()
    val dark = when (mode) {
        ThemeMode.AMOLED, ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }
    val colors = when {
        mode == ThemeMode.AMOLED -> AmoledColors
        mode == ThemeMode.LIGHT -> LightColors
        mode == ThemeMode.SYSTEM && !systemDark -> LightColors
        else -> DarkColors
    }

    val view = LocalView.current
    val activity = LocalContext.current as? Activity
    SideEffect {
        if (activity != null) {
            val controller = WindowCompat.getInsetsController(activity.window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    MaterialTheme(
        colorScheme = colors,
        typography = ExpressiveTypography,
        shapes = ExpressiveShapes,
    ) {
        // MaterialTheme does not set a default text/icon color. Without this,
        // text outside a Surface/Card stays black on black in dark themes.
        CompositionLocalProvider(LocalContentColor provides colors.onBackground) {
            content()
        }
    }
}
