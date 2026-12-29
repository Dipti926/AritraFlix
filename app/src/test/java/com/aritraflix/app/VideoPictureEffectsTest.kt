package com.aritraflix.app

import com.aritraflix.app.domain.model.VideoPictureConfig
import com.aritraflix.app.domain.model.VideoPicturePreset
import com.aritraflix.app.domain.usecase.CloudAppSettingsPayload
import com.aritraflix.app.engine.player.VideoPictureEffects
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class VideoPictureEffectsTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun apply4x5(mat: FloatArray, r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
        val nr = mat[0] * r + mat[1] * g + mat[2] * b + mat[4] / 255f
        val ng = mat[5] * r + mat[6] * g + mat[7] * b + mat[9] / 255f
        val nb = mat[10] * r + mat[11] * g + mat[12] * b + mat[14] / 255f
        return Triple(nr, ng, nb)
    }

    @Test
    fun allPresetsHaveMetadataAndExpectedShaderRouting() {
        assertEquals(21, VideoPicturePreset.entries.size)
        VideoPicturePreset.entries.forEach { preset ->
            assertTrue(preset.label.isNotBlank())
            assertTrue(preset.description.isNotBlank())
        }
        // Zero-cost / fixed-function ColorMatrix fast path
        assertFalse(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.OFF))
        assertFalse(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.WARM_COLORS))
        assertFalse(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.BLACK_AND_WHITE))
        assertFalse(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.COLOR_BLIND_DEUTERANOPIA))
        assertFalse(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.COLOR_BLIND_PROTANOPIA))
        assertFalse(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.COLOR_BLIND_TRITANOPIA))
        // Spatial / non-linear shader path
        assertTrue(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.CINEMA_HDR_PUNCH))
        assertTrue(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.ENHANCE_LOW))
        assertTrue(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.ENHANCE_MEDIUM))
        assertTrue(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.ENHANCE_HIGH))
        assertTrue(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.VIVID_COLORS))
        assertTrue(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.MORE_CONTRAST))
        assertTrue(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.SHARPEN))
        assertTrue(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.BRIGHTEN_DARK_SCENES))
        assertFalse(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.HORIZONTAL_MIRROR))
        assertTrue(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.OLD_FILM))
        assertTrue(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.VHS_TAPE))
        assertTrue(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.CRT_TV))
        assertTrue(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.NIGHT_VISION))
        assertTrue(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.THERMAL_CAMERA))
        assertTrue(VideoPictureEffects.usesRuntimeShader(VideoPicturePreset.CUSTOM))
    }

    @Test
    fun configNeutralChecksAndClampingWork() {
        val def = VideoPictureConfig()
        assertTrue(def.isNeutral)
        assertTrue(def.isNeutralSliders)

        val withPreset = VideoPictureConfig(preset = VideoPicturePreset.VIVID_COLORS)
        assertFalse(withPreset.isNeutral)
        assertTrue(withPreset.isNeutralSliders)

        val outOfBounds = VideoPictureConfig(brightness = 9f, contrast = 0.1f, saturation = 5f).clamped()
        assertEquals(1.5f, outOfBounds.brightness, 0.001f)
        assertEquals(0.5f, outOfBounds.contrast, 0.001f)
        assertEquals(2.0f, outOfBounds.saturation, 0.001f)
    }

    @Test
    fun combinedColorMatricesAreExactForLinearPresetsAndFiniteForAll() {
        // OFF + neutral = identity
        val identity = VideoPictureEffects.buildCombinedColorMatrix(VideoPictureConfig())
        val (ir, ig, ib) = apply4x5(identity, 0.4f, 0.6f, 0.8f)
        assertEquals(0.4f, ir, 0.001f)
        assertEquals(0.6f, ig, 0.001f)
        assertEquals(0.8f, ib, 0.001f)

        // Warm colors at intensity=0 blends smoothly back to identity
        val warmZero = VideoPictureEffects.buildCombinedColorMatrix(
            VideoPictureConfig(preset = VideoPicturePreset.WARM_COLORS, intensity = 0f)
        )
        val (zr, zg, zb) = apply4x5(warmZero, 1.0f, 1.0f, 1.0f)
        assertEquals(1.0f, zr, 0.001f)
        assertEquals(1.0f, zg, 0.001f)
        assertEquals(1.0f, zb, 0.001f)

        // Warm colors matches Morphe (1.0, 0.86, 0.66)
        val warm = VideoPictureEffects.buildCombinedColorMatrix(VideoPictureConfig(preset = VideoPicturePreset.WARM_COLORS))
        val (wr, wg, wb) = apply4x5(warm, 1.0f, 1.0f, 1.0f)
        assertEquals(1.0f, wr, 0.001f)
        assertEquals(0.86f, wg, 0.001f)
        assertEquals(0.66f, wb, 0.001f)

        // Black & white uses Rec.709 luminance and scales with brightness
        val bw = VideoPictureEffects.buildCombinedColorMatrix(
            VideoPictureConfig(preset = VideoPicturePreset.BLACK_AND_WHITE, brightness = 1.2f, contrast = 1.0f, saturation = 0.2f)
        )
        val (br, bg, bb) = apply4x5(bw, 1.0f, 0.0f, 0.0f)
        assertEquals(0.2126f * 1.2f, br, 0.002f)
        assertEquals(br, bg, 0.001f)
        assertEquals(br, bb, 0.001f)

        // Color blind assist preserves neutral gray and shifts chromatic colors
        listOf(
            VideoPicturePreset.COLOR_BLIND_DEUTERANOPIA,
            VideoPicturePreset.COLOR_BLIND_PROTANOPIA,
            VideoPicturePreset.COLOR_BLIND_TRITANOPIA
        ).forEach { cbPreset ->
            val m = VideoPictureEffects.buildCombinedColorMatrix(VideoPictureConfig(preset = cbPreset))
            val (gr, gg, gb) = apply4x5(m, 0.5f, 0.5f, 0.5f)
            assertEquals("$cbPreset neutral R", 0.5f, gr, 0.01f)
            assertEquals("$cbPreset neutral G", 0.5f, gg, 0.01f)
            assertEquals("$cbPreset neutral B", 0.5f, gb, 0.01f)

            val (cr, cg, cb) = apply4x5(m, 0.9f, 0.2f, 0.1f)
            val delta = abs(cr - 0.9f) + abs(cg - 0.2f) + abs(cb - 0.1f)
            assertTrue("$cbPreset should adjust chromatic input", delta > 0.01f)
        }

        // Every preset combined with tuned sliders yields 20 finite values
        VideoPicturePreset.entries.forEach { preset ->
            val m = VideoPictureEffects.buildCombinedColorMatrix(
                VideoPictureConfig(preset = preset, brightness = 1.04f, contrast = 1.05f, saturation = 1.05f)
            )
            assertEquals(20, m.size)
            assertTrue("$preset produced non-finite matrix value", m.all { it.isFinite() })
        }
    }

    @Test
    fun cloudAppSettingsPayloadIsBackwardCompatibleWithoutPictureFields() {
        val legacyJson = """{"preferredAudioLanguage":"en","preferredSubtitleLanguage":"en","appThemeModeName":"AMOLED_BLACK"}"""
        val decoded = json.decodeFromString<CloudAppSettingsPayload>(legacyJson)
        assertEquals("OFF", decoded.videoPicturePresetName)
        assertEquals(1.0f, decoded.videoBrightness, 0.001f)
        assertEquals(1.0f, decoded.videoContrast, 0.001f)
        assertEquals(1.0f, decoded.videoSaturation, 0.001f)
    }
}
