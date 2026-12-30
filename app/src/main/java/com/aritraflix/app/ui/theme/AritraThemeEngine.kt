package com.aritraflix.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.aritraflix.app.domain.model.AppThemeMode
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Pure-Kotlin WCAG relative luminance calculation (safe in JVM unit tests).
 */
fun relativeLuminance(color: Color): Float {
    fun linearize(channel: Float): Float {
        val c = channel.coerceIn(0f, 1f)
        return if (c <= 0.03928f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
    }
    val r = linearize(color.red)
    val g = linearize(color.green)
    val b = linearize(color.blue)
    return 0.2126f * r + 0.7152f * g + 0.0722f * b
}

/**
 * Standard alpha-over compositing of [foreground] on top of [backdrop].
 */
fun compositeOver(foreground: Color, backdrop: Color): Color {
    val fgA = foreground.alpha.coerceIn(0f, 1f)
    val bgA = backdrop.alpha.coerceIn(0f, 1f)
    val outA = fgA + bgA * (1f - fgA)
    if (outA <= 0f) return Color.Transparent
    return Color(
        red = ((foreground.red * fgA + backdrop.red * bgA * (1f - fgA)) / outA).coerceIn(0f, 1f),
        green = ((foreground.green * fgA + backdrop.green * bgA * (1f - fgA)) / outA).coerceIn(0f, 1f),
        blue = ((foreground.blue * fgA + backdrop.blue * bgA * (1f - fgA)) / outA).coerceIn(0f, 1f),
        alpha = outA.coerceIn(0f, 1f)
    )
}

/**
 * Computes WCAG contrast ratio between [foreground] and [background].
 * If [background] is translucent, it is composited over [backdropForTranslucent] first.
 */
fun contrastRatio(
    foreground: Color,
    background: Color,
    backdropForTranslucent: Color = Color(0xFF0C0C0F)
): Float {
    val effectiveBg = if (background.alpha < 0.999f) {
        compositeOver(background, backdropForTranslucent.copy(alpha = 1f))
    } else {
        background
    }
    val effectiveFg = if (foreground.alpha < 0.999f) {
        compositeOver(foreground, effectiveBg)
    } else {
        foreground
    }
    val l1 = relativeLuminance(effectiveFg)
    val l2 = relativeLuminance(effectiveBg)
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
}

/**
 * Guarantees legible text color on top of any solid or translucent surface background.
 * Selects whichever of [preferredLight] or [preferredDark] delivers higher contrast,
 * escalating to pure [Color.White] or [Color.Black] if needed to meet [minContrast].
 */
fun ensureReadableTextColor(
    background: Color,
    preferredLight: Color = Color(0xFFFAFAFC),
    preferredDark: Color = Color(0xFF0A0A0D),
    minContrast: Float = 4.5f,
    backdropForTranslucent: Color = Color(0xFF0C0C0F)
): Color {
    val lightRatio = contrastRatio(preferredLight, background, backdropForTranslucent)
    val darkRatio = contrastRatio(preferredDark, background, backdropForTranslucent)
    val pickLight = lightRatio >= darkRatio
    val preferred = if (pickLight) preferredLight else preferredDark
    val preferredRatio = if (pickLight) lightRatio else darkRatio
    if (preferredRatio >= minContrast) return preferred

    val pureFallback = if (pickLight) Color.White else Color.Black
    val pureRatio = contrastRatio(pureFallback, background, backdropForTranslucent)
    if (pureRatio >= preferredRatio) return pureFallback
    return preferred
}

@Immutable
data class AritraThemeTokens(
    val mode: AppThemeMode,
    val background: Color,
    val surface: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val modalBackground: Color,
    val cardBackground: Color,
    val cardBorder: Color,
    val cardBorderWidthDp: Float,
    val cardCornerRadiusDp: Float,
    val pillCornerRadiusDp: Float,
    val topHighlightAlpha: Float,
    val ambientGlowAlpha: Float,
    val blurRadiusDp: Float,
    val navBarBackground: Color,
    val navBarBorder: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val onBackground: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
    val outlineVariant: Color,
    val ratingGold: Color = WarmGold,
    val error: Color = Color(0xFFFF6B7A),
    val onError: Color = Color(0xFF1A0005),
    val isGlass: Boolean = false,
    val isFrosted: Boolean = false,
    val isSoftBlur: Boolean = false,
    val isAmoled: Boolean = false
)

val LocalAritraTheme = staticCompositionLocalOf { resolveThemeTokens(AppThemeMode.NETFLIX_CLASSIC) }
val LocalAppThemeMode = staticCompositionLocalOf { AppThemeMode.NETFLIX_CLASSIC }

/**
 * Pure-Kotlin resolver returning complete, high-contrast theme tokens for all 8 [AppThemeMode]s.
 */
fun resolveThemeTokens(
    mode: AppThemeMode,
    artworkSeedArgb: Int? = null,
    wallpaperScheme: ColorScheme? = null
): AritraThemeTokens {
    return when (mode) {
        AppThemeMode.NETFLIX_CLASSIC -> AritraThemeTokens(
            mode = AppThemeMode.NETFLIX_CLASSIC,
            background = NetflixDesignSystem.CanvasBlack,
            surface = NetflixDesignSystem.SurfaceDark,
            surfaceContainerLow = NetflixDesignSystem.SurfaceDark,
            surfaceContainer = NetflixDesignSystem.SurfaceDark,
            surfaceContainerHigh = NetflixDesignSystem.SurfaceElevated,
            surfaceContainerHighest = NetflixDesignSystem.ControlCharcoal,
            modalBackground = NetflixDesignSystem.SurfaceDark,
            cardBackground = NetflixDesignSystem.SurfaceDark,
            cardBorder = Color.White.copy(alpha = 0.12f),
            cardBorderWidthDp = 0.75f,
            cardCornerRadiusDp = 6f,
            pillCornerRadiusDp = 4f,
            topHighlightAlpha = 0f,
            ambientGlowAlpha = 0f,
            blurRadiusDp = 0f,
            navBarBackground = NetflixDesignSystem.NavBarSurface,
            navBarBorder = Color.White.copy(alpha = 0.12f),
            primary = NetflixDesignSystem.Red,
            onPrimary = Color.White,
            primaryContainer = Color(0xFF32070A),
            onPrimaryContainer = Color.White,
            secondaryContainer = NetflixDesignSystem.ControlCharcoal,
            onSecondaryContainer = Color.White,
            onBackground = NetflixDesignSystem.TextPrimary,
            onSurface = NetflixDesignSystem.TextPrimary,
            onSurfaceVariant = NetflixDesignSystem.TextSecondary,
            outline = Color.White.copy(alpha = 0.35f),
            outlineVariant = Color.White.copy(alpha = 0.12f),
            isAmoled = true
        )

        AppThemeMode.MATERIAL_EXPRESSIVE -> expressiveTokens(mode)

        AppThemeMode.DYNAMIC_SCREEN -> {
            val pal = expressivePaletteFromSeed(artworkSeedArgb)
            if (artworkSeedArgb == null) {
                expressiveTokens(AppThemeMode.DYNAMIC_SCREEN)
            } else {
                val modalBg = pal.surfaceContainer
                val cardBg = pal.surfaceContainer
                val secondaryCont = pal.surfaceContainerHigh
                val highContainer = pal.surfaceContainerHigh
                val highestContainer = compositeOver(Color.White.copy(alpha = 0.08f), pal.surfaceContainerHigh)
                val primaryText = ensureReadableTextColor(pal.primary, preferredLight = Color.White, preferredDark = Color(0xFF0A0A0D))
                val primaryContainerText = ensureReadableTextColor(pal.primaryContainer, preferredLight = Color(0xFFFAFAFC))
                val secondaryContainerText = ensureReadableTextColor(secondaryCont, preferredLight = Color(0xFFFAFAFC))
                AritraThemeTokens(
                    mode = AppThemeMode.DYNAMIC_SCREEN,
                    background = pal.background,
                    surface = pal.surfaceContainer,
                    surfaceContainerLow = pal.surfaceContainerLow,
                    surfaceContainer = pal.surfaceContainer,
                    surfaceContainerHigh = highContainer,
                    surfaceContainerHighest = highestContainer,
                    modalBackground = modalBg,
                    cardBackground = cardBg,
                    cardBorder = Color.White.copy(alpha = 0.11f),
                    cardBorderWidthDp = 1f,
                    cardCornerRadiusDp = 28f,
                    pillCornerRadiusDp = 32f,
                    topHighlightAlpha = 0f,
                    ambientGlowAlpha = 0.18f,
                    blurRadiusDp = 0f,
                    navBarBackground = pal.surfaceContainer.copy(alpha = 0.90f),
                    navBarBorder = Color.White.copy(alpha = 0.14f),
                    primary = pal.primary,
                    onPrimary = primaryText,
                    primaryContainer = pal.primaryContainer,
                    onPrimaryContainer = primaryContainerText,
                    secondaryContainer = secondaryCont,
                    onSecondaryContainer = secondaryContainerText,
                    onBackground = ensureReadableTextColor(pal.background, preferredLight = Color(0xFFFAFAFC)),
                    onSurface = ensureReadableTextColor(pal.surfaceContainer, preferredLight = Color(0xFFFAFAFC)),
                    onSurfaceVariant = Color(0xFFB8B8C7),
                    outline = Color.White.copy(alpha = 0.18f),
                    outlineVariant = Color.White.copy(alpha = 0.11f)
                )
            }
        }

        AppThemeMode.DYNAMIC_WALLPAPER -> {
            if (wallpaperScheme == null) {
                expressiveTokens(AppThemeMode.DYNAMIC_WALLPAPER)
            } else {
                // Keep OLED-friendly deep background while honoring wallpaper primary/container hues
                val bg = clampDarkSurface(wallpaperScheme.background, maxLum = 0.012f, fallback = Color(0xFF0B0A0F))
                val surface = clampDarkSurface(wallpaperScheme.surface, maxLum = 0.020f, fallback = Color(0xFF13111A))
                val sLow = clampDarkSurface(wallpaperScheme.surfaceContainerLow, maxLum = 0.016f, fallback = Color(0xFF100E16))
                val sCont = clampDarkSurface(wallpaperScheme.surfaceContainer, maxLum = 0.022f, fallback = Color(0xFF15131E))
                val sHigh = clampDarkSurface(wallpaperScheme.surfaceContainerHigh, maxLum = 0.036f, fallback = Color(0xFF1E1B28))
                val sHighest = clampDarkSurface(wallpaperScheme.surfaceContainerHighest, maxLum = 0.052f, fallback = Color(0xFF282434))
                val primary = wallpaperScheme.primary
                val primaryContainer = wallpaperScheme.primaryContainer
                val secondaryContainer = wallpaperScheme.secondaryContainer
                AritraThemeTokens(
                    mode = AppThemeMode.DYNAMIC_WALLPAPER,
                    background = bg,
                    surface = surface,
                    surfaceContainerLow = sLow,
                    surfaceContainer = sCont,
                    surfaceContainerHigh = sHigh,
                    surfaceContainerHighest = sHighest,
                    modalBackground = sCont,
                    cardBackground = sCont,
                    cardBorder = Color.White.copy(alpha = 0.11f),
                    cardBorderWidthDp = 1f,
                    cardCornerRadiusDp = 28f,
                    pillCornerRadiusDp = 32f,
                    topHighlightAlpha = 0f,
                    ambientGlowAlpha = 0.15f,
                    blurRadiusDp = 0f,
                    navBarBackground = sCont.copy(alpha = 0.90f),
                    navBarBorder = Color.White.copy(alpha = 0.14f),
                    primary = primary,
                    onPrimary = ensureReadableTextColor(primary, preferredLight = Color.White, preferredDark = Color(0xFF0A0A0D)),
                    primaryContainer = primaryContainer,
                    onPrimaryContainer = ensureReadableTextColor(primaryContainer, preferredLight = Color(0xFFFAFAFC), preferredDark = Color(0xFF0A0A0D)),
                    secondaryContainer = secondaryContainer,
                    onSecondaryContainer = ensureReadableTextColor(secondaryContainer, preferredLight = Color(0xFFFAFAFC), preferredDark = Color(0xFF0A0A0D)),
                    onBackground = ensureReadableTextColor(bg, preferredLight = Color(0xFFFAFAFC)),
                    onSurface = ensureReadableTextColor(surface, preferredLight = Color(0xFFFAFAFC)),
                    onSurfaceVariant = Color(0xFFBAB5C8),
                    outline = Color.White.copy(alpha = 0.18f),
                    outlineVariant = Color.White.copy(alpha = 0.11f)
                )
            }
        }

        AppThemeMode.IOS_GLASS -> {
            val bg = Color(0xFF07090F)
            val cardBg = Color(0xFF161C28).copy(alpha = 0.40f)
            val modalBg = Color(0xFF131824).copy(alpha = 0.84f)
            val primary = Color(0xFFFF375F)
            val primaryContainer = Color(0xFF421523).copy(alpha = 0.88f)
            val secondaryContainer = Color(0xFF202A3C).copy(alpha = 0.72f)
            AritraThemeTokens(
                mode = AppThemeMode.IOS_GLASS,
                background = bg,
                surface = Color(0xFF101521),
                surfaceContainerLow = Color(0xFF0D111B),
                surfaceContainer = Color(0xFF141A26),
                surfaceContainerHigh = Color(0xFF1E2636),
                surfaceContainerHighest = Color(0xFF283246),
                modalBackground = modalBg,
                cardBackground = cardBg,
                cardBorder = Color.White.copy(alpha = 0.22f),
                cardBorderWidthDp = 1f,
                cardCornerRadiusDp = 28f,
                pillCornerRadiusDp = 32f,
                topHighlightAlpha = 0.14f,
                ambientGlowAlpha = 0.14f,
                blurRadiusDp = 0f,
                navBarBackground = Color(0xFF141A26).copy(alpha = 0.62f),
                navBarBorder = Color.White.copy(alpha = 0.24f),
                primary = primary,
                onPrimary = ensureReadableTextColor(primary, preferredLight = Color.White, preferredDark = Color(0xFF0A0A0D)),
                primaryContainer = primaryContainer,
                onPrimaryContainer = ensureReadableTextColor(primaryContainer, backdropForTranslucent = bg),
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = ensureReadableTextColor(secondaryContainer, backdropForTranslucent = bg),
                onBackground = Color(0xFFF7F9FC),
                onSurface = Color(0xFFF7F9FC),
                onSurfaceVariant = Color(0xFFC2CBD9),
                outline = Color.White.copy(alpha = 0.24f),
                outlineVariant = Color.White.copy(alpha = 0.16f),
                isGlass = true
            )
        }

        AppThemeMode.FROSTED_GLASS -> {
            val bg = Color(0xFF090C12)
            val cardBg = Color(0xFF1B2230).copy(alpha = 0.58f)
            val modalBg = Color(0xFF161C28).copy(alpha = 0.86f)
            val primary = Color(0xFFE5394A)
            val primaryContainer = Color(0xFF3E1820).copy(alpha = 0.88f)
            val secondaryContainer = Color(0xFF232C3D).copy(alpha = 0.78f)
            AritraThemeTokens(
                mode = AppThemeMode.FROSTED_GLASS,
                background = bg,
                surface = Color(0xFF121722),
                surfaceContainerLow = Color(0xFF0F131D),
                surfaceContainer = Color(0xFF171E2B),
                surfaceContainerHigh = Color(0xFF222B3C),
                surfaceContainerHighest = Color(0xFF2D374B),
                modalBackground = modalBg,
                cardBackground = cardBg,
                cardBorder = Color.White.copy(alpha = 0.16f),
                cardBorderWidthDp = 1f,
                cardCornerRadiusDp = 28f,
                pillCornerRadiusDp = 32f,
                topHighlightAlpha = 0.09f,
                ambientGlowAlpha = 0.14f,
                blurRadiusDp = 16f,
                navBarBackground = Color(0xFF171E2B).copy(alpha = 0.72f),
                navBarBorder = Color.White.copy(alpha = 0.18f),
                primary = primary,
                onPrimary = ensureReadableTextColor(primary, preferredLight = Color.White, preferredDark = Color(0xFF0A0A0D)),
                primaryContainer = primaryContainer,
                onPrimaryContainer = ensureReadableTextColor(primaryContainer, backdropForTranslucent = bg),
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = ensureReadableTextColor(secondaryContainer, backdropForTranslucent = bg),
                onBackground = Color(0xFFF5F7FB),
                onSurface = Color(0xFFF5F7FB),
                onSurfaceVariant = Color(0xFFBAC4D4),
                outline = Color.White.copy(alpha = 0.20f),
                outlineVariant = Color.White.copy(alpha = 0.13f),
                isGlass = true,
                isFrosted = true
            )
        }

        AppThemeMode.SOFT_BLUR -> {
            val basePal = if (artworkSeedArgb != null) expressivePaletteFromSeed(artworkSeedArgb) else null
            val accent = basePal?.primary ?: Color(0xFFF05A6A)
            val bg = basePal?.background?.let { clampDarkSurface(it, maxLum = 0.011f, fallback = Color(0xFF0A0B10)) }
                ?: Color(0xFF0A0B10)
            val sCont = basePal?.surfaceContainer ?: Color(0xFF141621)
            val sHigh = basePal?.surfaceContainerHigh ?: Color(0xFF1E2130)
            val cardBg = sCont.copy(alpha = 0.86f)
            val primaryContainer = basePal?.primaryContainer ?: Color(0xFF3A1B24)
            AritraThemeTokens(
                mode = AppThemeMode.SOFT_BLUR,
                background = bg,
                surface = sCont,
                surfaceContainerLow = basePal?.surfaceContainerLow ?: Color(0xFF0E1018),
                surfaceContainer = sCont,
                surfaceContainerHigh = sHigh,
                surfaceContainerHighest = compositeOver(Color.White.copy(alpha = 0.07f), sHigh),
                modalBackground = sCont,
                cardBackground = cardBg,
                cardBorder = Color.White.copy(alpha = 0.08f),
                cardBorderWidthDp = 1f,
                cardCornerRadiusDp = 30f,
                pillCornerRadiusDp = 32f,
                topHighlightAlpha = 0.04f,
                ambientGlowAlpha = 0.22f,
                blurRadiusDp = 0f,
                navBarBackground = sCont.copy(alpha = 0.84f),
                navBarBorder = Color.White.copy(alpha = 0.10f),
                primary = accent,
                onPrimary = ensureReadableTextColor(accent, preferredLight = Color.White, preferredDark = Color(0xFF0A0A0D)),
                primaryContainer = primaryContainer,
                onPrimaryContainer = ensureReadableTextColor(primaryContainer, preferredLight = Color(0xFFFAFAFC)),
                secondaryContainer = sHigh,
                onSecondaryContainer = ensureReadableTextColor(sHigh, preferredLight = Color(0xFFF3F4FA)),
                onBackground = Color(0xFFF3F4FA),
                onSurface = Color(0xFFF3F4FA),
                onSurfaceVariant = Color(0xFFAEB4C4),
                outline = Color.White.copy(alpha = 0.15f),
                outlineVariant = Color.White.copy(alpha = 0.09f),
                isSoftBlur = true
            )
        }

        AppThemeMode.AMOLED_BLACK -> {
            val bg = Color(0xFF000000)
            val surface = Color(0xFF050507)
            val sCont = Color(0xFF0A0A0D)
            val sHigh = Color(0xFF121216)
            val primary = NetflixRed
            val primaryContainer = Color(0xFF2B0B0E)
            AritraThemeTokens(
                mode = AppThemeMode.AMOLED_BLACK,
                background = bg,
                surface = surface,
                surfaceContainerLow = surface,
                surfaceContainer = sCont,
                surfaceContainerHigh = sHigh,
                surfaceContainerHighest = Color(0xFF1A1A20),
                modalBackground = Color(0xFF09090C),
                cardBackground = Color(0xFF08080B),
                cardBorder = Color.White.copy(alpha = 0.14f),
                cardBorderWidthDp = 0.75f,
                cardCornerRadiusDp = 26f,
                pillCornerRadiusDp = 32f,
                topHighlightAlpha = 0f,
                ambientGlowAlpha = 0.04f,
                blurRadiusDp = 0f,
                navBarBackground = Color(0xF0050507),
                navBarBorder = Color.White.copy(alpha = 0.16f),
                primary = primary,
                onPrimary = ensureReadableTextColor(primary, preferredLight = Color.White, preferredDark = Color(0xFF0A0A0D)),
                primaryContainer = primaryContainer,
                onPrimaryContainer = ensureReadableTextColor(primaryContainer, preferredLight = Color.White),
                secondaryContainer = sHigh,
                onSecondaryContainer = Color.White,
                onBackground = Color.White,
                onSurface = Color.White,
                onSurfaceVariant = Color(0xFFB3B3BF),
                outline = Color.White.copy(alpha = 0.22f),
                outlineVariant = Color.White.copy(alpha = 0.14f),
                isAmoled = true
            )
        }
    }
}

private fun expressiveTokens(mode: AppThemeMode): AritraThemeTokens {
    val bg = Color(0xFF0C0C0F)
    val surface = Color(0xFF14141A)
    val sHigh = Color(0xFF21212D)
    val primary = NetflixRed
    val primaryContainer = Color(0xFF3A1016)
    return AritraThemeTokens(
        mode = mode,
        background = bg,
        surface = surface,
        surfaceContainerLow = Color(0xFF101016),
        surfaceContainer = Color(0xFF16161F),
        surfaceContainerHigh = sHigh,
        surfaceContainerHighest = Color(0xFF2B2B3A),
        modalBackground = Color(0xFF16161E),
        cardBackground = Color(0xFF16161F),
        cardBorder = Color.White.copy(alpha = 0.09f),
        cardBorderWidthDp = 1f,
        cardCornerRadiusDp = 28f,
        pillCornerRadiusDp = 32f,
        topHighlightAlpha = 0f,
        ambientGlowAlpha = 0.16f,
        blurRadiusDp = 0f,
        navBarBackground = Color(0xE614141B),
        navBarBorder = Color(0x24FFFFFF),
        primary = primary,
        onPrimary = ensureReadableTextColor(primary, preferredLight = Color.White, preferredDark = Color(0xFF0A0A0D)),
        primaryContainer = primaryContainer,
        onPrimaryContainer = ensureReadableTextColor(primaryContainer, preferredLight = Color(0xFFFAFAFC)),
        secondaryContainer = sHigh,
        onSecondaryContainer = ensureReadableTextColor(sHigh, preferredLight = Color(0xFFFAFAFC)),
        onBackground = Color(0xFFFAFAFC),
        onSurface = Color(0xFFFAFAFC),
        onSurfaceVariant = Color(0xFFB5B5C4),
        outline = Color(0xFF343444),
        outlineVariant = Color.White.copy(alpha = 0.10f)
    )
}

private fun clampDarkSurface(candidate: Color, maxLum: Float, fallback: Color): Color {
    return if (candidate.alpha < 0.9f || relativeLuminance(candidate) > maxLum * 4f) {
        fallback
    } else {
        candidate
    }
}

fun AritraThemeTokens.toColorScheme(): ColorScheme = darkColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onPrimaryContainer,
    secondary = surfaceContainerHigh,
    onSecondary = ensureReadableTextColor(surfaceContainerHigh, preferredLight = onSurface),
    secondaryContainer = secondaryContainer,
    onSecondaryContainer = onSecondaryContainer,
    background = background,
    onBackground = onBackground,
    surface = surface,
    onSurface = onSurface,
    surfaceVariant = surfaceContainerHigh,
    onSurfaceVariant = onSurfaceVariant,
    surfaceContainerLowest = background,
    surfaceContainerLow = surfaceContainerLow,
    surfaceContainer = surfaceContainer,
    surfaceContainerHigh = surfaceContainerHigh,
    surfaceContainerHighest = surfaceContainerHighest,
    outline = outline,
    outlineVariant = outlineVariant,
    error = error,
    onError = ensureReadableTextColor(error, preferredLight = Color.White, preferredDark = Color(0xFF1A0005))
)

fun AritraThemeTokens.toExpressivePalette(): ExpressiveColorPalette = ExpressiveColorPalette(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primaryContainer,
    surfaceContainerLow = surfaceContainerLow,
    surfaceContainer = surfaceContainer,
    surfaceContainerHigh = surfaceContainerHigh,
    glassTint = cardBackground.copy(alpha = cardBackground.alpha.coerceIn(0.40f, 0.88f)),
    ratingGold = ratingGold,
    background = background
)
