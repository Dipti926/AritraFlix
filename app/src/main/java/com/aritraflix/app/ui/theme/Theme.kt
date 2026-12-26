package com.aritraflix.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Material 3 Expressive obsidian dark palette (keeps legacy token names for compatibility)
val NetflixBg = Color(0xFF09090B)
val NetflixSurface = Color(0xFF141418)
val NetflixSurfaceElevated = Color(0xFF1F1F26)
val NetflixRed = Color(0xFFE50914)
val NetflixRedDark = Color(0xFFB20710)
val NetflixTextPrimary = Color(0xFFFAFAFC)
val NetflixTextSecondary = Color(0xFFA0A0AC)
val NetflixDivider = Color(0xFF282832)
val NetflixGreen = Color(0xFF46D369)
val TraktGradientStart = Color(0xFFC2185B)
val TraktGradientEnd = Color(0xFFE50914)
val FloatingNavBg = Color(0xEB18181D)

private val AritraFlixDarkColorScheme = darkColorScheme(
    primary = NetflixRed,
    onPrimary = Color.White,
    primaryContainer = NetflixRedDark,
    onPrimaryContainer = Color.White,
    secondary = NetflixSurfaceElevated,
    onSecondary = Color.White,
    background = NetflixBg,
    onBackground = NetflixTextPrimary,
    surface = NetflixSurface,
    onSurface = NetflixTextPrimary,
    surfaceVariant = NetflixSurfaceElevated,
    onSurfaceVariant = NetflixTextSecondary,
    outline = NetflixDivider,
    error = Color(0xFFFF6B7A)
)

private val AritraFlixTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 32.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = (-0.8).sp,
        color = NetflixTextPrimary
    ),
    headlineMedium = TextStyle(
        fontSize = 28.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = (-0.6).sp,
        color = NetflixTextPrimary
    ),
    titleLarge = TextStyle(
        fontSize = 21.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.3).sp,
        color = NetflixTextPrimary
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Bold,
        color = NetflixTextPrimary
    ),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, color = NetflixTextPrimary),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = NetflixTextSecondary),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NetflixTextPrimary),
    labelSmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = NetflixTextSecondary)
)

private val AritraFlixShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun AritraFlixTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AritraFlixDarkColorScheme,
        typography = AritraFlixTypography,
        shapes = AritraFlixShapes,
        content = content
    )
}
