package com.aritraflix.app.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritraflix.app.domain.model.AppThemeMode

// Material 3 Expressive deep cinematic dark palette (keeps legacy token names for compatibility)
val NetflixBg = Color(0xFF0C0C0F)
val NetflixSurface = Color(0xFF141419)
val NetflixSurfaceElevated = Color(0xFF1F1F28)
val NetflixRed = Color(0xFFE50914)
val NetflixRedDark = Color(0xFFB20710)
val WarmGold = Color(0xFFFFCA4F)
val NetflixTextPrimary = Color(0xFFFAFAFC)
val NetflixTextSecondary = Color(0xFFA2A2B0)
val NetflixDivider = Color(0xFF282834)
val NetflixGreen = Color(0xFF46D369)
val TraktGradientStart = Color(0xFFC2185B)
val TraktGradientEnd = Color(0xFFE50914)
val FloatingNavBg = Color(0xE614141B)
val GlassBorder = Color(0x24FFFFFF)

/**
 * IMPORTANT: Do NOT hardcode `color` in Typography styles — leaving color unspecified lets
 * Material 3 `LocalContentColor` apply properly (e.g., dark text on white pill buttons).
 */
private val AritraFlixTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 32.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = (-0.8).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 28.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = (-0.6).sp
    ),
    titleLarge = TextStyle(
        fontSize = 21.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Bold
    ),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold),
    labelSmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
)

private val NetflixClassicShapes = Shapes(
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(14.dp)
)

private val NetflixClassicTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 28.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontSize = 19.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
)

private val AritraFlixShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun AritraFlixTheme(
    themeMode: AppThemeMode = AppThemeMode.NETFLIX_CLASSIC,
    artworkSeedArgb: Int? = null,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val wallpaperScheme = remember(context, themeMode) {
        if (themeMode == AppThemeMode.DYNAMIC_WALLPAPER && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { dynamicDarkColorScheme(context) }.getOrNull()
        } else {
            null
        }
    }

    val target = remember(themeMode, artworkSeedArgb, wallpaperScheme) {
        resolveThemeTokens(
            mode = themeMode,
            artworkSeedArgb = artworkSeedArgb,
            wallpaperScheme = wallpaperScheme
        )
    }

    val animSpec = tween<Color>(durationMillis = 320)
    val background by animateColorAsState(target.background, animSpec, label = "themeBg")
    val surface by animateColorAsState(target.surface, animSpec, label = "themeSurface")
    val surfaceContainerLow by animateColorAsState(target.surfaceContainerLow, animSpec, label = "themeLow")
    val surfaceContainer by animateColorAsState(target.surfaceContainer, animSpec, label = "themeCont")
    val surfaceContainerHigh by animateColorAsState(target.surfaceContainerHigh, animSpec, label = "themeHigh")
    val surfaceContainerHighest by animateColorAsState(target.surfaceContainerHighest, animSpec, label = "themeHighest")
    val modalBackground by animateColorAsState(target.modalBackground, animSpec, label = "themeModal")
    val cardBackground by animateColorAsState(target.cardBackground, animSpec, label = "themeCard")
    val cardBorder by animateColorAsState(target.cardBorder, animSpec, label = "themeBorder")
    val navBarBackground by animateColorAsState(target.navBarBackground, animSpec, label = "themeNav")
    val navBarBorder by animateColorAsState(target.navBarBorder, animSpec, label = "themeNavBorder")
    val primary by animateColorAsState(target.primary, animSpec, label = "themePrimary")
    val onPrimary by animateColorAsState(target.onPrimary, animSpec, label = "themeOnPrimary")
    val primaryContainer by animateColorAsState(target.primaryContainer, animSpec, label = "themePrimaryCont")
    val onPrimaryContainer by animateColorAsState(target.onPrimaryContainer, animSpec, label = "themeOnPrimaryCont")
    val secondaryContainer by animateColorAsState(target.secondaryContainer, animSpec, label = "themeSecCont")
    val onSecondaryContainer by animateColorAsState(target.onSecondaryContainer, animSpec, label = "themeOnSecCont")
    val onBackground by animateColorAsState(target.onBackground, animSpec, label = "themeOnBg")
    val onSurface by animateColorAsState(target.onSurface, animSpec, label = "themeOnSurface")
    val onSurfaceVariant by animateColorAsState(target.onSurfaceVariant, animSpec, label = "themeOnSurfaceVar")
    val outline by animateColorAsState(target.outline, animSpec, label = "themeOutline")
    val outlineVariant by animateColorAsState(target.outlineVariant, animSpec, label = "themeOutlineVar")

    val animatedTokens = target.copy(
        background = background,
        surface = surface,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
        modalBackground = modalBackground,
        cardBackground = cardBackground,
        cardBorder = cardBorder,
        navBarBackground = navBarBackground,
        navBarBorder = navBarBorder,
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        onBackground = onBackground,
        onSurface = onSurface,
        onSurfaceVariant = onSurfaceVariant,
        outline = outline,
        outlineVariant = outlineVariant
    )

    val colorScheme = animatedTokens.toColorScheme()
    val expressive = animatedTokens.toExpressivePalette()

    CompositionLocalProvider(
        LocalAppThemeMode provides themeMode,
        LocalAritraTheme provides animatedTokens,
        LocalExpressiveColors provides expressive
    ) {
        val isNetflix = themeMode == AppThemeMode.NETFLIX_CLASSIC
        MaterialTheme(
            colorScheme = colorScheme,
            typography = if (isNetflix) NetflixClassicTypography else AritraFlixTypography,
            shapes = if (isNetflix) NetflixClassicShapes else AritraFlixShapes
        ) {
            CompositionLocalProvider(
                LocalContentColor provides colorScheme.onSurface,
                content = content
            )
        }
    }
}
