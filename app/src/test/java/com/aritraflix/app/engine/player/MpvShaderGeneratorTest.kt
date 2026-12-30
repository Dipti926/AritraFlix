package com.aritraflix.app.engine.player

import com.aritraflix.app.domain.model.VideoPictureConfig
import com.aritraflix.app.domain.model.VideoPicturePreset
import com.aritraflix.app.domain.usecase.CloudAppSettingsPayload
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MpvShaderGeneratorTest {

    @Test
    fun allPresetsProduceExpectedMpvHookRouting() {
        assertEquals(21, VideoPicturePreset.entries.size)
        assertNull(MpvShaderGenerator.buildMpvHookShader(VideoPicturePreset.OFF))
        assertNull(MpvShaderGenerator.buildMpvHookShader(VideoPicturePreset.CUSTOM, customBody = "   "))

        for (preset in VideoPicturePreset.entries) {
            if (preset == VideoPicturePreset.OFF || preset == VideoPicturePreset.CUSTOM) continue
            val shader = MpvShaderGenerator.buildMpvHookShader(
                preset = preset,
                intensity = 0.75f,
                isHdr = true
            )
            assertNotNull("Expected shader for $preset", shader)
            val src = shader!!
            assertTrue("$preset missing //!HOOK MAIN", src.contains("//!HOOK MAIN"))
            assertTrue("$preset missing //!BIND HOOKED", src.contains("//!BIND HOOKED"))
            assertTrue("$preset missing HOOKED_tex", src.contains("HOOKED_tex"))
            assertTrue("$preset missing hdrGuardScale()", src.contains("hdrGuardScale()"))
            assertTrue("$preset missing customEffect", src.contains("customEffect"))
            assertTrue("$preset missing uIntensity", src.contains("const float uIntensity = 0.7500;"))
            assertTrue("$preset missing uIsHdr", src.contains("const float uIsHdr = 1.0;"))
            assertFalse("$preset must not contain #version", src.contains("#version"))
            assertFalse("$preset must not contain void main()", src.contains("void main("))
        }
    }

    @Test
    fun customShaderWrapsBodyAndValidatesSyntax() {
        val valid = MpvShaderGenerator.validateCustomShaderSyntax(MpvShaderGenerator.DEFAULT_CUSTOM_EFFECT_BODY)
        assertTrue(valid.isSuccess)

        val compiled = MpvShaderGenerator.buildMpvHookShader(
            preset = VideoPicturePreset.CUSTOM,
            intensity = 1.2f,
            isHdr = false,
            customBody = MpvShaderGenerator.DEFAULT_CUSTOM_EFFECT_BODY
        )
        assertNotNull(compiled)
        assertTrue(compiled!!.contains("const float uIntensity = 1.0000;"))
        assertTrue(compiled.contains("const float uIsHdr = 0.0;"))
        assertTrue(compiled.contains("//!HOOK MAIN"))

        assertTrue(MpvShaderGenerator.validateCustomShaderSyntax("").isFailure)
        assertTrue(MpvShaderGenerator.validateCustomShaderSyntax("#version 300 es\nvec3 customEffect(vec2 uv){return pick(uv);}").isFailure)
        assertTrue(MpvShaderGenerator.validateCustomShaderSyntax("//!HOOK MAIN\nvec3 customEffect(vec2 uv){return pick(uv);}").isFailure)
        assertTrue(MpvShaderGenerator.validateCustomShaderSyntax("void main() {}").isFailure)
        assertTrue(MpvShaderGenerator.validateCustomShaderSyntax("vec3 wrongName(vec2 uv) { return pick(uv); }").isFailure)
        assertTrue(MpvShaderGenerator.validateCustomShaderSyntax("vec3 customEffect(vec2 uv) { return pick(uv);").isFailure)
        assertTrue(MpvShaderGenerator.validateCustomShaderSyntax("vec3 customEffect(vec2 uv) { vec3 c = pick(uv); }").isFailure)
    }

    @Test
    fun detectsTimeUsageMatchesBuiltInAnimatedPresets() {
        assertTrue(MpvShaderGenerator.detectsTimeUsage(MpvShaderGenerator.buildPresetBody(VideoPicturePreset.OLD_FILM)))
        assertTrue(MpvShaderGenerator.detectsTimeUsage(MpvShaderGenerator.buildPresetBody(VideoPicturePreset.VHS_TAPE)))
        assertTrue(MpvShaderGenerator.detectsTimeUsage(MpvShaderGenerator.buildPresetBody(VideoPicturePreset.NIGHT_VISION)))
        assertFalse(MpvShaderGenerator.detectsTimeUsage(MpvShaderGenerator.buildPresetBody(VideoPicturePreset.SHARPEN)))
        assertFalse(MpvShaderGenerator.detectsTimeUsage(MpvShaderGenerator.buildPresetBody(VideoPicturePreset.HORIZONTAL_MIRROR)))
    }

    @Test
    fun videoPictureConfigClampingAndNeutralChecks() {
        assertTrue(VideoPictureConfig().isNeutral)
        assertTrue(VideoPictureConfig(preset = VideoPicturePreset.CUSTOM, customShaderBody = "").isNeutral)
        assertFalse(VideoPictureConfig(preset = VideoPicturePreset.CINEMA_HDR_PUNCH).isNeutral)
        assertFalse(VideoPictureConfig(contrast = 1.2f).isNeutral)

        val clamped = VideoPictureConfig(brightness = 2.5f, contrast = 0.1f, saturation = 5.0f, intensity = -0.3f).clamped()
        assertEquals(1.5f, clamped.brightness, 0.001f)
        assertEquals(0.5f, clamped.contrast, 0.001f)
        assertEquals(2.0f, clamped.saturation, 0.001f)
        assertEquals(0.0f, clamped.intensity, 0.001f)
    }

    @Test
    fun cloudAppSettingsPayloadRemainsBackwardCompatible() {
        val json = Json { ignoreUnknownKeys = true }
        val legacyJson = """{"preferredAudioLanguage":"hi","videoPicturePresetName":"VIVID_COLORS"}"""
        val decoded = json.decodeFromString(CloudAppSettingsPayload.serializer(), legacyJson)
        assertEquals("hi", decoded.preferredAudioLanguage)
        assertEquals("VIVID_COLORS", decoded.videoPicturePresetName)
        assertEquals(1.0f, decoded.videoBrightness, 0.001f)
        assertEquals(1.0f, decoded.videoContrast, 0.001f)
        assertEquals(1.0f, decoded.videoSaturation, 0.001f)
    }
}
