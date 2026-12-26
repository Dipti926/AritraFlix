package com.aritraflix.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val NetflixBg = Color(0xFF141414)
val NetflixSurface = Color(0xFF1F1F1F)
val NetflixSurfaceElevated = Color(0xFF2A2A2A)
val NetflixRed = Color(0xFFE50914)
val NetflixRedDark = Color(0xFFB20710)
val NetflixTextPrimary = Color(0xFFFFFFFF)
val NetflixTextSecondary = Color(0xFFB3B3B3)
val NetflixDivider = Color(0xFF2E2E2E)
val NetflixGreen = Color(0xFF46D369)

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
    error = Color(0xFFCF6679)
)

private val AritraFlixTypography = Typography(
    displaySmall = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp, color = NetflixTextPrimary),
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = NetflixTextPrimary),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = NetflixTextPrimary),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = NetflixTextPrimary),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, color = NetflixTextPrimary),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = NetflixTextSecondary),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = NetflixTextPrimary),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = NetflixTextSecondary)
)

@Composable
fun AritraFlixTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AritraFlixDarkColorScheme,
        typography = AritraFlixTypography,
        content = content
    )
}
