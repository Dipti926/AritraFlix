package com.aritraflix.app

import com.aritraflix.app.domain.model.CaptionBackgroundStyle
import com.aritraflix.app.domain.model.SubtitlePreset
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.expressivePaletteFromSeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpressiveThemeAndSubtitleStyleTest {

    @Test
    fun expressivePaletteFallsBackCleanlyWhenSeedIsNull() {
        val fallback = expressivePaletteFromSeed(null)
        assertEquals(NetflixRed, fallback.primary)
        assertTrue(fallback.background.red < 0.1f && fallback.background.green < 0.1f)
    }

    @Test
    fun expressivePaletteKeepsOledDarkSurfacesAndHighContrastAccent() {
        val pal = expressivePaletteFromSeed(0xFF1E88E5.toInt())
        // Deep OLED-friendly dark background
        assertTrue(pal.background.red < 0.08f && pal.background.green < 0.08f && pal.background.blue < 0.08f)
        // Bright vibrant accent distinct from default crimson
        assertTrue(pal.primary.blue > pal.primary.red)
    }

    @Test
    fun subtitleDefaultsUseCleanNetflixPlainStyle() {
        val base = SubtitleStyle()
        assertEquals(CaptionBackgroundStyle.NONE, base.backgroundStyle)
        assertEquals(false, base.showBackgroundBorder)
        assertEquals(0, base.horizontalOffsetDp)
        assertEquals(base.verticalOffsetPx, base.verticalOffsetDp)
    }

    @Test
    fun fontColorArgbParsesHexAndFallsBackToWhite() {
        assertEquals(0xFFFFD54FL, SubtitleStyle(fontColorHex = "#FFD54F").fontColorArgb)
        assertEquals(0x80FFFFFFL, SubtitleStyle(fontColorHex = "#80FFFFFF").fontColorArgb)
        assertEquals(0xFFFFFFFFL, SubtitleStyle(fontColorHex = "not-a-color").fontColorArgb)
        assertEquals(0xFFFFFFFFL, SubtitleStyle(fontColorHex = "#FFF").fontColorArgb)
    }
}
