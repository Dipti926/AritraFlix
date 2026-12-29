package com.aritraflix.app.engine.player

import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.domain.model.VideoPicturePreset
import com.aritraflix.app.domain.model.VideoScaleMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoEffectShaderCompilerTest {

    @Test
    fun allBuiltInPresetsGenerateValidEs3FragmentShaders() {
        for (preset in VideoPicturePreset.entries) {
            val source = VideoEffectShaderCompiler.buildFragmentShader(preset)
            assertTrue("Missing ES 3.0 header for $preset", source.contains("#version 300 es"))
            assertTrue("Missing uTex uniform for $preset", source.contains("uniform samplerExternalOES uTex;"))
            assertTrue("Missing uIntensity uniform for $preset", source.contains("uniform float uIntensity;"))
            assertTrue("Missing uIsHdr uniform for $preset", source.contains("uniform float uIsHdr;"))
            assertTrue("Missing HDR guard for $preset", source.contains("hdrGuardScale()"))
            assertTrue("Missing ACES tone map helper for $preset", source.contains("applyAcesToneMap"))
            assertTrue("Missing customEffect for $preset", source.contains("vec3 customEffect(vec2 uv)"))
            assertTrue("Missing main() for $preset", source.contains("void main()"))
        }
    }

    @Test
    fun validateCustomShaderSyntaxAcceptsValidAndRejectsInvalid() {
        val valid = VideoEffectShaderCompiler.DEFAULT_CUSTOM_EFFECT_BODY
        assertTrue(VideoEffectShaderCompiler.validateCustomShaderSyntax(valid).isSuccess)

        val missingSignature = "vec3 foo(vec2 uv) { return pick(uv); }"
        assertTrue(VideoEffectShaderCompiler.validateCustomShaderSyntax(missingSignature).isFailure)

        val withVersion = "#version 300 es\nvec3 customEffect(vec2 uv) { return pick(uv); }"
        assertTrue(VideoEffectShaderCompiler.validateCustomShaderSyntax(withVersion).isFailure)

        val withMain = "vec3 customEffect(vec2 uv) { return pick(uv); }\nvoid main() {}"
        assertTrue(VideoEffectShaderCompiler.validateCustomShaderSyntax(withMain).isFailure)

        val unbalanced = "vec3 customEffect(vec2 uv) { return pick(uv);"
        assertTrue(VideoEffectShaderCompiler.validateCustomShaderSyntax(unbalanced).isFailure)

        val noReturn = "vec3 customEffect(vec2 uv) { vec3 c = pick(uv); }"
        assertTrue(VideoEffectShaderCompiler.validateCustomShaderSyntax(noReturn).isFailure)
    }

    @Test
    fun detectsTimeUsageMatchesOnlyUTimeIdentifier() {
        assertTrue(VideoEffectShaderCompiler.detectsTimeUsage("float x = sin(uTime);"))
        assertFalse(VideoEffectShaderCompiler.detectsTimeUsage("float myuTimeVar = 1.0;"))
        assertFalse(VideoEffectShaderCompiler.detectsTimeUsage(VideoEffectShaderCompiler.DEFAULT_CUSTOM_EFFECT_BODY))
    }

    @Test
    fun isHdrStreamMetadataDetectsHdrAndIgnoresSdr() {
        assertTrue(VlcOptionsBuilder.isHdrStreamMetadata("hevc", "Movie.2024.2160p.HDR10.REMUX"))
        assertTrue(VlcOptionsBuilder.isHdrStreamMetadata("hevc", "Show.S01E01.HLG.10bit"))
        assertTrue(VlcOptionsBuilder.isHdrStreamMetadata("hevc", "Film.DoVi.Main 10"))
        assertFalse(VlcOptionsBuilder.isHdrStreamMetadata("h264", "Movie.2024.1080p.WEB-DL.x264"))
    }

    @Test
    fun computeGlVertexScaleMaintainsAspectForFitAndFill() {
        // 16:9 video on 20:9 phone screen
        val (fitX, fitY) = VlcOptionsBuilder.computeGlVertexScale(
            requested = VideoScaleMode.FIT,
            visibleWidth = 1920,
            visibleHeight = 1080,
            sarNum = 1,
            sarDen = 1,
            surfaceWidth = 2400,
            surfaceHeight = 1080
        )
        assertEquals(1f, fitY, 0.001f)
        assertTrue("FIT should pillarbox 16:9 on 20:9", fitX < 1f)

        val (fillX, fillY) = VlcOptionsBuilder.computeGlVertexScale(
            requested = VideoScaleMode.FILL,
            visibleWidth = 1920,
            visibleHeight = 1080,
            sarNum = 1,
            sarDen = 1,
            surfaceWidth = 2400,
            surfaceHeight = 1080
        )
        assertEquals(1f, fillX, 0.001f)
        assertTrue("FILL should crop vertically for 16:9 on 20:9", fillY > 1f)
    }

    @Test
    fun buildLibVlcOptionsUsesVerified3xFlagsWithoutCrashingArgs() {
        val opts = VlcOptionsBuilder.buildLibVlcOptions(
            subtitleStyle = SubtitleStyle(),
            isLoopbackStream = false,
            bitPerfectMode = false,
            enableGlToneMapping = true
        )
        assertTrue(opts.contains("--network-caching=1500"))
        assertTrue(opts.contains("--file-caching=1000"))
        assertTrue(opts.contains("--live-caching=1000"))
        assertTrue(opts.contains("--audio-time-stretch"))
        assertTrue(opts.contains("--drop-late-frames"))
        assertTrue(opts.contains("--skip-frames"))
        assertTrue(opts.contains("--no-stats"))
        assertTrue(opts.contains("--aout=android_audiotrack"))
        assertFalse(opts.contains("--avcodec-hw=any"))
        assertFalse(opts.contains("--gl-tone-mapping=hable"))
    }
}
