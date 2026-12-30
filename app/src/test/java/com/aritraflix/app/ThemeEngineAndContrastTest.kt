package com.aritraflix.app

import androidx.compose.ui.graphics.Color
import com.aritraflix.app.domain.model.AppThemeMode
import com.aritraflix.app.domain.usecase.CloudAppSettingsPayload
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.WarmGold
import com.aritraflix.app.ui.theme.compositeOver
import com.aritraflix.app.ui.theme.contrastRatio
import com.aritraflix.app.ui.theme.ensureReadableTextColor
import com.aritraflix.app.ui.theme.relativeLuminance
import com.aritraflix.app.ui.theme.resolveThemeTokens
import com.aritraflix.app.ui.theme.toColorScheme
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeEngineAndContrastTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun ensureReadableTextColorPicksHighContrastOnDarkAndLightSwatches() {
        val darkSwatches = listOf(
            Color(0xFF000000),
            Color(0xFF0C0C0F),
            Color(0xFF141419), // Legacy NetflixSurface (Select Stream sheet background)
            Color(0xFF1F1F28), // Legacy NetflixSurfaceElevated (Select Stream card background)
            Color(0xFF161C28).copy(alpha = 0.40f), // iOS Glass translucent card
            Color(0xFF1B2230).copy(alpha = 0.58f), // Frosted Glass translucent card
            Color(0xFF2B6CB0) // HTTPS stream badge
        )
        darkSwatches.forEach { bg ->
            val fg = ensureReadableTextColor(bg)
            val ratio = contrastRatio(fg, bg)
            assertTrue("Expected light text on $bg, got $fg", relativeLuminance(fg) > 0.7f)
            assertTrue("Expected contrast >= 4.5 on $bg, got $ratio", ratio >= 4.5f)
        }

        val lightSwatches = listOf(
            Color.White,
            WarmGold, // IMDb badge
            Color(0xFF80DEEA),
            Color(0xFFFFD54F)
        )
        lightSwatches.forEach { bg ->
            val fg = ensureReadableTextColor(bg)
            val ratio = contrastRatio(fg, bg)
            assertTrue("Expected dark text on $bg, got $fg", relativeLuminance(fg) < 0.1f)
            assertTrue("Expected contrast >= 4.5 on $bg, got $ratio", ratio >= 4.5f)
        }
    }

    @Test
    fun allThemeModesProduceWcagLegibleTokensAndColorSchemes() {
        assertEquals(8, AppThemeMode.entries.size)
        AppThemeMode.entries.forEach { mode ->
            val seed = if (mode == AppThemeMode.DYNAMIC_SCREEN || mode == AppThemeMode.SOFT_BLUR) {
                0xFF1E88E5.toInt()
            } else null

            val tokens = resolveThemeTokens(mode = mode, artworkSeedArgb = seed)
            val scheme = tokens.toColorScheme()

            val surfaceContrast = contrastRatio(scheme.onSurface, scheme.surface, tokens.background)
            val bgContrast = contrastRatio(scheme.onBackground, scheme.background)
            val modalContrast = contrastRatio(
                ensureReadableTextColor(tokens.modalBackground, preferredLight = tokens.onSurface, backdropForTranslucent = Color.Black),
                tokens.modalBackground,
                Color.Black
            )
            val cardContrast = contrastRatio(
                ensureReadableTextColor(tokens.cardBackground, preferredLight = tokens.onSurface, backdropForTranslucent = tokens.background),
                tokens.cardBackground,
                tokens.background
            )
            val modalSecondaryContrast = contrastRatio(
                tokens.onSurfaceVariant,
                tokens.modalBackground,
                Color.Black
            )
            val primaryContrast = contrastRatio(scheme.onPrimary, scheme.primary, tokens.background)

            assertTrue("$mode onSurface/surface contrast too low: $surfaceContrast", surfaceContrast >= 4.5f)
            assertTrue("$mode onBackground/background contrast too low: $bgContrast", bgContrast >= 4.5f)
            assertTrue("$mode modal text contrast too low: $modalContrast", modalContrast >= 7.0f)
            assertTrue("$mode card text contrast too low: $cardContrast", cardContrast >= 7.0f)
            assertTrue("$mode modal secondary text contrast too low: $modalSecondaryContrast", modalSecondaryContrast >= 4.5f)
            assertTrue("$mode onPrimary/primary contrast too low: $primaryContrast", primaryContrast >= 4.5f)
        }
    }

    @Test
    fun individualThemesHaveDistinctVisualCharacteristics() {
        val netflix = resolveThemeTokens(AppThemeMode.NETFLIX_CLASSIC)
        assertEquals(Color(0xFF000000), netflix.background)
        assertEquals(Color(0xFF141414), netflix.surface)
        assertEquals(NetflixRed, netflix.primary)
        assertEquals(Color(0xFFFFFFFF), netflix.onPrimary)
        assertEquals(4f, netflix.pillCornerRadiusDp, 0.01f)

        val expressive = resolveThemeTokens(AppThemeMode.MATERIAL_EXPRESSIVE)
        assertEquals(NetflixRed, expressive.primary)

        val amoled = resolveThemeTokens(AppThemeMode.AMOLED_BLACK)
        assertTrue(amoled.isAmoled)
        assertEquals(Color(0xFF000000), amoled.background)
        assertTrue(amoled.ambientGlowAlpha <= 0.05f)

        val iosGlass = resolveThemeTokens(AppThemeMode.IOS_GLASS)
        assertTrue(iosGlass.isGlass)
        assertTrue(iosGlass.cardBackground.alpha in 0.25f..0.48f)
        assertTrue(iosGlass.topHighlightAlpha > 0f)

        val frosted = resolveThemeTokens(AppThemeMode.FROSTED_GLASS)
        assertTrue(frosted.isFrosted)
        assertTrue(frosted.blurRadiusDp > 0f)
        assertTrue(frosted.cardBackground.alpha in 0.48f..0.68f)

        val softBlur = resolveThemeTokens(AppThemeMode.SOFT_BLUR)
        assertTrue(softBlur.isSoftBlur)
        assertTrue(softBlur.ambientGlowAlpha >= 0.20f)

        val dynamicFallback = resolveThemeTokens(AppThemeMode.DYNAMIC_SCREEN, artworkSeedArgb = null)
        assertEquals(NetflixRed, dynamicFallback.primary)

        val dynamicBlue = resolveThemeTokens(AppThemeMode.DYNAMIC_SCREEN, artworkSeedArgb = 0xFF1E88E5.toInt())
        assertTrue(dynamicBlue.primary.blue > dynamicBlue.primary.red)

        val wallpaperFallback = resolveThemeTokens(AppThemeMode.DYNAMIC_WALLPAPER, wallpaperScheme = null)
        assertEquals(AppThemeMode.DYNAMIC_WALLPAPER, wallpaperFallback.mode)
    }

    @Test
    fun compositeOverBlendsTranslucentSurfaceProperly() {
        val blended = compositeOver(Color.Black.copy(alpha = 0.5f), Color.White)
        assertEquals(0.5f, blended.red, 0.02f)
        assertEquals(1.0f, blended.alpha, 0.001f)
    }

    @Test
    fun cloudAppSettingsPayloadIsBackwardCompatibleWithoutThemeField() {
        val legacyJson = """{"preferredAudioLanguage":"hi","preferredSubtitleLanguage":"en","nightModeName":"LIGHT"}"""
        val decoded = json.decodeFromString<CloudAppSettingsPayload>(legacyJson)
        assertEquals("MATERIAL_EXPRESSIVE", decoded.appThemeModeName)
        assertEquals("hi", decoded.preferredAudioLanguage)
        assertEquals("LIGHT", decoded.nightModeName)
    }
}
